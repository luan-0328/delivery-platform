package com.delivery.dispatch.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.dispatch.service.DispatchService;
import com.delivery.dispatch.vo.AvailableTaskVO;
import com.delivery.dispatch.vo.DispatchTaskVO;
import com.delivery.dispatch.vo.GrabResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 派单（接口文档 5.1 ~ 5.3）
 * <p>
 * 5.1、5.2 只有骑手能调，5.3 登录即可（联调用），所以 {@code @RequireRole} 加在<b>方法</b>上。
 * <p>
 * 参数从哪来：
 * <ul>
 *     <li>当前骑手 → UserContext.getUserId()，再用 riderClient.getByUserId(userId)（rider 6.4.3）换成 riderId，不接收前端传的 riderId；</li>
 *     <li>操作哪个订单 → URL 路径 {orderId}，{@code @PathVariable("orderId")}；</li>
 *     <li>三个接口都没有请求体、没有 Query 参数。</li>
 * </ul>
 * 不是 HTTP 接口、但也要你写的（接口文档 5.4、5.5）：
 * <ul>
 *     <li>mq/OrderAcceptedListener：消费 order.accepted，建派单任务、第一轮推送、发延迟消息；</li>
 *     <li>mq/DispatchTimeoutListener：消费 dispatch.timeout，扩大半径重派，或者标为超时。</li>
 * </ul>
 * TODO 你来实现：
 * <ol>
 *     <li>把每个方法里的 throw 换成调用 dispatchService（已注入），userId 用 UserContext.getUserId() 取出后传给 Service。</li>
 * </ol>
 */
@Slf4j
@Tag(name = "派单")
@RestController
@RequestMapping("/dispatch")
@RequiredArgsConstructor
public class DispatchController {

    private final DispatchService dispatchService;

    /**
     * 5.1 可抢订单列表（骑手端每 5 秒轮询）
     * <p>返回推送给当前骑手、并且任务还在"等待抢单"的订单，最多 20 条。
     * 用 DispatchTaskMapper 上的自定义 SQL 一次查出来（t_dispatch_task JOIN t_dispatch_notify，见文档 5.1）；没有就返回空列表
     */
    @Operation(summary = "可抢订单列表")
    @RequireRole(UserRole.RIDER)
    @GetMapping("/available")
    public Result<List<AvailableTaskVO>> available() {
        return Result.ok(dispatchService.listAvailable(UserContext.getUserId()));
    }

    /**
     * 5.2 抢单（无请求体）
     * <p>查骑手（离线 → 40003）→ 骑手锁（等 3 秒，→ 50003）→ 订单锁（不等，→ 50001）→ 查任务（幂等）
     * → orderClient.assignRider（false → 30002，单满 → 30006）→ 条件更新任务 10 → 20 → 先放订单锁、再放骑手锁
     * <p>
     * {@code @SentinelResource}：资源名 grabOrder，限流规则（QPS 100）在 Nacos 的 dispatch-service-flow-rules（原件 sentinel-rules/）；
     * 被限流时进 {@link #grabBlocked}，返回 429。业务异常（BizException）不会进 blockHandler，照常交给全局异常处理
     */
    @Operation(summary = "抢单")
    @RequireRole(UserRole.RIDER)
    @SentinelResource(value = "grabOrder", blockHandler = "grabBlocked")
    @PostMapping("/grab/{orderId}")
    public Result<GrabResultVO> grab(@PathVariable("orderId") Long orderId) {
        return Result.ok(dispatchService.grab(UserContext.getUserId(), orderId));
    }

    /**
     * 5.2 被 Sentinel 限流时调用。
     * 规则：public，返回值和参数与原方法相同，最后多一个 BlockException 参数，和原方法在同一个类里
     */
    public Result<GrabResultVO> grabBlocked(Long orderId, BlockException e) {
        log.warn("抢单被限流 orderId={} rule={}", orderId, e.getRule());
        return Result.fail(CommonErrorCode.TOO_MANY_REQUESTS);
    }

    /**
     * 5.3 派单任务详情（调试用，登录即可）
     * <p>按 order_id 查任务（不存在 → 50002）；notifiedRiderIds = 当前轮次推送记录里的 rider_id
     */
    @Operation(summary = "派单任务详情（调试用）")
    @GetMapping("/task/{orderId}")
    public Result<DispatchTaskVO> task(@PathVariable("orderId") Long orderId) {
        return Result.ok(dispatchService.getTask(orderId));
    }
}
