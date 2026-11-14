package com.delivery.user.controller;

import com.delivery.common.core.constant.AuthConstants;
import com.delivery.common.core.result.Result;
import com.delivery.user.dto.LoginReq;
import com.delivery.user.dto.RegisterReq;
import com.delivery.user.service.UserService;
import com.delivery.user.vo.LoginVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 注册、登录、退出（接口文档 1.1 ~ 1.3）
 * <p>
 * register、login 在网关白名单里，不需要 token。
 */
@Tag(name = "认证", description = "注册、登录、退出登录")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    /**
     * {@code @RequestBody}：从 JSON 请求体取参数，不加的话 Spring 会按 Query/表单参数绑定，前端传的 JSON 全是 null；
     * {@code @Valid}：让 RegisterReq 上的 @NotBlank、@Pattern 等注解生效，失败返回 400 和具体字段错误。
     */
    @Operation(summary = "注册")
    @PostMapping("/register")
    public Result<Long> register(@RequestBody @Valid RegisterReq req) {
        return Result.ok(userService.register(req));
    }

    /**
     * 必须是 POST：GET 的参数在 URL 里，密码会被浏览器历史、网关和 Nginx 的访问日志记下来
     */
    @Operation(summary = "登录")
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody @Valid LoginReq req) {
        return Result.ok(userService.login(req));
    }

    /**
     * 网关转发时会把 Authorization 头原样带过来，这里取出 token 拉黑
     */
    @Operation(summary = "退出登录")
    @PostMapping("/logout")
    public Result<Void> logout(@Parameter(hidden = true)
                               @RequestHeader(value = AuthConstants.AUTHORIZATION, required = false) String authorization) {
        String token = null;
        if (authorization != null && authorization.startsWith(AuthConstants.BEARER_PREFIX)) {
            token = authorization.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        }
        userService.logout(token);
        return Result.ok();
    }
}
