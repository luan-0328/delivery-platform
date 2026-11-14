package com.delivery.user.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.user.enums.UserErrorCode;
import com.delivery.common.core.context.LoginUser;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.enums.UserStatus;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.jwt.JwtUtil;
import com.delivery.common.core.util.DesensitizeUtil;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.user.dto.LoginReq;
import com.delivery.user.dto.RegisterReq;
import com.delivery.user.dto.UpdateUserReq;
import com.delivery.user.entity.User;
import com.delivery.user.mapper.UserMapper;
import com.delivery.user.service.UserService;
import com.delivery.user.vo.LoginVO;
import com.delivery.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public Long register(RegisterReq req) {
        // 1. 角色：RegisterReq 上的 @Pattern 已经挡住了 ADMIN，这里再兜底一次（防止以后有人改了校验注解）
        UserRole role = UserRole.of(req.getRole());
        if (role == null || role == UserRole.ADMIN) {
            throw new BizException(UserErrorCode.ROLE_NOT_ALLOWED);
        }

        // 2. 用户名唯一（登录用的是用户名，所以查重查用户名，不是手机号）
        boolean exists = lambdaQuery().eq(User::getUsername, req.getUsername()).exists();
        if (exists) {
            throw new BizException(UserErrorCode.USERNAME_EXISTS);
        }

        // 3. 组装实体：密码 BCrypt 加密，昵称不传默认等于用户名
        User user = new User();
        user.setUsername(req.getUsername());
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setPhone(req.getPhone());
        user.setNickname(StringUtils.hasText(req.getNickname()) ? req.getNickname() : req.getUsername());
        user.setRole(role.name());
        user.setStatus(UserStatus.NORMAL.getCode());

        // 4. 两个请求同时注册同一个用户名时，第 2 步都会查到"不存在"，最后靠唯一索引 uk_username 兜底
        //    （被逻辑删除的账号也占着用户名，同样会走到这里）
        try {
            save(user);
        } catch (DuplicateKeyException e) {
            throw new BizException(UserErrorCode.USERNAME_EXISTS);
        }
        return user.getId();
    }

    @Override
    public LoginVO login(LoginReq req) {
        // 1. 按用户名查，再用 BCrypt 比对密码
        User user = lambdaQuery().eq(User::getUsername, req.getUsername()).one();
        // 用户不存在和密码错误返回同一个错误码，不告诉别人"这个用户名存在"
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new BizException(UserErrorCode.LOGIN_FAILED);
        }
        // 2. 密码对了再判断禁用，否则别人能用这个接口探测哪些账号被禁用了
        if (UserStatus.DISABLED.getCode().equals(user.getStatus())) {
            throw new BizException(UserErrorCode.ACCOUNT_DISABLED);
        }

        // 3. 签发 token。JWT 本身就能证明身份，登录不需要往 Redis 写东西（无状态）
        String token = jwtUtil.createToken(user.getId(), user.getRole());
        // 过期时间直接从 token 里解析出来，保证和 token 的 exp 完全一致
        LocalDateTime expireTime = jwtUtil.parseToken(token).getExpireTime();

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setExpireTime(expireTime);
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setRole(user.getRole());
        return vo;
    }

    @Override
    public void logout(String token) {
        if (!StringUtils.hasText(token)) {
            return;
        }
        LoginUser loginUser;
        try {
            loginUser = jwtUtil.parseToken(token);
        } catch (Exception e) {
            // token 本来就无效或已过期，网关也不会放行，不用拉黑
            return;
        }
        // 黑名单只需要存到 token 自然过期为止，过期以后网关解析就会失败，黑名单记录也就没用了
        Duration ttl = Duration.between(LocalDateTime.now(), loginUser.getExpireTime());
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        stringRedisTemplate.opsForValue().set(RedisKeys.tokenBlack(loginUser.getJti()), "1", ttl);
        log.info("退出登录 userId={} jti={} 黑名单 TTL={}s", loginUser.getUserId(), loginUser.getJti(), ttl.toSeconds());
    }

    @Override
    public UserVO getUserInfo(Long userId) {
        User user = getById(userId);
        if (user == null) {
            // token 还有效但账号已经被删了，当成未登录处理
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        // User.id 和 UserVO.userId 字段名不一样，BeanUtils.copyProperties 拷不过去，所以手动赋值
        UserVO vo = new UserVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setPhone(DesensitizeUtil.phone(user.getPhone()));
        vo.setRole(user.getRole());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    @Override
    public void updateUserInfo(Long userId, UpdateUserReq req) {
        if (req.getNickname() == null && req.getPhone() == null) {
            return;
        }
        // 只 new 一个带 id 的对象，不先查再改：
        // MyBatis-Plus 的 updateById 默认跳过 null 字段，生成 UPDATE t_user SET nickname=?, update_time=? WHERE id=?
        // 注意不能用 save()，save 是 INSERT
        User update = new User();
        update.setId(userId);
        update.setNickname(req.getNickname());
        update.setPhone(req.getPhone());
        updateById(update);
    }
}
