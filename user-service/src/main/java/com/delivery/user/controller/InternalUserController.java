package com.delivery.user.controller;

import com.delivery.api.user.dto.AddressDTO;
import com.delivery.common.core.result.Result;
import com.delivery.user.service.AddressService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（接口文档 6.1），只给其他服务通过 Feign（user-api 的 UserClient）调用
 * <ul>
 *     <li>网关的 deny 配置拒绝外部访问 /*&#47;internal/**，所以这里不用再做鉴权；</li>
 *     <li>路径、参数必须和 UserClient 上写的完全一致；</li>
 *     <li>不要加 @RequireRole：Feign 调用时可能没有登录用户（比如 MQ 消费线程里发起的调用）。</li>
 * </ul>
 * 这里 userId 是参数而不是取 UserContext：调用方（order-service）明确告诉我"帮哪个用户查"。
 */
@Hidden
@RestController
@RequestMapping("/internal/user")
@RequiredArgsConstructor
public class InternalUserController {

    private final AddressService addressService;

    @GetMapping("/address/{addressId}")
    public Result<AddressDTO> getAddress(@PathVariable("addressId") Long addressId,
                                         @RequestParam("userId") Long userId) {
        return Result.ok(addressService.getAddressForOrder(addressId, userId));
    }
}
