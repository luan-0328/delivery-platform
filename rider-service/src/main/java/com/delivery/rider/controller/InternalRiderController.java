package com.delivery.rider.controller;

import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.common.core.result.Result;
import com.delivery.rider.service.RiderService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * 骑手内部接口（接口文档 6.4），只给 dispatch-service、order-service 通过 Feign（rider-api 的 RiderClient）调用
 * <ul>
 *     <li>路径、参数、返回类型必须和 RiderClient 完全一致：返回值用 rider-api 里的 DTO，不要另写 VO，否则调用方解析不出字段；</li>
 *     <li>网关 deny 了 /*&#47;internal/**，这里不做鉴权，不加 @RequireRole，不用 UserContext；</li>
 *     <li>Controller 只收参数、调 Service，业务逻辑都在 RiderServiceImpl；</li>
 *     <li>{@code @Hidden}：不出现在 Swagger 文档里。</li>
 * </ul>
 */
@Hidden
@RestController
@RequestMapping("/internal/rider")
@RequiredArgsConstructor
public class InternalRiderController {

    private final RiderService riderService;

    /** 6.4.1 附近在线骑手（dispatch 派单用）：参数都是 Query，limit 可不传 */
    @GetMapping("/nearby")
    public Result<List<NearbyRiderDTO>> nearby(@RequestParam("lng") BigDecimal lng,
                                               @RequestParam("lat") BigDecimal lat,
                                               @RequestParam("radius") Integer radius,
                                               @RequestParam(value = "limit", required = false) Integer limit) {
        return Result.ok(riderService.nearby(lng, lat, radius, limit));
    }

    /** 6.4.2 骑手工作状态：0 离线 / 1 在线；不存在 → 40001 */
    @GetMapping("/{riderId}/status")
    public Result<Integer> getStatus(@PathVariable("riderId") Long riderId) {
        return Result.ok(riderService.getWorkStatus(riderId));
    }

    /** 6.4.3 账号查骑手（order 取货、送达；dispatch 抢单）：传的是账号 id，不是骑手档案 id */
    @GetMapping("/by-user/{userId}")
    public Result<RiderBriefDTO> getByUserId(@PathVariable("userId") Long userId) {
        return Result.ok(riderService.getBriefByUserId(userId));
    }
}
