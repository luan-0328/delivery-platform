package com.delivery.merchant.controller;

import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.common.core.result.Result;
import com.delivery.merchant.service.MerchantService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户内部接口（接口文档 6.2.1、6.2.2），只给 order-service 通过 Feign（merchant-api 的 MerchantClient）调用
 * <ul>
 *     <li>路径、参数必须和 MerchantClient 上写的完全一致：Feign 就是按那个路径发 HTTP 请求的；</li>
 *     <li>网关 deny 了 /*&#47;internal/**，外部请求进不来，所以这里不做鉴权，也不加 @RequireRole；</li>
 *     <li>不用 UserContext：要查哪个商户、哪个账号，由调用方通过参数明确传过来；</li>
 *     <li>{@code @Hidden}：不出现在 Swagger 文档里，前端看不到。</li>
 * </ul>
 * 出错直接抛 BizException，GlobalExceptionHandler 返回失败的 Result；
 * 调用方 {@code .unwrap()} 时会把同一个错误码（20001 / 20002）重新抛出来。
 */
@Hidden
@RestController
@RequestMapping("/internal/merchant")
@RequiredArgsConstructor
public class InternalMerchantController {

    private final MerchantService merchantService;

    /** 6.2.1 下单时：商户存在且营业中，返回店名、地址、坐标给订单做快照 */
    @GetMapping("/{merchantId}/check")
    public Result<MerchantBriefDTO> check(@PathVariable("merchantId") Long merchantId) {
        return Result.ok(merchantService.checkForOrder(merchantId));
    }

    /** 6.2.2 商户接单、拒单、查订单时：用登录的商户账号 id 换 merchantId */
    @GetMapping("/by-user/{userId}")
    public Result<MerchantBriefDTO> getByUserId(@PathVariable("userId") Long userId) {
        return Result.ok(merchantService.getBriefByUserId(userId));
    }
}
