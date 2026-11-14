package com.delivery.order.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.order.dto.CancelOrderReq;
import com.delivery.order.dto.CreateOrderReq;
import com.delivery.order.dto.OrderQueryReq;
import com.delivery.order.dto.RejectOrderReq;
import com.delivery.order.service.OrderService;
import com.delivery.order.vo.CreateOrderVO;
import com.delivery.order.vo.OrderDetailVO;
import com.delivery.order.vo.OrderListVO;
import com.delivery.order.vo.OrderStatusLogVO;
import com.delivery.order.vo.PayVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 订单（接口文档 3.1 ~ 3.12）
 * <p>
 * 用户、商户、骑手的接口都在这个类里，所以 {@code @RequireRole} 加在<b>方法</b>上；
 * 不加注解的（3.4 详情、3.12 流水）登录即可，具体能不能看由 Service 按角色判断。
 * <p>
 * 参数从哪来：
 * <ul>
 *     <li>当前用户 → UserContext.getUserId() / getRole()；商户、骑手的档案 id 要用 Feign 换（接口文档 3.0"我是谁"）；</li>
 *     <li>操作哪个订单 → URL 路径 {id}，{@code @PathVariable("id")}；</li>
 *     <li>表单内容 → JSON 请求体，{@code @RequestBody @Valid}；3.3 的请求体可以不传（required = false）；</li>
 *     <li>列表筛选 → Query 参数，只加 {@code @Valid}，不加 @RequestBody。</li>
 * </ul>
 * 超时取消不是 HTTP 接口，在 mq/OrderTimeoutListener（接口文档 3.13）。
 */
@Slf4j
@Tag(name = "订单")
@RestController
@RequestMapping("/order")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orderService;

    // ======================== 用户 ========================

    /**
     * 3.1 创建订单（Redis 预扣 + 本地事务）
     * <p>防重复提交 → 取地址 → 先生成 orderId → 全局事务内：校验商户、扣库存、按快照单价算金额、写订单 → 提交后发延迟消息
     * <p>
     * {@code @SentinelResource}：资源名 createOrder，规则在 Nacos 的 order-service-flow-rules（QPS 50，匀速排队最多等 500ms）。
     * 这是服务自己的最后一道闸：网关挡住大部分流量，这里按本服务实例的承受能力兜底，排不上队的进 {@link #createBlocked}
     */
    @Operation(summary = "创建订单")
    @RequireRole(UserRole.USER)
    @SentinelResource(value = "createOrder", blockHandler = "createBlocked")
    @PostMapping("/create")
    public Result<CreateOrderVO> create(@RequestBody @Valid CreateOrderReq req) {
        return Result.ok(orderService.create(UserContext.getUserId(), req));
    }

    /**
     * 3.1 被 Sentinel 限流时调用：public、同一个类、参数和原方法相同最后多一个 BlockException，返回 429
     */
    public Result<CreateOrderVO> createBlocked(CreateOrderReq req, BlockException e) {
        log.warn("下单被限流 rule={}", e.getRule());
        return Result.fail(CommonErrorCode.TOO_MANY_REQUESTS);
    }

    /**
     * 3.2 支付（模拟），无请求体
     * <p>不是自己的 → 30001；已超时 → 30005；条件更新 10 → 20 + 写 t_payment + 写流水
     */
    @Operation(summary = "支付订单")
    @RequireRole(UserRole.USER)
    @PostMapping("/{id}/pay")
    public Result<PayVO> pay(@PathVariable("id") Long id) {
        // userId 一定要传：Service 用它判断订单是不是自己的，否则谁都能替别人的订单付款
        return Result.ok(orderService.pay(UserContext.getUserId(), id));
    }

    /**
     * 3.3 用户取消（10 或 20 才能取消），请求体可以不传，req 可能为 null
     * <p>条件更新 → 90；原状态 20 要模拟退款；最后一步回补库存
     */
    @Operation(summary = "用户取消订单")
    @RequireRole(UserRole.USER)
    @PostMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable("id") Long id,
                               @RequestBody(required = false) @Valid CancelOrderReq req) {
        // 请求体可以不传，这时 req 是 null
        orderService.cancelByUser(UserContext.getUserId(), id, req == null ? null : req.getReason());
        return Result.ok();
    }

    /**
     * 3.5 用户订单列表（Query 参数）
     * <p>itemSummary 要用这一页的 orderId 一次查出所有明细，空页跳过查询（IN () 会报错）
     */
    @Operation(summary = "用户订单列表")
    @RequireRole(UserRole.USER)
    @GetMapping("/user/list")
    public Result<PageResult<OrderListVO>> userList(@Valid OrderQueryReq req) {
        return Result.ok(orderService.listByUser(UserContext.getUserId(), req));
    }

    // ======================== 商户 ========================

    /** 3.6 商户订单列表：merchantId 用 MerchantClient.getByUserId 换，其余同 3.5 */
    @Operation(summary = "商户订单列表")
    @RequireRole(UserRole.MERCHANT)
    @GetMapping("/merchant/list")
    public Result<PageResult<OrderListVO>> merchantList(@Valid OrderQueryReq req) {
        return Result.ok(orderService.listByMerchant(UserContext.getUserId(), req));
    }

    /**
     * 3.7 商户接单，无请求体
     * <p>不是自己店的 → 30003；条件更新 20 → 30；提交后发 order.accepted（派单）和 order.status.changed
     */
    @Operation(summary = "商户接单")
    @RequireRole(UserRole.MERCHANT)
    @PostMapping("/{id}/merchant-accept")
    public Result<Void> merchantAccept(@PathVariable("id") Long id) {
        orderService.merchantAccept(UserContext.getUserId(), id);
        return Result.ok();
    }

    /**
     * 3.8 商户拒单，reason 必填
     * <p>条件更新 20 → 90（MERCHANT_REJECT）+ 模拟退款 + 最后一步回补库存
     */
    @Operation(summary = "商户拒单")
    @RequireRole(UserRole.MERCHANT)
    @PostMapping("/{id}/merchant-reject")
    public Result<Void> merchantReject(@PathVariable("id") Long id, @RequestBody @Valid RejectOrderReq req) {
        orderService.merchantReject(UserContext.getUserId(), id, req.getReason());
        return Result.ok();
    }

    // ======================== 骑手 ========================

    /** 3.9 骑手订单列表：riderId 用 RiderClient.getByUserId 换，其余同 3.5 */
    @Operation(summary = "骑手订单列表")
    @RequireRole(UserRole.RIDER)
    @GetMapping("/rider/list")
    public Result<PageResult<OrderListVO>> riderList(@Valid OrderQueryReq req) {
        return Result.ok(orderService.listByRider(UserContext.getUserId(), req));
    }

    /** 3.10 骑手取货：不是分配给自己的 → 30003；条件更新 40 → 50 WHERE rider_id = ? */
    @Operation(summary = "骑手取货")
    @RequireRole(UserRole.RIDER)
    @PostMapping("/{id}/pickup")
    public Result<Void> pickup(@PathVariable("id") Long id) {
        orderService.pickup(UserContext.getUserId(), id);
        return Result.ok();
    }

    /** 3.11 骑手送达：条件更新 50 → 60，一定要带 rider_id 条件 */
    @Operation(summary = "骑手送达")
    @RequireRole(UserRole.RIDER)
    @PostMapping("/{id}/complete")
    public Result<Void> complete(@PathVariable("id") Long id) {
        orderService.complete(UserContext.getUserId(), id);
        return Result.ok();
    }

    // ======================== 登录即可（Service 里按角色判断） ========================

    /**
     * 3.4 订单详情
     * <p>先读缓存，命中也要判断权限；商户、骑手看到的手机号读出来之后再脱敏，缓存里存原始数据
     */
    @Operation(summary = "订单详情")
    @GetMapping("/{id}")
    public Result<OrderDetailVO> detail(@PathVariable("id") Long id) {
        // 三种角色都能调，能不能看由 Service 按角色判断，所以要把 role 也传进去
        return Result.ok(orderService.detail(UserContext.getUserId(), UserContext.getRole(), id));
    }

    /** 3.12 订单状态流水：权限同 3.4，按 create_time 正序 */
    @Operation(summary = "订单状态流水")
    @GetMapping("/{id}/status-log")
    public Result<List<OrderStatusLogVO>> statusLog(@PathVariable("id") Long id) {
        return Result.ok(orderService.listStatusLog(UserContext.getUserId(), UserContext.getRole(), id));
    }
}
