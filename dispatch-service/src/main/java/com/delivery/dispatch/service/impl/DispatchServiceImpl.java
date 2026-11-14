package com.delivery.dispatch.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.delivery.api.dispatch.enums.DispatchErrorCode;
import com.delivery.api.order.client.OrderClient;
import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.api.order.enums.OrderErrorCode;
import com.delivery.api.rider.client.RiderClient;
import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.api.rider.enums.RiderErrorCode;
import com.delivery.common.core.enums.CodeEnum;
import com.delivery.common.core.enums.DispatchStatus;
import com.delivery.common.core.enums.OrderStatus;
import com.delivery.common.core.enums.RiderWorkStatus;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.result.Result;
import com.delivery.common.mq.constant.MqConstants;
import com.delivery.common.mq.message.DispatchFailedMsg;
import com.delivery.common.mq.message.DispatchTimeoutMsg;
import com.delivery.common.mq.message.OrderAcceptedMsg;
import com.delivery.common.redis.constant.RedisKeys;
import com.delivery.dispatch.config.DispatchProperties;
import com.delivery.dispatch.entity.DispatchNotify;
import com.delivery.dispatch.entity.DispatchTask;
import com.delivery.dispatch.mapper.DispatchNotifyMapper;
import com.delivery.dispatch.mapper.DispatchTaskMapper;
import com.delivery.dispatch.service.DispatchService;
import com.delivery.dispatch.support.LocalMessageSender;
import com.delivery.dispatch.vo.AvailableTaskVO;
import com.delivery.dispatch.vo.DispatchTaskVO;
import com.delivery.dispatch.vo.GrabResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchServiceImpl implements DispatchService {

    /** 本地消息的业务类型：派单延迟消息 */
    private static final String BIZ_DISPATCH_TIMEOUT = "DISPATCH_TIMEOUT";

    /** 本地消息的业务类型：派单失败，通知 order-service 取消订单并退款 */
    private static final String BIZ_DISPATCH_FAILED = "DISPATCH_FAILED";

    /** 5.2 骑手锁最多等几秒 */
    private static final long GRAB_RIDER_LOCK_WAIT_SECONDS = 3;

    /** 5.5 订单锁最多等几秒 */
    private static final long TIMEOUT_LOCK_WAIT_SECONDS = 5;

    private final RiderClient riderClient;
    private final DispatchTaskMapper dispatchTaskMapper;
    private final DispatchNotifyMapper dispatchNotifyMapper;
    private final LocalMessageSender localMessageSender;
    private final DispatchProperties dispatchProperties;
    private final OrderClient orderClient;
    private final RedissonClient redissonClient;
    /**
     * 编程式事务：用它精确圈定事务范围。本类的规则是<b>事务里只放数据库操作</b>：
     * Feign 调用最慢要等 7 秒（连接 2 秒 + 读取 5 秒），放进事务会一直占着数据库连接，下游一慢连接池就被耗尽。
     */
    private final TransactionTemplate transactionTemplate;
    // ======================== 5.4 建派单任务 ========================

    /**
     * 先在事务外查好附近骑手，再开事务写库。
     * 建任务、写推送记录、写延迟消息（本地消息表）<b>在同一个本地事务里</b>：要么都成功，要么都没有。
     * 提交后 LocalMessageSender 立即把延迟消息发出去；RabbitMQ 不可用时由定时任务重发，任务不会卡住。
     */
    @Override
    public void createTask(OrderAcceptedMsg msg) {
        // 1. 组装任务：商户、收货人、配送费从消息里拷（OrderAcceptedMsg 和 DispatchTask 这些字段同名同类型，BeanUtils 能拷过去）
        DispatchTask task = new DispatchTask();
        BeanUtils.copyProperties(msg, task);
        task.setStatus(DispatchStatus.WAITING.getCode());
        task.setRound(1);
        task.setRadius(dispatchProperties.radiusOfRound(1));

        // 2. 远程调用放在事务外。消息重复投递时这里会多查一次，代价很小，真正的幂等靠下面的 uk_order
        List<NearbyRiderDTO> riders = findNearbyRiders(task);

        // 3. 开事务，只写库
        transactionTemplate.executeWithoutResult(status -> saveNewTask(task, riders));
    }

    /** 在事务里执行：建任务 + 推送记录 + 第 1 轮延迟消息 */
    private void saveNewTask(DispatchTask task, List<NearbyRiderDTO> riders) {
        // 唯一键 uk_order 冲突 = 这个订单已经建过任务（消息重复投递）→ 正常返回，Listener 会 ACK
        try {
            dispatchTaskMapper.insert(task);
        } catch (DuplicateKeyException e) {
            log.info("派单任务已存在，跳过 orderId={}", task.getOrderId());
            return;
        }

        // 写推送记录（没有骑手就不写）
        saveNotifies(task, riders);

        // 第 1 轮的延迟消息：在循环外面，不管有没有骑手都要发——没有骑手时，2 分钟后扩大半径再找
        saveDelayMessage(task);
    }

    // ======================== 5.1 可抢订单列表 ========================

    /**
     * "推送给我的"就是 5.4（以及 5.5 每一轮）写进 t_dispatch_notify 的记录：
     * 半径内、有心跳、在线的骑手，每人一条。这里把推送给当前骑手、并且还没人抢的任务查出来。
     * <p>
     * 只展示，不判断骑手是否在线、单数满没满：能不能抢由 5.2 决定。
     */
    @Override
    public List<AvailableTaskVO> listAvailable(Long userId) {
        // 账号 id → 骑手档案 id。没有档案时 unwrap() 直接抛出 40001
        Result<RiderBriefDTO> result = riderClient.getByUserId(userId);
        RiderBriefDTO rider = result.unwrap();
        Long riderId = rider.getRiderId();

        // 一条 SQL 查出来（JOIN + 子查询），不在 Java 里循环查；没有可抢的单就是空列表
        return dispatchTaskMapper.selectAvailable(riderId);
    }

    // ======================== 还没写的（你来实现，写完删掉 throw） ========================

    // ======================== 5.2 抢单 ========================

    /**
     * 抢单。两把 Redisson 锁 + 订单服务的条件更新，三层保证正确：
     * <pre>
     * 骑手锁 lock:grab:rider:{riderId}  同一个骑手的抢单请求排队 → order-service"先数单数再分配"不会被他自己的另一单打断
     * 订单锁 lock:grab:{orderId}        同一个订单只能一个骑手在抢；也和 5.5 超时处理互斥
     * order 6.3.1 条件更新 30 → 40       锁万一失效（过期、Redis 主从切换），数据库这一层也保证一单只给一个人
     * </pre>
     * 加锁顺序固定：先骑手锁、再订单锁；释放时反过来。所有请求顺序一致，不会死锁。
     * <p>
     * 没有 {@code @Transactional}：这里只有一条 UPDATE（第 6 步），而且中间夹着远程调用，不该把远程调用包进本地事务里。
     */
    @Override
    public GrabResultVO grab(Long userId, Long orderId) {
        // 1. 当前骑手：没有档案 → unwrap() 抛 40001；离线 → 40003
        RiderBriefDTO rider = riderClient.getByUserId(userId).unwrap();
        if (!RiderWorkStatus.ONLINE.getCode().equals(rider.getWorkStatus())) {
            throw new BizException(RiderErrorCode.RIDER_OFFLINE);
        }
        Long riderId = rider.getRiderId();

        RLock riderLock = redissonClient.getLock(RedisKeys.grabRiderLock(riderId));
        RLock orderLock = redissonClient.getLock(RedisKeys.grabLock(orderId));
        boolean riderLocked = false;
        boolean orderLocked = false;
        try {
            // 2. 骑手锁：最多等 3 秒（同一个骑手连点两单时，第二个请求排队等第一个做完）
            //    不传租期 → Redisson 看门狗每 10 秒自动续期（默认 30 秒），业务没做完锁不会提前过期；
            //    如果写死 10 秒租期，而 Feign 调用慢（读超时 5 秒，加上重试），锁可能在业务做到一半时就过期了
            riderLocked = riderLock.tryLock(GRAB_RIDER_LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
            if (!riderLocked) {
                throw new BizException(DispatchErrorCode.GRAB_TOO_FREQUENT);
            }
            // 3. 订单锁：不等待，拿不到说明别的骑手正在抢这一单，先到先得
            orderLocked = orderLock.tryLock(0, TimeUnit.SECONDS);
            if (!orderLocked) {
                throw new BizException(DispatchErrorCode.ORDER_GRABBED);
            }
            return doGrab(riderId, orderId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException(DispatchErrorCode.GRAB_TOO_FREQUENT);
        } finally {
            // 7. 先放订单锁，再放骑手锁；只释放自己拿到的（没拿到就 unlock 会抛 IllegalMonitorStateException）
            if (orderLocked && orderLock.isHeldByCurrentThread()) {
                orderLock.unlock();
            }
            if (riderLocked && riderLock.isHeldByCurrentThread()) {
                riderLock.unlock();
            }
        }
    }

    /** 拿到两把锁之后执行：查任务 → 调订单服务分配 → 改自己的任务 */
    private GrabResultVO doGrab(Long riderId, Long orderId) {
        // 4. 查任务。order_id 不是主键，不能 selectById，要按列查；uk_order 保证最多一条
        DispatchTask task = dispatchTaskMapper.selectOne(Wrappers.<DispatchTask>lambdaQuery()
                .eq(DispatchTask::getOrderId, orderId));
        if (task == null) {
            throw new BizException(DispatchErrorCode.TASK_NOT_FOUND);
        }
        // 幂等：上次已经抢到了（比如响应在网络上丢了，骑手又点了一次）→ 直接返回成功
        if (DispatchStatus.GRABBED.getCode().equals(task.getStatus()) && riderId.equals(task.getRiderId())) {
            return toGrabResult(task.getOrderId(), riderId, task.getGrabTime());
        }
        // 被别人抢走、已经超时 → 50001
        if (!DispatchStatus.WAITING.getCode().equals(task.getStatus())) {
            throw new BizException(DispatchErrorCode.ORDER_GRABBED);
        }

        // 5. 让订单服务分配骑手（order 6.3.1，同步调用，等它做完才往下走）。它内部会：
        //    - 数这个骑手手上 40、50 的单，满了抛 30006 → unwrap() 原样抛出，骑手看到"手上订单已达上限"
        //    - 条件更新订单 30 → 40；更新不到（被别人抢了 / 已取消）返回 false
        //    返回值就是结果，不需要订单服务再"通知回来"
        Boolean assigned = orderClient.assignRider(orderId, riderId).unwrap();
        if (!Boolean.TRUE.equals(assigned)) {
            throw new BizException(OrderErrorCode.ORDER_STATUS_CHANGED);
        }

        // 6. 订单已经是这个骑手的了 → 改自己的任务：条件更新 10 → 20
        LocalDateTime now = LocalDateTime.now();
        DispatchTask update = new DispatchTask();
        update.setStatus(DispatchStatus.GRABBED.getCode());
        update.setRiderId(riderId);
        update.setGrabTime(now);
        int rows = dispatchTaskMapper.update(update, Wrappers.<DispatchTask>lambdaUpdate()
                .eq(DispatchTask::getId, task.getId())
                .eq(DispatchTask::getStatus, DispatchStatus.WAITING.getCode()));
        if (rows == 0) {
            // 理论上不会发生（订单锁挡住了 5.5）。不要抛异常：订单已经分配成功了，抛异常会让骑手以为没抢到。
            // 任务状态不对的话，5.5 下一轮会通过 6.3.2 发现订单已有骑手，把任务修好
            log.error("订单已分配但派单任务更新失败 taskId={} orderId={} riderId={}", task.getId(), orderId, riderId);
        }
        log.info("抢单成功 orderId={} riderId={}", orderId, riderId);
        return toGrabResult(orderId, riderId, now);
    }

    private GrabResultVO toGrabResult(Long orderId, Long riderId, LocalDateTime grabTime) {
        GrabResultVO vo = new GrabResultVO();
        vo.setOrderId(orderId);
        vo.setRiderId(riderId);
        vo.setGrabTime(grabTime);
        return vo;
    }

    // ======================== 5.3 派单任务详情（调试用） ========================

    @Override
    public DispatchTaskVO getTask(Long orderId) {
        // 1. 路径里传的是 orderId，不是任务主键 → 按 order_id 列查（uk_order 保证最多一条），不能 selectById
        DispatchTask task = dispatchTaskMapper.selectOne(Wrappers.<DispatchTask>lambdaQuery()
                .eq(DispatchTask::getOrderId, orderId));
        if (task == null) {
            throw new BizException(DispatchErrorCode.TASK_NOT_FOUND);
        }

        // 2. 当前这一轮推送给了哪些骑手。推送记录里的 task_id 存的是任务主键（task.getId()），不是 orderId；
        //    只需要 rider_id 一列，用 select 指定，不查整行。第一轮附近没骑手时是空列表，正常返回
        List<DispatchNotify> notifies = dispatchNotifyMapper.selectList(Wrappers.<DispatchNotify>lambdaQuery()
                .select(DispatchNotify::getRiderId)
                .eq(DispatchNotify::getTaskId, task.getId())
                .eq(DispatchNotify::getRound, task.getRound()));
        List<Long> riderIds = new ArrayList<>(notifies.size());
        for (DispatchNotify notify : notifies) {
            riderIds.add(notify.getRiderId());
        }

        // 3. 组装 VO：同名同类型的字段用 BeanUtils 一次拷完；名字对不上的 taskId（实体叫 id）手动 set
        DispatchTaskVO vo = new DispatchTaskVO();
        BeanUtils.copyProperties(task, vo);
        vo.setTaskId(task.getId());
        vo.setStatusDesc(CodeEnum.descOf(DispatchStatus.class, task.getStatus()));
        vo.setNotifiedRiderIds(riderIds);
        return vo;
    }

    // ======================== 5.5 一轮超时 → 扩大半径重派 ========================

    /**
     * 2 分钟的"闹钟"响了（5.4 / 上一轮写的 DispatchTimeoutMsg 过了 TTL，被转到 dispatch.timeout.queue）。
     * <p>
     * <b>锁必须包住事务</b>：拿锁 → 开启事务 → 提交 → 释放锁。所以这个方法本身<b>不加</b> {@code @Transactional}：
     * 如果加了，finally 里释放锁发生在事务提交<b>之前</b>，5.2 抢单这时拿到锁，读到的还是没提交的旧状态，锁就白加了。
     * 事务部分用 TransactionTemplate（编程式事务）在锁里面执行。
     * <p>
     * 订单锁和 5.2 抢单是<b>同一把</b>（lock:grab:{orderId}）：同一个订单的抢单和超时处理只能一个先一个后。
     * <p>
     * 远程调用（查订单、查骑手）在<b>锁里、事务外</b>：Redisson 锁只影响抢这一单的请求，看门狗会自动续期；
     * 数据库连接是所有请求共用的，不能被远程调用占着。
     */
    @Override
    public void handleRoundTimeout(DispatchTimeoutMsg msg) {
        RLock orderLock = redissonClient.getLock(RedisKeys.grabLock(msg.getOrderId()));
        boolean locked = false;
        try {
            // 最多等 5 秒：抢单很快就会释放锁。等不到就抛异常，Listener 让消息重回队列，过一会儿再处理（超时检查不能丢）
            locked = orderLock.tryLock(TIMEOUT_LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
            if (!locked) {
                throw new IllegalStateException("订单正在被抢，稍后重试 orderId=" + msg.getOrderId());
            }
            doHandleRoundTimeout(msg);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待订单锁被中断 orderId=" + msg.getOrderId(), e);
        } finally {
            // 事务已经提交（或回滚）之后才释放
            if (locked && orderLock.isHeldByCurrentThread()) {
                orderLock.unlock();
            }
        }
    }

    /** 在订单锁里执行。前面的判断和远程调用都不开事务，只有进入下一轮的多条写操作才开事务 */
    private void doHandleRoundTimeout(DispatchTimeoutMsg msg) {
        // 1. 查任务。消息里的 taskId 就是任务主键，这里用 selectById 是对的（5.3 传的是 orderId，才要按列查）
        DispatchTask task = dispatchTaskMapper.selectById(msg.getTaskId());
        if (task == null) {
            // 建任务的事务回滚了，这是一条孤儿消息
            log.warn("超时消息对应的派单任务不存在，忽略 taskId={}", msg.getTaskId());
            return;
        }

        // 2. 过期消息：已经被抢 / 已经超时，或者这一轮已经处理过（重复投递、round 已经往前走了）→ 什么都不做
        if (!DispatchStatus.WAITING.getCode().equals(task.getStatus()) || !msg.getRound().equals(task.getRound())) {
            log.debug("过期的派单超时消息，忽略 taskId={} msgRound={} taskRound={} status={}",
                    task.getId(), msg.getRound(), task.getRound(), task.getStatus());
            return;
        }

        // 3. 以订单为准确认一次（order 6.3.2）。order-service 不可用时这里抛异常 → 消息重试（此时还没写过库）
        OrderBriefDTO order = orderClient.getBrief(task.getOrderId()).unwrap();
        if (order.getRiderId() != null) {
            // 订单已经有骑手了，但任务还是"等待抢单"：5.2 在"分配订单"和"改任务"之间挂了 → 修复任务，结束这条闹钟链
            updateTaskStatus(task, DispatchStatus.GRABBED, order.getRiderId());
            log.warn("修复派单任务：订单已分配骑手 taskId={} orderId={} riderId={}",
                    task.getId(), task.getOrderId(), order.getRiderId());
            return;
        }
        if (!OrderStatus.WAIT_RIDER.getCode().equals(order.getStatus())) {
            // 订单已经不是"待骑手接单"了（目前的流程里不会发生，以后加了"派单中可取消"就会用到）→ 取消任务
            updateTaskStatus(task, DispatchStatus.CANCELLED, null);
            log.info("订单已不在待骑手接单状态，取消派单 taskId={} orderStatus={}", task.getId(), order.getStatus());
            return;
        }

        // 4. 超过最大轮数 → 任务标为超时、结束闹钟链，并通知 order-service 取消订单、退款、回补库存。
        //    任务一旦变成超时，5.2 抢单只会得到 50001，不会和取消订单互相竞争
        if (msg.getRound() >= dispatchProperties.getMaxRounds()) {
            transactionTemplate.executeWithoutResult(status -> saveDispatchFailed(task, msg.getRound()));
            return;
        }

        // 5. 进入下一轮：round + 1，半径扩大（3km → 5km，之后一直 5km）。先在事务外用新半径查骑手
        task.setRound(msg.getRound() + 1);
        task.setRadius(dispatchProperties.radiusOfRound(task.getRound()));
        List<NearbyRiderDTO> riders = findNearbyRiders(task);

        // 6. 开事务，只写库；executeWithoutResult 正常返回 = 已经提交，抛异常 = 已经回滚，这两种情况都发生在释放锁之前
        transactionTemplate.executeWithoutResult(status -> saveNextRound(task, msg.getRound(), riders));
    }

    /** 在事务里执行：推进轮次 + 这一轮的推送记录 + 下一个闹钟（后两步和 5.4 共用） */
    private void saveNextRound(DispatchTask task, Integer expectedRound, List<NearbyRiderDTO> riders) {
        DispatchTask next = new DispatchTask();
        next.setRound(task.getRound());
        next.setRadius(task.getRadius());
        // 条件里带上 round = 消息里的 round：同一轮的消息来两次，第二次就更新不到，天然幂等
        int rows = dispatchTaskMapper.update(next, Wrappers.<DispatchTask>lambdaUpdate()
                .eq(DispatchTask::getId, task.getId())
                .eq(DispatchTask::getStatus, DispatchStatus.WAITING.getCode())
                .eq(DispatchTask::getRound, expectedRound));
        if (rows == 0) {
            return;
        }

        saveNotifies(task, riders);
        saveDelayMessage(task);
    }

    /**
     * 在事务里执行：任务标为超时 + 写派单失败消息（本地消息表），要么都成功，要么都没有，
     * 不会出现"任务已超时，但订单没人通知、一直卡着"的情况。提交后 LocalMessageSender 发出，失败由定时任务重发。
     */
    private void saveDispatchFailed(DispatchTask task, Integer round) {
        // 条件更新不到 = 任务已经不是等待抢单，不发消息
        if (updateTaskStatus(task, DispatchStatus.TIMEOUT, null) == 0) {
            return;
        }
        DispatchFailedMsg failed = new DispatchFailedMsg();
        failed.setOrderId(task.getOrderId());
        localMessageSender.save(BIZ_DISPATCH_FAILED, task.getOrderId(),
                MqConstants.DISPATCH_EVENT_EXCHANGE, MqConstants.DISPATCH_FAILED_KEY, failed);
        log.warn("派单失败，{} 轮都没有骑手接单，通知订单取消并退款 orderId={} taskId={}",
                round, task.getOrderId(), task.getId());
    }

    /** 任务的终态变更（已被抢 / 超时 / 取消），只有一条 UPDATE。条件 WHERE status = 10，返回更新的行数 */
    private int updateTaskStatus(DispatchTask task, DispatchStatus target, Long riderId) {
        DispatchTask update = new DispatchTask();
        update.setStatus(target.getCode());
        if (riderId != null) {
            update.setRiderId(riderId);
            update.setGrabTime(LocalDateTime.now());
        }
        return dispatchTaskMapper.update(update, Wrappers.<DispatchTask>lambdaUpdate()
                .eq(DispatchTask::getId, task.getId())
                .eq(DispatchTask::getStatus, DispatchStatus.WAITING.getCode()));
    }

    // ======================== 5.4 / 5.5 共用 ========================

    /**
     * 每个骑手写一条推送记录。只写库，骑手列表由调用方在事务外查好（{@link #findNearbyRiders}）。
     */
    private void saveNotifies(DispatchTask task, List<NearbyRiderDTO> riders) {
        for (NearbyRiderDTO rider : riders) {
            DispatchNotify notify = new DispatchNotify();
            notify.setTaskId(task.getId());
            notify.setOrderId(task.getOrderId());
            notify.setRiderId(rider.getRiderId());
            notify.setRound(task.getRound());
            notify.setDistance(rider.getDistance());
            // 一轮最多 notify-limit（10）个骑手，循环插入就够了，几百上千条才需要考虑批量插入
            dispatchNotifyMapper.insert(notify);
        }
        log.info("派单推送 orderId={} round={} radius={} riders={}",
                task.getOrderId(), task.getRound(), task.getRadius(), riders.size());
    }

    /**
     * 按任务当前的 round、radius 调 rider-service 6.4.1，<b>必须在事务外调用</b>。<b>失败时返回空列表，不抛异常</b>：
     * rider-service 挂了不能让任务建不起来（否则这一单永远没人派），当成"本轮没有骑手"，下一轮再找。
     * 这里可以 try-catch：在事务外调用，吞掉异常不影响任何回滚。
     */
    private List<NearbyRiderDTO> findNearbyRiders(DispatchTask task) {
        try {
            List<NearbyRiderDTO> riders = riderClient.nearby(task.getMerchantLng(), task.getMerchantLat(),
                    task.getRadius(), dispatchProperties.getNotifyLimit()).unwrap();
            // unwrap() 成功时一般不会是 null（没有骑手时 rider-service 返回空列表），这里只是兜底
            return riders == null ? new ArrayList<>() : riders;
        } catch (Exception e) {
            log.warn("查询附近骑手失败，当作本轮没有骑手 orderId={} round={} reason={}",
                    task.getOrderId(), task.getRound(), e.toString());
            return new ArrayList<>();
        }
    }

    /**
     * 派单延迟消息（7.4）：告诉 2 分钟后的自己"检查一下这个任务的第 N 轮有没有人抢"。
     * <pre>
     * 写进 t_local_message（和任务同一个事务）→ 提交后发到 dispatch.delay.exchange / dispatch.delay
     *   → dispatch.delay.queue（没有消费者，等 TTL 2 分钟）→ 过期变死信 → dispatch.timeout.queue
     *   → DispatchTimeoutListener → handleRoundTimeout（5.5）
     * </pre>
     * 消息内容是 {taskId, orderId, round}，<b>不是</b>收到的 OrderAcceptedMsg。round 用来识别过期消息。
     * 必须在事务里调用（LocalMessageSender.save 会检查）。
     */
    private void saveDelayMessage(DispatchTask task) {
        DispatchTimeoutMsg msg = new DispatchTimeoutMsg();
        msg.setTaskId(task.getId());          // insert 之后 MyBatis-Plus 已经把雪花 id 回填到 task 上
        msg.setOrderId(task.getOrderId());
        msg.setRound(task.getRound());
        localMessageSender.save(BIZ_DISPATCH_TIMEOUT, task.getOrderId(),
                MqConstants.DISPATCH_DELAY_EXCHANGE, MqConstants.DISPATCH_DELAY_KEY, msg);
    }
}
