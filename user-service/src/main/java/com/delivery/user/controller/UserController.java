package com.delivery.user.controller;

import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.result.Result;
import com.delivery.user.dto.UpdateUserReq;
import com.delivery.user.service.UserService;
import com.delivery.user.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人信息（接口文档 1.4、1.5），角色：任意已登录
 * <p>
 * 没有 id 参数是故意的：当前用户是谁由 token 决定（网关解析后放进 X-User-Id，再由 UserContextInterceptor 放进 UserContext）。
 * 如果写成 /user/me?id=xxx，任何人改个 id 就能看、能改别人的信息（越权）。
 */
@Tag(name = "个人信息")
@RestController
@RequestMapping("/user/me")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "当前用户信息")
    @GetMapping
    public Result<UserVO> getUserInfo() {
        // 没登录（请求头里没有 X-User-Id）时，getUserId() 直接抛 401
        return Result.ok(userService.getUserInfo(UserContext.getUserId()));
    }

    @Operation(summary = "修改个人信息")
    @PutMapping
    public Result<Void> updateUserInfo(@RequestBody @Valid UpdateUserReq req) {
        userService.updateUserInfo(UserContext.getUserId(), req);
        return Result.ok();
    }
}
