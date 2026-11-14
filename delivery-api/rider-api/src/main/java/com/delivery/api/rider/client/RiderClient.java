package com.delivery.api.rider.client;

import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.api.rider.fallback.RiderClientFallbackFactory;
import com.delivery.common.core.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.List;

/**
 * rider-service 内部接口（接口文档第 6 章），路径都在 /internal 下，网关拒绝外部访问
 * <p>
 * 调用方用 {@code xxxClient.method(..).unwrap()} 取数据：业务失败会把下游错误码原样抛成 BizException；
 * 服务不可用（没启动、超时、熔断）走 {@link RiderClientFallbackFactory}，抛 503。
 */
@FeignClient(name = "rider-service", contextId = "riderClient", fallbackFactory = RiderClientFallbackFactory.class)
public interface RiderClient {

    /**
     * 附近在线骑手（Redis GEO）
     */
    @GetMapping("/internal/rider/nearby")
    Result<List<NearbyRiderDTO>> nearby(@RequestParam("lng") BigDecimal lng, @RequestParam("lat") BigDecimal lat,
                                       @RequestParam("radius") Integer radius, @RequestParam(value = "limit", required = false) Integer limit);

    /**
     * 骑手工作状态：0离线 1在线
     */
    @GetMapping("/internal/rider/{riderId}/status")
    Result<Integer> getStatus(@PathVariable("riderId") Long riderId);

    /**
     * 用骑手账号ID查骑手
     */
    @GetMapping("/internal/rider/by-user/{userId}")
    Result<RiderBriefDTO> getByUserId(@PathVariable("userId") Long userId);
}
