package com.delivery.order.service;

import com.delivery.common.core.model.PageReq;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.mq.message.SeckillOrderMsg;
import com.delivery.order.dto.SeckillGoodsReq;
import com.delivery.order.entity.Order;
import com.delivery.order.vo.SeckillGoodsVO;
import com.delivery.order.vo.SeckillListVO;
import com.delivery.order.vo.SeckillReconcileVO;
import com.delivery.order.vo.SeckillResultVO;

/**
 * 秒杀（接口文档 3.15）
 */
public interface SeckillService {

    // ---------------- 商户 ----------------

    Long create(Long userId, SeckillGoodsReq req);

    void update(Long userId, Long id, SeckillGoodsReq req);

    void delete(Long userId, Long id);

    PageResult<SeckillGoodsVO> listMine(Long userId, PageReq req);

    SeckillReconcileVO reconcile(Long userId, Long id);

    // ---------------- 顾客 ----------------

    SeckillListVO list(Long userId);

    SeckillResultVO buy(Long userId, Long id, Long addressId);

    SeckillResultVO result(Long userId, Long id);

    // ---------------- 内部 ----------------

    /** 消费者调用：校验地址和商户，然后在一个本地事务里扣 MySQL 库存并建单 */
    void createOrder(SeckillOrderMsg msg);

    /**
     * 订单取消、超时、拒单时调用，<b>必须在事务里调用</b>。
     * @return true 表示这是秒杀单且库存已回补，调用方不用再发普通商品的回补消息
     */
    boolean restoreIfSeckill(Order order);

    /** 定时任务：发一次 MQ，失败不抛异常 */
    void publish(SeckillOrderMsg msg);
}
