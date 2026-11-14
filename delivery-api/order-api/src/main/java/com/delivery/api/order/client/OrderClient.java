package com.delivery.api.order.client;

import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.api.order.fallback.OrderClientFallbackFactory;
import com.delivery.common.core.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * order-service 内部接口（接口文档第 6 章），路径都在 /internal 下，网关拒绝外部访问
 * <p>
 * 调用方用 {@code xxxClient.method(..).unwrap()} 取数据：业务失败会把下游错误码原样抛成 BizException；
 * 服务不可用（没启动、超时、熔断）走 {@link OrderClientFallbackFactory}，抛 503。
 */
@FeignClient(name = "order-service", contextId = "orderClient", fallbackFactory = OrderClientFallbackFactory.class)
public interface OrderClient {

    /**
     * 抢单成功后分配骑手：订单 30→40，返回是否成功
     */
    @PostMapping("/internal/order/{orderId}/assign-rider")
    Result<Boolean> assignRider(@PathVariable("orderId") Long orderId, @RequestParam("riderId") Long riderId);

    /**
     * 订单简要信息
     */
    @GetMapping("/internal/order/{orderId}")
    Result<OrderBriefDTO> getBrief(@PathVariable("orderId") Long orderId);

    /**
     * 6.3.3 订单是否存在（包括已取消的）。merchant-service 的预扣兜底任务用：订单在 → Confirm，不在 → Cancel
     */
    @GetMapping("/internal/order/{orderId}/exists")
    Result<Boolean> exists(@PathVariable("orderId") Long orderId);
}
