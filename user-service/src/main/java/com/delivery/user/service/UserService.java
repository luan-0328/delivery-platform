package com.delivery.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.user.dto.LoginReq;
import com.delivery.user.dto.RegisterReq;
import com.delivery.user.dto.UpdateUserReq;
import com.delivery.user.entity.User;
import com.delivery.user.vo.LoginVO;
import com.delivery.user.vo.UserVO;

/**
 * 账号相关业务
 * <p>
 * Service 返回业务数据（VO / id），不返回 Result：包装成 Result 是 Controller 的事；
 * 失败直接抛 BizException，由全局异常处理转成 Result。
 * <p>
 * 需要"当前用户"的方法都显式传 userId，由 Controller 从 UserContext 取，Service 不直接依赖请求上下文，方便测试和复用。
 */
public interface UserService extends IService<User> {

    /**
     * 注册，返回新用户 id
     */
    Long register(RegisterReq req);

    /**
     * 登录，签发 JWT
     */
    LoginVO login(LoginReq req);

    /**
     * 退出登录：把 token 的 jti 写进 Redis 黑名单
     *
     * @param token 不带 "Bearer " 前缀；为空或已经无效时什么都不做
     */
    void logout(String token);

    /**
     * 当前用户信息（手机号脱敏）
     */
    UserVO getUserInfo(Long userId);

    /**
     * 修改个人信息，只更新传了的字段
     */
    void updateUserInfo(Long userId, UpdateUserReq req);
}
