package com.delivery.order.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.result.PageResult;
import com.delivery.order.dto.CreateOrderReq;
import com.delivery.order.dto.OrderQueryReq;
import com.delivery.order.entity.Order;
import com.delivery.order.vo.CreateOrderVO;
import com.delivery.order.vo.OrderDetailVO;
import com.delivery.order.vo.OrderListVO;
import com.delivery.order.vo.OrderStatusLogVO;
import com.delivery.order.vo.PayVO;

import java.util.List;

/**
 * 订单（接口文档第 3 章）
 * <p>
 * userId（以及 3.4 需要的 role）由 Controller 从 UserContext 取出后传进来，和其他服务保持一致。
 */
public interface OrderService extends IService<Order> {

    /** 3.1 创建订单 */
    CreateOrderVO create(Long userId, CreateOrderReq req);

    /** 3.2 支付（模拟） */
    PayVO pay(Long userId, Long orderId);

    /** 3.3 用户取消（待支付、待商户接单可取消），reason 可以为 null */
    void cancelByUser(Long userId, Long orderId, String reason);

    /** 3.4 订单详情，按角色判断能不能看、要不要脱敏 */
    OrderDetailVO detail(Long userId, UserRole role, Long orderId);

    /** 3.5 用户订单列表 */
    PageResult<OrderListVO> listByUser(Long userId, OrderQueryReq req);

    /** 3.6 商户订单列表，userId 是商户的账号 id，内部换成 merchantId */
    PageResult<OrderListVO> listByMerchant(Long userId, OrderQueryReq req);

    /** 3.7 商户接单 20 → 30，通知派单 */
    void merchantAccept(Long userId, Long orderId);

    /** 3.8 商户拒单 20 → 90，退款 + 回补库存 */
    void merchantReject(Long userId, Long orderId, String reason);

    /** 3.9 骑手订单列表，userId 是骑手的账号 id，内部换成 riderId */
    PageResult<OrderListVO> listByRider(Long userId, OrderQueryReq req);

    /** 3.10 骑手取货 40 → 50 */
    void pickup(Long userId, Long orderId);

    /** 3.11 骑手送达 50 → 60 */
    void complete(Long userId, Long orderId);

    /** 3.12 订单状态流水，权限同 3.4 */
    List<OrderStatusLogVO> listStatusLog(Long userId, UserRole role, Long orderId);

    /** 3.13 支付超时自动取消（MQ 消费者调用），已支付 / 已取消时什么都不做 */
    void cancelByTimeout(Long orderId);

    /** 3.14 派单失败自动取消并退款（MQ 消费者调用），订单不是"待骑手接单"时什么都不做 */
    void cancelByDispatchFailed(Long orderId);

    /** 3.16 缺货自动取消（MQ 消费者调用，幂等） */
    void cancelByStockShortage(Long orderId);

    /** 6.3.1 抢单成功后分配骑手 30 → 40，返回是否成功（幂等） */
    boolean assignRider(Long orderId, Long riderId);

    /** 6.3.2 订单简要信息 */
    OrderBriefDTO getBrief(Long orderId);
}
