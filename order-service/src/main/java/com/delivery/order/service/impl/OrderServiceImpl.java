package com.delivery.order.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.merchant.client.MerchantClient;
import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.api.order.enums.OrderErrorCode;
import com.delivery.api.rider.client.RiderClient;
import com.delivery.api.user.client.UserClient;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.common.core.enums.CancelReason;
import com.delivery.common.core.enums.CodeEnum;
import com.delivery.common.core.enums.OrderStatus;
import com.delivery.common.core.enums.PayStatus;
import com.delivery.common.core.enums.PaymentStatus;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.core.util.DesensitizeUtil;
import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.merchant.dto.StockItemDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.order.config.OrderProperties;
import com.delivery.order.dto.CreateOrderItemReq;
import com.delivery.order.dto.CreateOrderReq;
import com.delivery.order.dto.OrderQueryReq;
import com.delivery.order.entity.Order;
import com.delivery.order.entity.OrderItem;
import com.delivery.order.entity.OrderStatusLog;
import com.delivery.order.entity.Payment;
import com.delivery.order.mapper.OrderItemMapper;
import com.delivery.order.mapper.OrderMapper;
import com.delivery.order.mapper.OrderStatusLogMapper;
import com.delivery.order.mapper.PaymentMapper;
import com.delivery.order.service.OrderCreateTxService;
import com.delivery.order.service.SeckillService;
import com.delivery.order.service.OrderService;
import com.delivery.order.support.LocalMessageSender;
import com.delivery.order.support.OrderEventPublisher;
import com.delivery.order.support.OrderNoGenerator;
import com.delivery.order.vo.CreateOrderVO;
import com.delivery.order.vo.OrderDetailVO;
import com.delivery.order.vo.OrderItemVO;
import com.delivery.order.vo.OrderListVO;
import com.delivery.order.vo.OrderStatusLogVO;
import com.delivery.order.vo.PayVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    /** 本地消息的业务类型：回补库存 */
    private static final String BIZ_STOCK_RESTORE = "STOCK_RESTORE";

    private final OrderCreateTxService orderCreateTxService;
    private final UserClient userClient;
    private final MerchantClient merchantClient;
    private final RiderClient riderClient;
    private final OrderItemMapper orderItemMapper;
    private final PaymentMapper paymentMapper;
    private final OrderStatusLogMapper orderStatusLogMapper;
    private final OrderEventPublisher orderEventPublisher;
    private final LocalMessageSender localMessageSender;
    private final OrderProperties orderProperties;
    private final StringRedisTemplate stringRedisTemplate;
    /** common-redis 提供的 RedisTemplate<String, Object>，详情缓存存 OrderDetailVO（JSON，已支持 LocalDateTime） */
    private final RedisTemplate<String, Object> redisTemplate;
    /**
     * 编程式事务：商户、骑手的操作要先用 Feign 查身份，这一步必须在事务外，所以这几个方法不用 @Transactional。
     * Feign 最慢要等 7 秒（连接 2 秒 + 读取 5 秒），放进事务会一直占着数据库连接
     */
    private final TransactionTemplate transactionTemplate;
    private final SeckillService seckillService;

    // ======================== 3.1 创建订单 ========================

    /**
     * 这个方法本身<b>没有</b>事务注解：事务在 {@link OrderCreateTxService#createInTx} 里，只包住写本库的几步。
     * 这里负责事务前后的事：防重复提交、远程校验、库存预扣。
     * <p>
     * 库存预扣是 TCC，order-service 是协调者，库存数据只归 merchant-service（开发文档 11.5、13）：
     * <pre>
     * 远程调用（事务外）：地址、商户、Try 预扣（6.2.3）
     *   → 本地短事务建单（里面写落库扣减消息，它就是 Confirm，提交后才发出）
     *   → 失败：订单确实没建成就 Cancel（6.2.4）
     * </pre>
     */
    @Override
    public CreateOrderVO create(Long userId, CreateOrderReq req) {
        // 1. 防重复提交第一道：SETNX 原子地"判断 + 写入"。不要先 get 判断再 set，两个请求会同时判断为"没提交过"
        String submitKey = RedisKeys.orderSubmit(userId, req.getRequestId());
        Boolean first = stringRedisTemplate.opsForValue()
                .setIfAbsent(submitKey, "1", Duration.ofSeconds(RedisKeys.ORDER_SUBMIT_TTL_SECONDS));
        if (!Boolean.TRUE.equals(first)) {
            // 幂等：第一次已经成功了就返回同一个订单；第一次还在处理中（查不到）才提示重复提交
            return returnExistingOrThrow(userId, req.getRequestId());
        }

        Order order;
        try {
            // 2. 同一个商品不能出现两次（不然 Lua 里同一个商品判断、扣减两次）
            checkNoDuplicateGoods(req);

            // 3. 远程只读校验，都放在事务外面：收货地址快照（10004）、商户（20001 / 20002）
            AddressDTO address = userClient.getAddress(req.getAddressId(), userId).unwrap();
            MerchantBriefDTO merchant = merchantClient.check(req.getMerchantId()).unwrap();

            // 4. 先生成订单 id 和单号：orderId 是这笔预扣的身份，Try / Cancel 都靠它做幂等
            Long orderId = IdWorker.getId();
            String orderNo = OrderNoGenerator.orderNo(orderId);

            // 5. Try：校验商品（20003 / 20004 / 20007）+ 预扣库存（不够 → 20005），返回名称单价快照
            StockTccDTO stockDto = buildStockDTO(orderId, req);
            List<GoodsSnapshotDTO> snapshots = tryStock(stockDto);

            // 6. 本地事务建单，失败且订单确实没建成就 Cancel
            order = createOrCancelStock(orderId, orderNo, userId, req, address, merchant, snapshots, stockDto);
        } catch (DuplicateKeyException e) {
            // 2. 防重复提交第二道：Redis 的 key 已经过期（超过 10 秒）或丢了，被唯一索引 uk_user_request 挡住。
            //    建单事务已经回滚，刚预扣的库存也还回去了。用 requestId 查出第一次的订单返回
            Order existing = findByRequestId(userId, req.getRequestId());
            if (existing != null) {
                log.info("重复下单被唯一索引拦截，返回已有订单 userId={} requestId={} orderId={}",
                        userId, req.getRequestId(), existing.getId());
                return toCreateVO(existing);
            }
            // 查不到说明撞的是别的唯一键（订单号已经由雪花 id 派生，正常不会撞；只剩雪花 workerId 配重了这种部署错误），让用户重试
            stringRedisTemplate.delete(submitKey);
            throw e;
        } catch (RuntimeException e) {
            // 下单失败（库存不足、商户打烊……）要删掉防重复 key，否则用户改完 10 秒内再提交会被误判为重复
            stringRedisTemplate.delete(submitKey);
            throw e;
        }
        // 成功时不删 key，让它 10 秒后自然过期，挡住连点。支付超时、落库扣减两条消息已经在事务提交后自动发出
        return toCreateVO(order);
    }

    private StockTccDTO buildStockDTO(Long orderId, CreateOrderReq req) {
        List<StockItemDTO> items = new ArrayList<>(req.getItems().size());
        for (CreateOrderItemReq item : req.getItems()) {
            StockItemDTO stockItem = new StockItemDTO();
            stockItem.setGoodsId(item.getGoodsId());
            stockItem.setQuantity(item.getQuantity());
            items.add(stockItem);
        }
        StockTccDTO dto = new StockTccDTO();
        dto.setOrderId(orderId);
        dto.setMerchantId(req.getMerchantId());
        dto.setItems(items);
        return dto;
    }

    /**
     * Try 失败时分两种：
     * <ul>
     *     <li><b>业务错误码</b>（20003 / 20004 / 20005 / 20007 / 400）：merchant 明确告诉我们一件都没扣，直接把错误抛给用户；</li>
     *     <li><b>500 / 503 / 其他异常</b>（包括 Feign 超时走降级）：结果不确定，请求可能已经在 merchant 执行了、只是响应没回来，
     *     也可能还卡在路上没执行。都调一次 Cancel：扣了就还回去；没扣是空回滚，同时留下标记，迟到的 Try 不会再扣（防悬挂）。</li>
     * </ul>
     */
    private List<GoodsSnapshotDTO> tryStock(StockTccDTO dto) {
        try {
            return merchantClient.tryStock(dto).unwrap();
        } catch (BizException e) {
            if (!isUncertain(e)) {
                throw e;
            }
            cancelStockQuietly(dto, "Try 结果不确定 code=" + e.getCode());
            throw e;
        } catch (RuntimeException e) {
            cancelStockQuietly(dto, "Try 异常 " + e);
            throw e;
        }
    }

    private boolean isUncertain(BizException e) {
        return CommonErrorCode.SYSTEM_ERROR.getCode().equals(e.getCode())
                || CommonErrorCode.SERVICE_UNAVAILABLE.getCode().equals(e.getCode());
    }

    /**
     * Cancel 本身失败不影响原异常抛出：merchant 那边在途记录还在，它的 StockPendingJob 60 秒后会问我们订单在不在，再补 Cancel
     */
    private void cancelStockQuietly(StockTccDTO dto, String reason) {
        try {
            boolean returned = merchantClient.cancelStock(dto).unwrap();
            log.info("已取消预扣 orderId={} returned={} reason={}", dto.getOrderId(), returned, reason);
        } catch (Exception e) {
            log.error("取消预扣失败，交给 merchant-service 定时任务 orderId={} reason={}", dto.getOrderId(), reason, e);
        }
    }

    /**
     * 建单失败时 Cancel。Cancel 前先查一下订单在不在：极端情况下事务其实提交了、只是返回时连接断了抛异常，
     * 这时订单已经存在，库存不能还 —— 什么都不用做，落库扣减消息已经随事务提交，到了就是 Confirm。
     * <p>
     * 成功时也什么都不用做：Confirm 就是事务里写进本地消息表的落库扣减消息（7.8），merchant 消费时删在途记录。
     */
    private Order createOrCancelStock(Long orderId, String orderNo, Long userId, CreateOrderReq req,
                                      AddressDTO address, MerchantBriefDTO merchant,
                                      List<GoodsSnapshotDTO> snapshots, StockTccDTO stockDto) {
        try {
            return orderCreateTxService.createInTx(orderId, orderNo, userId, req, address, merchant, snapshots);
        } catch (RuntimeException e) {
            boolean exists;
            try {
                exists = getById(orderId) != null;
            } catch (Exception queryError) {
                // 连订单在不在都查不到（数据库挂了）：不能 Cancel，交给 merchant 的定时任务过 60 秒再问
                log.error("建单失败后查询订单失败，预扣交给定时任务 orderId={}", orderId, queryError);
                throw e;
            }
            if (!exists) {
                cancelStockQuietly(stockDto, "建单失败 " + e);
            }
            throw e;
        }
    }

    /**
     * SETNX 失败（10 秒内重复提交）时：
     * <ul>
     *     <li>第一次已经创建成功 → 返回同一个订单。前端拿到的结果和第一次完全一样，比报错体验好；</li>
     *     <li>查不到 → 第一次还在处理中（还在校验、预扣），或者第一次失败了正在删 key → 30004，前端提示稍后查看。</li>
     * </ul>
     */
    private CreateOrderVO returnExistingOrThrow(Long userId, String requestId) {
        Order existing = findByRequestId(userId, requestId);
        if (existing != null) {
            return toCreateVO(existing);
        }
        throw new BizException(OrderErrorCode.REPEAT_SUBMIT);
    }

    /** 走唯一索引 uk_user_request (user_id, request_id) */
    private Order findByRequestId(Long userId, String requestId) {
        return lambdaQuery()
                .eq(Order::getUserId, userId)
                .eq(Order::getRequestId, requestId)
                .one();
    }

    private void checkNoDuplicateGoods(CreateOrderReq req) {
        Set<Long> goodsIds = new HashSet<>();
        for (CreateOrderItemReq item : req.getItems()) {
            if (!goodsIds.add(item.getGoodsId())) {
                throw new BizException(CommonErrorCode.BAD_REQUEST, "同一商品请合并数量后再提交：" + item.getGoodsId());
            }
        }
    }

    private CreateOrderVO toCreateVO(Order order) {
        CreateOrderVO vo = new CreateOrderVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setGoodsAmount(order.getGoodsAmount());
        vo.setDeliveryFee(order.getDeliveryFee());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setPayExpireTime(payExpireTime(order));
        return vo;
    }

    /** 支付截止时间 = 创建时间 + 支付超时分钟数。createTime 由 MyBatis-Plus 自动填充，insert 后实体上就有值 */
    private LocalDateTime payExpireTime(Order order) {
        LocalDateTime createTime = order.getCreateTime() != null ? order.getCreateTime() : LocalDateTime.now();
        return createTime.plusMinutes(orderProperties.getPayTimeoutMinutes());
    }

    // ======================== 3.2 支付（模拟） ========================

    /**
     * 本地事务：条件更新订单 + 写支付记录 + 写流水，要么都成功要么都回滚。
     * 不涉及其他服务，本地事务就够了。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PayVO pay(Long userId, Long orderId) {
        // 1. 订单不存在或不是自己的，都按"不存在"返回，不暴露别人的订单
        Order order = getById(orderId);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }

        // 2. 状态校验：超时取消的给出明确提示，其他非待支付状态统一 30002
        Integer status = order.getStatus();
        if (OrderStatus.CANCELLED.getCode().equals(status)
                && CancelReason.PAY_TIMEOUT.name().equals(order.getCancelReason())) {
            throw new BizException(OrderErrorCode.ORDER_PAY_TIMEOUT);
        }
        if (!OrderStatus.WAIT_PAY.getCode().equals(status)) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        // 3. 兜底：超时消息还没到或者丢了，订单还是待支付，但已经过了截止时间。只拒绝，不在这里改状态
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(payExpireTime(order))) {
            throw new BizException(OrderErrorCode.ORDER_PAY_TIMEOUT);
        }

        // 4. 条件更新 10 → 20：WHERE status = 10 保证和超时取消、重复支付并发时只有一个成功
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.WAIT_MERCHANT_ACCEPT.getCode())
                .set(Order::getPayStatus, PayStatus.PAID.getCode())
                .set(Order::getPayTime, now)
                .eq(Order::getId, orderId)
                .eq(Order::getUserId, userId)
                .eq(Order::getStatus, OrderStatus.WAIT_PAY.getCode())
                .update();
        if (!updated) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        // 5. 支付记录（t_payment.uk_order 唯一键再兜底一次重复支付）
        // 先生成 id：流水号要用它（MyBatis-Plus 的 assign_id 只在 id 为空时才填，提前设了就用这个）
        Payment payment = new Payment();
        payment.setId(IdWorker.getId());
        payment.setPayNo(OrderNoGenerator.payNo(payment.getId()));
        payment.setOrderId(orderId);
        payment.setAmount(order.getTotalAmount());
        payment.setStatus(PaymentStatus.PAID.getCode());
        payment.setPayTime(now);
        paymentMapper.insert(payment);

        // 6. 状态流水
        insertStatusLog(orderId, OrderStatus.WAIT_PAY.getCode(), OrderStatus.WAIT_MERCHANT_ACCEPT.getCode(),
                userId, UserRole.USER, "用户支付");

        // 7. 提交后删详情缓存（延迟双删）
        orderEventPublisher.statusChanged(orderId);

        PayVO vo = new PayVO();
        vo.setOrderId(orderId);
        vo.setPayNo(payment.getPayNo());
        vo.setPayAmount(payment.getAmount());
        vo.setPayTime(now);
        return vo;
    }

    // ======================== 3.3 用户取消 ========================

    /**
     * 纯本地事务，<b>不调用任何远程服务</b>。回补库存用最终一致性（接口文档 3.0"回补库存：本地消息表"）：
     * 订单改成已取消和"要回补库存"这条消息在同一个事务里写入，提交后发 MQ，merchant-service 消费后回补。
     * <p>
     * 以前的写法是在事务最后一步 Feign 调用回补：回补其实成功了、但响应超时时，本地事务回滚，
     * 结果是库存加回去了、订单却没取消，可能超卖。现在最坏情况只是库存晚几秒加回去。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelByUser(Long userId, Long orderId, String reason) {
        // 1. 不存在或不是自己的 → 30001
        Order order = getById(orderId);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }

        // 2. 只有待支付、待商户接单能取消；商户接单后就不能自己取消了
        Integer fromStatus = order.getStatus();
        boolean waitPay = OrderStatus.WAIT_PAY.getCode().equals(fromStatus);
        boolean paid = OrderStatus.WAIT_MERCHANT_ACCEPT.getCode().equals(fromStatus);
        if (!waitPay && !paid) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        // 3. 条件更新：WHERE status = 刚才读到的状态。读和改之间如果被支付、超时取消、商户接单抢先，这里就更新不到
        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelReason, CancelReason.USER_CANCEL.name())
                .set(Order::getCancelRemark, StringUtils.hasText(reason) ? reason.trim() : null)
                .set(Order::getCancelTime, now)
                // 已支付的订单同时把支付状态改成已退款；set 的第一个参数是条件，false 时不拼这一列
                .set(paid, Order::getPayStatus, PayStatus.REFUNDED.getCode())
                .eq(Order::getId, orderId)
                .eq(Order::getUserId, userId)
                .eq(Order::getStatus, fromStatus)
                .update();
        if (!updated) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        // 4. 已支付：模拟退款
        if (paid) {
            refund(orderId, now);
        }

        // 5. 状态流水
        insertStatusLog(orderId, fromStatus, OrderStatus.CANCELLED.getCode(), userId, UserRole.USER,
                StringUtils.hasText(reason) ? "用户取消：" + reason.trim() : "用户取消");

        // 6. 回补库存：插一条本地消息，和上面的修改一起提交；提交后发 MQ，发不出去由定时任务重发
        saveStockRestoreMessage(orderId);

        // 7. 提交后删详情缓存（延迟双删）
        orderEventPublisher.statusChanged(orderId);
    }

    /** 模拟退款：支付记录 已支付 → 已退款。3.8 拒单也用它 */
    private void refund(Long orderId, LocalDateTime now) {
        Payment update = new Payment();
        update.setStatus(PaymentStatus.REFUNDED.getCode());
        update.setRefundTime(now);
        paymentMapper.update(update, Wrappers.<Payment>lambdaUpdate()
                .eq(Payment::getOrderId, orderId)
                .eq(Payment::getStatus, PaymentStatus.PAID.getCode()));
    }

    /**
     * 回补库存（最终一致）：按订单明细组装 StockRestoreMsg，写进本地消息表。必须在事务里调用。
     * 3.8 拒单、3.13 超时取消、3.14 派单失败也用它。
     */
    private void saveStockRestoreMessage(Long orderId) {
        // 秒杀单的库存在本库的 t_seckill_goods，直接在当前事务里加回去，不走跨服务的回补消息
        if (seckillService.restoreIfSeckill(getById(orderId))) {
            return;
        }
        List<OrderItem> items = listItems(orderId);
        List<StockRestoreMsg.Item> msgItems = new ArrayList<>(items.size());
        for (OrderItem item : items) {
            msgItems.add(new StockRestoreMsg.Item(item.getGoodsId(), item.getQuantity()));
        }
        StockRestoreMsg msg = new StockRestoreMsg();
        msg.setOrderId(orderId);
        msg.setItems(msgItems);
        localMessageSender.save(BIZ_STOCK_RESTORE, orderId,
                MqConstants.ORDER_EVENT_EXCHANGE, MqConstants.ORDER_STOCK_RESTORE_KEY, msg);
    }

    // ======================== 3.4 订单详情 ========================

    @Override
    public OrderDetailVO detail(Long userId, UserRole role, Long orderId) {
        // 1. 先读缓存，没有再查库并写缓存（不存在 → 30001）
        OrderDetailVO vo = getDetailCached(orderId);

        // 2. 权限：命中缓存也要判断。缓存是按订单存的，谁来查都会命中
        checkViewPermission(userId, role, vo.getUserId(), vo.getMerchantId(), vo.getRiderId());

        // 3. 脱敏：商户、骑手只看到 138****0001。缓存里存的是原始号码（用户自己要看完整的），
        //    每次读出来的都是一个新对象，在这里改不会影响缓存
        if (role == UserRole.MERCHANT || role == UserRole.RIDER) {
            vo.setReceiverPhone(DesensitizeUtil.phone(vo.getReceiverPhone()));
        }
        return vo;
    }

    /**
     * Cache Aside：读缓存 → 没有就查库 → 写缓存（TTL 10 分钟）。每次状态变化由 OrderEventPublisher 删缓存。
     * <p>
     * 不做互斥重建、不做空值缓存：一个订单只有下单人、商户、骑手三个人看，没有热点；
     * 订单 id 是雪花 id，乱传的 id 打到数据库只是一次主键查询。
     */
    private OrderDetailVO getDetailCached(Long orderId) {
        String key = RedisKeys.orderDetail(orderId);
        Object cached = redisTemplate.opsForValue().get(key);
        if (cached instanceof OrderDetailVO vo) {
            return vo;
        }

        Order order = getById(orderId);
        if (order == null) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        OrderDetailVO vo = toDetailVO(order, listItems(orderId));
        redisTemplate.opsForValue().set(key, vo, Duration.ofMinutes(RedisKeys.ORDER_DETAIL_TTL_MINUTES));
        return vo;
    }

    /**
     * 能不能看这个订单（3.4、3.12 共用）：用户看自己下的、商户看自己店的、骑手看分配给自己的。
     * 不满足一律 30001，不暴露订单是否存在。
     */
    private void checkViewPermission(Long userId, UserRole role, Long orderUserId, Long merchantId, Long riderId) {
        boolean allowed = switch (role) {
            case USER -> userId.equals(orderUserId);
            // 商户、骑手的账号 id 不是档案 id，要用 Feign 换（接口文档 0.7）
            case MERCHANT -> currentMerchantId(userId).equals(merchantId);
            // 还没分配骑手时 riderId 是 null，任何骑手都看不到
            case RIDER -> riderId != null && currentRiderId(userId).equals(riderId);
            default -> false;
        };
        if (!allowed) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
    }

    private OrderDetailVO toDetailVO(Order order, List<OrderItem> items) {
        OrderDetailVO vo = new OrderDetailVO();
        vo.setOrderId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setStatusDesc(statusDesc(order.getStatus()));
        vo.setPayStatus(order.getPayStatus());
        vo.setUserId(order.getUserId());
        vo.setMerchantId(order.getMerchantId());
        vo.setMerchantName(order.getMerchantName());
        vo.setMerchantAddress(order.getMerchantAddress());
        vo.setRiderId(order.getRiderId());
        vo.setGoodsAmount(order.getGoodsAmount());
        vo.setDeliveryFee(order.getDeliveryFee());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setReceiverLng(order.getReceiverLng());
        vo.setReceiverLat(order.getReceiverLat());
        vo.setRemark(order.getRemark());
        vo.setCancelReason(order.getCancelReason());
        vo.setCancelRemark(order.getCancelRemark());
        // 只有待支付时才有支付截止时间
        vo.setPayExpireTime(OrderStatus.WAIT_PAY.getCode().equals(order.getStatus()) ? payExpireTime(order) : null);
        vo.setCreateTime(order.getCreateTime());
        vo.setPayTime(order.getPayTime());
        vo.setAcceptTime(order.getAcceptTime());
        vo.setRiderAcceptTime(order.getRiderAcceptTime());
        vo.setPickupTime(order.getPickupTime());
        vo.setFinishTime(order.getFinishTime());
        vo.setCancelTime(order.getCancelTime());

        // 要用 ArrayList：这个 VO 会存进 Redis，stream().toList() 的不可变集合读回来时 Jackson 还原不了
        List<OrderItemVO> itemVOs = new ArrayList<>(items.size());
        for (OrderItem item : items) {
            OrderItemVO itemVO = new OrderItemVO();
            itemVO.setGoodsId(item.getGoodsId());
            itemVO.setGoodsName(item.getGoodsName());
            itemVO.setPrice(item.getPrice());
            itemVO.setQuantity(item.getQuantity());
            // 表里没有小计这一列，组装时算
            itemVO.setAmount(item.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            itemVOs.add(itemVO);
        }
        vo.setItems(itemVOs);
        return vo;
    }

    // ======================== 3.5 / 3.6 订单列表 ========================

    @Override
    public PageResult<OrderListVO> listByUser(Long userId, OrderQueryReq req) {
        Page<Order> page = lambdaQuery()
                .eq(Order::getUserId, userId)
                .eq(req.getStatus() != null, Order::getStatus, req.getStatus())
                .orderByDesc(Order::getCreateTime)
                .page(new Page<>(req.getPageNum(), req.getPageSize()));
        return toListPage(page);
    }

    /**
     * 商户看不到<b>待支付</b>的订单：用户还没付钱，商户什么都做不了，显示出来只会干扰（接口文档 3.6）。
     */
    @Override
    public PageResult<OrderListVO> listByMerchant(Long userId, OrderQueryReq req) {
        Long merchantId = currentMerchantId(userId);
        Page<Order> page = lambdaQuery()
                .eq(Order::getMerchantId, merchantId)
                .ne(Order::getStatus, OrderStatus.WAIT_PAY.getCode())
                .eq(req.getStatus() != null, Order::getStatus, req.getStatus())
                .orderByDesc(Order::getCreateTime)
                .page(new Page<>(req.getPageNum(), req.getPageSize()));
        return toListPage(page);
    }

    /**
     * 订单分页 → 列表 VO。商品摘要要用到明细：
     * <b>用这一页的 orderId 一次查出所有明细</b>，不要在循环里一单一单查（10 条订单就是 10 次查询，即 N+1 问题）。
     * 3.9 骑手列表也用它。
     */
    private PageResult<OrderListVO> toListPage(Page<Order> page) {
        List<Order> orders = page.getRecords();
        // 这一页没有订单时直接返回，不能去执行 IN ()：空集合拼出来的 SQL 不合法
        if (orders.isEmpty()) {
            return PageResult.of(page.getTotal(), new ArrayList<>());
        }

        List<Long> orderIds = new ArrayList<>(orders.size());
        for (Order order : orders) {
            orderIds.add(order.getId());
        }
        List<OrderItem> allItems = orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .in(OrderItem::getOrderId, orderIds)
                .orderByAsc(OrderItem::getId));
        // 按 orderId 分组：orderId → 这笔订单的明细
        Map<Long, List<OrderItem>> itemsByOrder = new HashMap<>();
        for (OrderItem item : allItems) {
            itemsByOrder.computeIfAbsent(item.getOrderId(), k -> new ArrayList<>()).add(item);
        }

        List<OrderListVO> records = new ArrayList<>(orders.size());
        for (Order order : orders) {
            OrderListVO vo = new OrderListVO();
            vo.setOrderId(order.getId());
            vo.setOrderNo(order.getOrderNo());
            vo.setStatus(order.getStatus());
            vo.setStatusDesc(statusDesc(order.getStatus()));
            vo.setMerchantId(order.getMerchantId());
            vo.setMerchantName(order.getMerchantName());
            vo.setTotalAmount(order.getTotalAmount());
            vo.setItemSummary(itemSummary(itemsByOrder.getOrDefault(order.getId(), List.of())));
            vo.setCreateTime(order.getCreateTime());
            records.add(vo);
        }
        return PageResult.of(page.getTotal(), records);
    }

    /** "鲜牛奶 x2"；不止一种商品时 "鲜牛奶 x2 等 3 件"（3 是所有商品数量之和） */
    private String itemSummary(List<OrderItem> items) {
        if (items.isEmpty()) {
            return "";
        }
        OrderItem first = items.get(0);
        String summary = first.getGoodsName() + " x" + first.getQuantity();
        if (items.size() > 1) {
            int total = 0;
            for (OrderItem item : items) {
                total += item.getQuantity();
            }
            summary += " 等 " + total + " 件";
        }
        return summary;
    }

    // ======================== 3.7 / 3.8 商户接单、拒单 ========================

    @Override
    public void merchantAccept(Long userId, Long orderId) {
        Long merchantId = currentMerchantId(userId);
        transactionTemplate.executeWithoutResult(status -> doMerchantAccept(userId, merchantId, orderId));
    }

    /** 在事务里执行，只有数据库操作 */
    private void doMerchantAccept(Long userId, Long merchantId, Long orderId) {
        Order order = getMerchantOrder(merchantId, orderId);

        // 条件更新 20 → 30，同时带上 merchant_id（双保险）。用户同时取消的话，只有一个能成功
        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.WAIT_RIDER.getCode())
                .set(Order::getAcceptTime, now)
                .eq(Order::getId, orderId)
                .eq(Order::getMerchantId, merchantId)
                .eq(Order::getStatus, OrderStatus.WAIT_MERCHANT_ACCEPT.getCode())
                .update();
        if (!updated) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        insertStatusLog(orderId, OrderStatus.WAIT_MERCHANT_ACCEPT.getCode(), OrderStatus.WAIT_RIDER.getCode(),
                userId, UserRole.MERCHANT, "商户接单");

        // 通知 dispatch-service 派单（商户坐标、收货地址都用订单上的快照，不用再调 merchant-service）
        orderEventPublisher.orderAccepted(order);
        orderEventPublisher.statusChanged(orderId);
    }

    /** 和 3.3 用户取消"已支付"的分支一样：改成已取消 + 退款 + 回补库存，只是操作人是商户 */
    @Override
    public void merchantReject(Long userId, Long orderId, String reason) {
        Long merchantId = currentMerchantId(userId);
        transactionTemplate.executeWithoutResult(status -> doMerchantReject(userId, merchantId, orderId, reason));
    }

    /** 在事务里执行，只有数据库操作 */
    private void doMerchantReject(Long userId, Long merchantId, Long orderId, String reason) {
        getMerchantOrder(merchantId, orderId);

        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelReason, CancelReason.MERCHANT_REJECT.name())
                .set(Order::getCancelRemark, reason.trim())
                .set(Order::getCancelTime, now)
                // 能拒单的一定是已支付的（20），所以直接改成已退款
                .set(Order::getPayStatus, PayStatus.REFUNDED.getCode())
                .eq(Order::getId, orderId)
                .eq(Order::getMerchantId, merchantId)
                .eq(Order::getStatus, OrderStatus.WAIT_MERCHANT_ACCEPT.getCode())
                .update();
        if (!updated) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        refund(orderId, now);
        insertStatusLog(orderId, OrderStatus.WAIT_MERCHANT_ACCEPT.getCode(), OrderStatus.CANCELLED.getCode(),
                userId, UserRole.MERCHANT, "商户拒单：" + reason.trim());
        saveStockRestoreMessage(orderId);
        orderEventPublisher.statusChanged(orderId);
    }

    /** 商户操作的订单：不存在 → 30001；不是自己店的 → 30003（写操作明确返回"无权操作"，见接口文档 3.0） */
    private Order getMerchantOrder(Long merchantId, Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        if (!merchantId.equals(order.getMerchantId())) {
            throw new BizException(OrderErrorCode.ORDER_NO_PERMISSION);
        }
        return order;
    }

    // ======================== 3.9 ~ 3.11 骑手 ========================

    @Override
    public PageResult<OrderListVO> listByRider(Long userId, OrderQueryReq req) {
        Long riderId = currentRiderId(userId);
        Page<Order> page = lambdaQuery()
                .eq(Order::getRiderId, riderId)
                .eq(req.getStatus() != null, Order::getStatus, req.getStatus())
                .orderByDesc(Order::getCreateTime)
                .page(new Page<>(req.getPageNum(), req.getPageSize()));
        return toListPage(page);
    }

    @Override
    public void pickup(Long userId, Long orderId) {
        Long riderId = currentRiderId(userId);
        transactionTemplate.executeWithoutResult(status -> changeByRider(userId, riderId, orderId,
                OrderStatus.RIDER_ACCEPTED, OrderStatus.DELIVERING, Order::getPickupTime, "骑手取货"));
    }

    @Override
    public void complete(Long userId, Long orderId) {
        Long riderId = currentRiderId(userId);
        transactionTemplate.executeWithoutResult(status -> changeByRider(userId, riderId, orderId,
                OrderStatus.DELIVERING, OrderStatus.COMPLETED, Order::getFinishTime, "骑手送达"));
    }

    /**
     * 骑手推进订单状态（取货、送达共用）。在事务里执行，riderId 由调用方在事务外查好。
     *
     * @param timeColumn 要记录时间的列：取货 pickup_time、送达 finish_time
     */
    private void changeByRider(Long userId, Long riderId, Long orderId, OrderStatus from, OrderStatus to,
                               SFunction<Order, ?> timeColumn, String remark) {
        Order order = getById(orderId);
        if (order == null) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        if (!riderId.equals(order.getRiderId())) {
            throw new BizException(OrderErrorCode.ORDER_NO_PERMISSION);
        }

        // 一定要带 rider_id 条件：否则任何骑手都能把别人的订单点成已取货、已完成
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, to.getCode())
                .set(timeColumn, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getRiderId, riderId)
                .eq(Order::getStatus, from.getCode())
                .update();
        if (!updated) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        insertStatusLog(orderId, from.getCode(), to.getCode(), userId, UserRole.RIDER, remark);
        orderEventPublisher.statusChanged(orderId);
    }

    // ======================== 3.12 状态流水 ========================

    @Override
    public List<OrderStatusLogVO> listStatusLog(Long userId, UserRole role, Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        // 和 3.4 共用一个权限判断
        checkViewPermission(userId, role, order.getUserId(), order.getMerchantId(), order.getRiderId());

        List<OrderStatusLog> logs = orderStatusLogMapper.selectList(Wrappers.<OrderStatusLog>lambdaQuery()
                .eq(OrderStatusLog::getOrderId, orderId)
                // 同一秒内可能有多条，再按 id（雪花 id 递增）排一次，保证顺序稳定
                .orderByAsc(OrderStatusLog::getCreateTime)
                .orderByAsc(OrderStatusLog::getId));
        List<OrderStatusLogVO> result = new ArrayList<>(logs.size());
        for (OrderStatusLog statusLog : logs) {
            OrderStatusLogVO vo = new OrderStatusLogVO();
            vo.setFromStatus(statusLog.getFromStatus());
            vo.setToStatus(statusLog.getToStatus());
            vo.setToStatusDesc(statusDesc(statusLog.getToStatus()));
            vo.setOperatorRole(statusLog.getOperatorRole());
            vo.setRemark(statusLog.getRemark());
            vo.setCreateTime(statusLog.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    // ======================== 3.13 支付超时自动取消 ========================

    /**
     * MQ 消费者调用，消费线程里没有登录用户。
     * <p>
     * <b>幂等不需要消费记录表</b>：条件更新 {@code WHERE status = 10} 本身就是幂等的——
     * 同一条消息来第二次时订单已经是 90，更新不到，直接返回。用户已经支付（20）或已经取消（90）也一样。
     * 只有业务操作本身不幂等时（比如"余额 +10"），才需要 t_mq_consume_log 记住"这条消息处理过了"。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelByTimeout(Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            log.warn("超时取消：订单不存在 orderId={}", orderId);
            return;
        }

        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelReason, CancelReason.PAY_TIMEOUT.name())
                .set(Order::getCancelTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, OrderStatus.WAIT_PAY.getCode())
                .update();
        if (!updated) {
            // 正常情况：用户已经支付或已经取消，什么都不用做
            log.debug("超时取消跳过，订单状态已变 orderId={} status={}", orderId, order.getStatus());
            return;
        }

        // 系统操作：operatorId = null，operatorRole = SYSTEM
        insertStatusLog(orderId, OrderStatus.WAIT_PAY.getCode(), OrderStatus.CANCELLED.getCode(),
                null, null, "支付超时自动取消");
        saveStockRestoreMessage(orderId);
        orderEventPublisher.statusChanged(orderId);
    }

    // ======================== 3.14 派单失败自动取消 ========================

    /**
     * MQ 消费者调用，消费线程里没有登录用户。和商户拒单一样：已取消 + 退款 + 回补库存，只是操作人是系统。
     * <p>
     * 幂等靠条件更新 {@code WHERE status = 30}：同一条消息来第二次时订单已经是 90，更新不到，直接返回，不会重复退款、重复回补。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelByDispatchFailed(Long orderId) {
        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelReason, CancelReason.DISPATCH_TIMEOUT.name())
                .set(Order::getCancelTime, now)
                // 能走到"待骑手接单"的一定是已支付的，所以直接改成已退款
                .set(Order::getPayStatus, PayStatus.REFUNDED.getCode())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, OrderStatus.WAIT_RIDER.getCode())
                .update();
        if (!updated) {
            log.info("派单失败取消跳过，订单不是待骑手接单状态 orderId={}", orderId);
            return;
        }

        refund(orderId, now);
        // 系统操作：operatorId = null，operatorRole = SYSTEM
        insertStatusLog(orderId, OrderStatus.WAIT_RIDER.getCode(), OrderStatus.CANCELLED.getCode(),
                null, null, "派单超时无骑手接单，自动取消并退款");
        saveStockRestoreMessage(orderId);
        orderEventPublisher.statusChanged(orderId);
    }

    // ======================== 3.16 缺货自动取消 ========================

    /**
     * MQ 消费者调用（接口文档 3.16）：merchant-service 落库扣减时发现 MySQL 不够（Redis 数据丢过才会出现），通知这里取消。
     * <ul>
     *     <li>只有待支付（10）、待商户接单（20）能取消；已支付的退款。商户已经接单了说明货是有的，不取消，只打日志；</li>
     *     <li>回补消息照常发、带全部商品：哪些真的要加回去由 merchant-service 按扣减流水判断，缺货的那件不加（接口文档 7.5）；</li>
     *     <li>幂等靠条件更新 WHERE status = 刚读到的状态，重复消息第二次更新不到，直接返回。</li>
     * </ul>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelByStockShortage(Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            log.warn("缺货取消：订单不存在 orderId={}", orderId);
            return;
        }
        Integer fromStatus = order.getStatus();
        boolean waitPay = OrderStatus.WAIT_PAY.getCode().equals(fromStatus);
        boolean paid = OrderStatus.WAIT_MERCHANT_ACCEPT.getCode().equals(fromStatus);
        if (!waitPay && !paid) {
            log.warn("缺货取消跳过，订单状态不允许 orderId={} status={}", orderId, fromStatus);
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.CANCELLED.getCode())
                .set(Order::getCancelReason, CancelReason.OUT_OF_STOCK.name())
                .set(Order::getCancelTime, now)
                .set(paid, Order::getPayStatus, PayStatus.REFUNDED.getCode())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, fromStatus)
                .update();
        if (!updated) {
            log.info("缺货取消跳过，订单状态已变 orderId={}", orderId);
            return;
        }
        if (paid) {
            refund(orderId, now);
        }
        insertStatusLog(orderId, fromStatus, OrderStatus.CANCELLED.getCode(), null, null,
                paid ? "商品缺货，自动取消并退款" : "商品缺货，自动取消");
        saveStockRestoreMessage(orderId);
        orderEventPublisher.statusChanged(orderId);
    }

    // ======================== 6.3 内部接口 ========================

    /**
     * 6.3.1 dispatch-service 抢单时调用（多单模式）。
     * <ul>
     *     <li>返回 false：订单被别人抢走、已取消——这是正常的业务结果，不抛异常；</li>
     *     <li>抛 30006：这个骑手手上的单已经满了——是骑手这一方的原因，dispatch 原样返回给骑手。</li>
     * </ul>
     * <b>并发前提</b>：dispatch 抢单时先拿骑手锁 {@code lock:grab:rider:{riderId}}，同一个骑手的抢单请求排队执行，
     * 所以下面"先数一下手上几单、再分配"中间不会插进同一个骑手的另一单。万一锁失效，最多多带一单，不会出错到无法处理。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean assignRider(Long orderId, Long riderId) {
        Order order = getById(orderId);
        if (order == null) {
            return false;
        }

        // 1. 幂等放在最前面：dispatch 重试（比如第一次响应超时）时，订单已经是这个骑手的了，直接成功。
        //    要在数单数之前判断，否则这一单本身也被算进去，可能被误判为"满了"
        if (riderId.equals(order.getRiderId())) {
            return true;
        }

        // 2. 单数上限：手上"骑手已接单 + 配送中"的单直接从订单表数，不在骑手身上另外记一个计数
        //    （走 idx_rider 索引）。订单表是权威数据，不存在"计数和订单对不上"的问题
        long activeOrders = lambdaQuery()
                .eq(Order::getRiderId, riderId)
                .in(Order::getStatus, OrderStatus.RIDER_ACCEPTED.getCode(), OrderStatus.DELIVERING.getCode())
                .count();
        if (activeOrders >= orderProperties.getRiderMaxOrders()) {
            throw new BizException(OrderErrorCode.RIDER_ORDER_FULL);
        }

        // 3. 条件更新 30 → 40：订单已被别人抢走或已取消，就更新不到
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, OrderStatus.RIDER_ACCEPTED.getCode())
                .set(Order::getRiderId, riderId)
                .set(Order::getRiderAcceptTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, OrderStatus.WAIT_RIDER.getCode())
                .update();
        if (!updated) {
            // 再查一次兜底：第 1 步和第 3 步之间，同一个请求的重试恰好已经分配成功了
            Order latest = getById(orderId);
            return latest != null && riderId.equals(latest.getRiderId());
        }

        // 这里只知道 riderId，不知道骑手的账号 id，operatorId 记 null，remark 里写上 riderId
        insertStatusLog(orderId, OrderStatus.WAIT_RIDER.getCode(), OrderStatus.RIDER_ACCEPTED.getCode(),
                null, UserRole.RIDER, "骑手抢单 riderId=" + riderId);
        orderEventPublisher.statusChanged(orderId);
        return true;
    }

    @Override
    public OrderBriefDTO getBrief(Long orderId) {
        Order order = getById(orderId);
        if (order == null) {
            throw new BizException(OrderErrorCode.ORDER_NOT_FOUND);
        }
        // DTO 叫 orderId、实体叫 id，BeanUtils 拷不过去，手动 set
        OrderBriefDTO dto = new OrderBriefDTO();
        dto.setOrderId(order.getId());
        dto.setStatus(order.getStatus());
        dto.setUserId(order.getUserId());
        dto.setMerchantId(order.getMerchantId());
        dto.setRiderId(order.getRiderId());
        return dto;
    }

    // ======================== 公共方法 ========================

    /** 商户账号 id → merchantId（6.2.2）。还没创建商户档案 → 20001 */
    private Long currentMerchantId(Long userId) {
        return merchantClient.getByUserId(userId).unwrap().getMerchantId();
    }

    /** 骑手账号 id → riderId（6.4.3）。还没创建骑手档案 → 40001 */
    private Long currentRiderId(Long userId) {
        return riderClient.getByUserId(userId).unwrap().getRiderId();
    }

    private List<OrderItem> listItems(Long orderId) {
        return orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .eq(OrderItem::getOrderId, orderId)
                .orderByAsc(OrderItem::getId));
    }

    private String statusDesc(Integer status) {
        return CodeEnum.descOf(OrderStatus.class, status);
    }

    /** 写一条状态流水。后面的取消、接单、取货、送达都复用它 */
    private void insertStatusLog(Long orderId, Integer fromStatus, Integer toStatus,
                                 Long operatorId, UserRole operatorRole, String remark) {
        OrderStatusLog statusLog = new OrderStatusLog();
        statusLog.setOrderId(orderId);
        statusLog.setFromStatus(fromStatus);
        statusLog.setToStatus(toStatus);
        statusLog.setOperatorId(operatorId);
        // 系统操作（超时取消）传 null，记为 SYSTEM
        statusLog.setOperatorRole(operatorRole == null ? "SYSTEM" : operatorRole.name());
        statusLog.setRemark(remark);
        orderStatusLogMapper.insert(statusLog);
    }
}
