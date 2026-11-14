package com.delivery.dispatch.service;

import com.delivery.common.mq.message.DispatchTimeoutMsg;
import com.delivery.common.mq.message.OrderAcceptedMsg;
import com.delivery.dispatch.vo.AvailableTaskVO;
import com.delivery.dispatch.vo.DispatchTaskVO;
import com.delivery.dispatch.vo.GrabResultVO;

import java.util.List;

/**
 * 派单（接口文档第 5 章）
 * <p>
 * TODO 你来实现：
 * <ol>
 *     <li>新建 DispatchServiceImpl（放在 service/impl 包，类上加 @Service）实现这个接口；
 *         可以 extends ServiceImpl&lt;DispatchTaskMapper, DispatchTask&gt;，也可以只注入两个 Mapper；</li>
 *     <li>5.4、5.5 先在事务外完成远程调用，再用 TransactionTemplate 开事务只写库；5.5 全程持有订单锁（锁必须包住事务，见实现类注释）；</li>
 *     <li>写完把 DispatchController 里的 throw 换成调用这里的方法。</li>
 * </ol>
 * 两个 MQ 消费者（mq 包）已经写好，它们只负责 ACK，业务逻辑都在下面的 {@link #createTask}、{@link #handleRoundTimeout} 里。
 */
public interface DispatchService {

    // ---------------- HTTP 接口（DispatchController 调用） ----------------

    /**
     * 5.1 可抢订单列表
     *
     * @param userId 骑手的账号 id（UserContext.getUserId()），方法里用 riderClient.getByUserId 换成 riderId
     */
    List<AvailableTaskVO> listAvailable(Long userId);

    /**
     * 5.2 抢单
     *
     * @param userId 骑手的账号 id，同上
     */
    GrabResultVO grab(Long userId, Long orderId);

    /** 5.3 派单任务详情（调试用） */
    DispatchTaskVO getTask(Long orderId);

    // ---------------- MQ 消费者调用（mq 包里的两个 Listener） ----------------

    /**
     * 5.4 商户接单 → 找附近骑手（事务外）→ 建派单任务 + 写推送记录 + 写第 1 轮延迟消息（同一事务，提交后发出）。
     * <ul>
     *     <li>任务已经存在（uk_order 冲突，消息重复投递）→ 直接 return，不要抛异常（Listener 会正常 ACK）；</li>
     *     <li>找附近骑手失败 → catch 住当成"本轮没有骑手"，继续往下；</li>
     *     <li>其他失败（数据库、延迟消息发不出去）→ 直接抛异常，事务回滚，Listener 会让消息重回队列再试一次。</li>
     * </ul>
     * 消费线程里没有登录用户，不要调用 UserContext。
     */
    void createTask(OrderAcceptedMsg msg);

    /**
     * 5.5 一轮超时 → 扩大半径重派 / 超过最大轮数标为超时 / 发现订单其实已分配就修复任务。
     * <ul>
     *     <li>过期消息（任务不存在、不是等待抢单、round 对不上）→ 直接 return；</li>
     *     <li>订单锁 3~5 秒内拿不到（正好有人在抢这一单）→ 抛异常，Listener 会让消息重回队列；</li>
     *     <li>其他失败 → 抛异常。</li>
     * </ul>
     */
    void handleRoundTimeout(DispatchTimeoutMsg msg);
}
