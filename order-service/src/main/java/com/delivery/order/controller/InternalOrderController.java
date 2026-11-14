package com.delivery.order.controller;

import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.common.core.result.Result;
import com.delivery.order.service.OrderService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单内部接口（接口文档 6.3），给 dispatch-service、merchant-service 通过 Feign（order-api 的 OrderClient）调用
 * <ul>
 *     <li>路径、参数必须和 OrderClient 完全一致（下面的写法已经对齐，不要改）；</li>
 *     <li>网关 deny 了 /*&#47;internal/**，这里不做鉴权，不加 @RequireRole，不用 UserContext；</li>
 *     <li>{@code @Hidden}：不出现在 Swagger 文档里。</li>
 * </ul>
 */
@Hidden
@RestController
@RequestMapping("/internal/order")
@RequiredArgsConstructor
public class InternalOrderController {

    private final OrderService orderService;

    /**
     * 6.3.1 抢单成功后分配骑手，riderId 是 Query 参数（不是请求体）
     * <p>条件更新 30 → 40；失败时 rider_id 已经是这个骑手 → true（幂等），否则 → false（不抛异常）
     */
    @PostMapping("/{orderId}/assign-rider")
    public Result<Boolean> assignRider(@PathVariable("orderId") Long orderId, @RequestParam("riderId") Long riderId) {
        return Result.ok(orderService.assignRider(orderId, riderId));
    }

    /** 6.3.2 订单简要信息：不存在 → 30001；DTO 的 orderId 要手动 set */
    @GetMapping("/{orderId}")
    public Result<OrderBriefDTO> getBrief(@PathVariable("orderId") Long orderId) {
        return Result.ok(orderService.getBrief(orderId));
    }

    /**
     * 6.3.3 订单是否存在（包括已取消的），给 merchant-service 的预扣兜底任务判断 Confirm 还是 Cancel。
     * 直接查主键，不走缓存：缓存里没有不代表数据库里没有
     */
    @GetMapping("/{orderId}/exists")
    public Result<Boolean> exists(@PathVariable("orderId") Long orderId) {
        return Result.ok(orderService.getById(orderId) != null);
    }
}
