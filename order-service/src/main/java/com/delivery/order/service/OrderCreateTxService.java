package com.delivery.order.service;

import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.common.core.enums.OrderStatus;
import com.delivery.common.core.enums.PayStatus;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.StockDeductMsg;
import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.order.config.OrderProperties;
import com.delivery.order.dto.CreateOrderReq;
import com.delivery.order.entity.Order;
import com.delivery.order.entity.OrderItem;
import com.delivery.order.entity.OrderStatusLog;
import com.delivery.order.mapper.OrderItemMapper;
import com.delivery.order.mapper.OrderMapper;
import com.delivery.order.mapper.OrderStatusLogMapper;
import com.delivery.order.support.LocalMessageSender;
import com.delivery.order.support.OrderEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 下单的本地事务（接口文档 3.1 第 7 步），单独放一个 Bean。
 * <p>
 * 为什么不直接写在 OrderServiceImpl 里：{@code @Transactional} 靠 Spring 代理生效，同一个类里 this.xxx() 调用不经过代理，注解失效；
 * 而且库存预扣（Try / Cancel，都是 Feign）、删防重复 key 都要在事务<b>外面</b>做（等事务真正提交 / 回滚之后），所以由 OrderServiceImpl 调用这里。
 * <p>
 * 库存由 merchant-service 预扣（TCC，开发文档 11.5），这里只剩本库的写操作，普通本地事务就够了：
 * <pre>
 * insert t_order / t_order_item / t_order_status_log
 * insert t_local_message × 2：支付超时（7.1）、落库扣减（7.8）     ← 提交后自动发出，发不出去定时重发
 * </pre>
 * 远程调用（地址、商户、商品校验）都在调用方、事务开始之前做完，事务里不要有 Feign 调用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCreateTxService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderStatusLogMapper orderStatusLogMapper;
    private final OrderProperties orderProperties;
    private final OrderEventPublisher orderEventPublisher;
    private final LocalMessageSender localMessageSender;

    /** 本地消息的业务类型：落库扣减 */
    public static final String BIZ_STOCK_DEDUCT = "STOCK_DEDUCT";

    /**
     * timeout = 10 秒：merchant-service 的 StockPendingJob 要等事务一定结束了才去判断预扣的结局（问订单在不在），
     * 给事务设上限，它才知道等多久（60 秒）是安全的。
     *
     * @param orderId   调用方提前生成的雪花 id（Try 预扣时已经用它做了幂等标识）
     * @param snapshots merchant-service 6.2.3 返回的商品快照，顺序和请求的 items 一致
     * @return 已经插入数据库的订单
     */
    @Transactional(rollbackFor = Exception.class, timeout = 10)
    public Order createInTx(Long orderId, String orderNo, Long userId, CreateOrderReq req, AddressDTO address,
                            MerchantBriefDTO merchant, List<GoodsSnapshotDTO> snapshots) {
        // 1. 用快照里的单价算金额，不信任前端传的价格（请求体里本来也没有价格）
        BigDecimal goodsAmount = BigDecimal.ZERO;
        List<OrderItem> items = new ArrayList<>(snapshots.size());
        for (GoodsSnapshotDTO snapshot : snapshots) {
            BigDecimal amount = snapshot.getPrice().multiply(BigDecimal.valueOf(snapshot.getQuantity()));
            goodsAmount = goodsAmount.add(amount);

            OrderItem item = new OrderItem();
            item.setOrderId(orderId);
            item.setGoodsId(snapshot.getGoodsId());
            item.setGoodsName(snapshot.getGoodsName());
            item.setPrice(snapshot.getPrice());
            item.setQuantity(snapshot.getQuantity());
            items.add(item);
        }
        goodsAmount = goodsAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal deliveryFee = orderProperties.getDeliveryFee().setScale(2, RoundingMode.HALF_UP);

        // 2. 写订单：商户、收货人信息都存快照，以后商户改名、用户改地址都不影响这笔订单
        Order order = new Order();
        order.setId(orderId);
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        // 唯一索引 (user_id, request_id)：同一个 requestId 第二次插入会抛 DuplicateKeyException，事务回滚，调用方 Cancel 预扣
        order.setRequestId(req.getRequestId());
        order.setMerchantId(merchant.getMerchantId());
        order.setMerchantName(merchant.getName());
        order.setMerchantAddress(merchant.getAddress());
        order.setMerchantLng(merchant.getLng());
        order.setMerchantLat(merchant.getLat());
        order.setStatus(OrderStatus.WAIT_PAY.getCode());
        order.setPayStatus(PayStatus.UNPAID.getCode());
        order.setGoodsAmount(goodsAmount);
        order.setDeliveryFee(deliveryFee);
        order.setTotalAmount(goodsAmount.add(deliveryFee));
        order.setReceiverName(address.getContact());
        order.setReceiverPhone(address.getPhone());
        order.setReceiverAddress(address.getAddress());
        order.setReceiverLng(address.getLng());
        order.setReceiverLat(address.getLat());
        order.setRemark(req.getRemark());
        orderMapper.insert(order);

        for (OrderItem item : items) {
            orderItemMapper.insert(item);
        }

        // 3. 状态流水：创建订单那条 fromStatus 为 null
        OrderStatusLog statusLog = new OrderStatusLog();
        statusLog.setOrderId(orderId);
        statusLog.setFromStatus(null);
        statusLog.setToStatus(OrderStatus.WAIT_PAY.getCode());
        statusLog.setOperatorId(userId);
        statusLog.setOperatorRole(UserRole.USER.name());
        statusLog.setRemark("用户下单");
        orderStatusLogMapper.insert(statusLog);

        // 4. 支付超时消息（7.1）、落库扣减消息（7.8）写进本地消息表，和订单一起提交 / 回滚，提交后自动发出
        orderEventPublisher.payTimeoutInLocalTx(orderId);
        saveStockDeductMessage(order, items);

        return order;
    }

    /**
     * 让 merchant-service 把 Redis 的预扣落到 MySQL，同时它也是预扣 TCC 的 Confirm（merchant 收到后删在途记录）。
     * 消息丢不得：丢了 MySQL 就一直比 Redis 多，在途记录也要等兜底任务处理，所以走本地消息表，和订单一起提交
     */
    private void saveStockDeductMessage(Order order, List<OrderItem> items) {
        List<StockRestoreMsg.Item> msgItems = new ArrayList<>(items.size());
        for (OrderItem item : items) {
            msgItems.add(new StockRestoreMsg.Item(item.getGoodsId(), item.getQuantity()));
        }
        StockDeductMsg msg = new StockDeductMsg();
        msg.setOrderId(order.getId());
        msg.setMerchantId(order.getMerchantId());
        msg.setItems(msgItems);
        localMessageSender.save(BIZ_STOCK_DEDUCT, order.getId(),
                MqConstants.ORDER_EVENT_EXCHANGE, MqConstants.ORDER_STOCK_DEDUCT_KEY, msg);
    }
}
