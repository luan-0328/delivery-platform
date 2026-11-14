package com.delivery.merchant.service;

import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.common.mq.message.StockDeductMsg;
import com.delivery.common.mq.message.StockRestoreMsg;
import com.delivery.merchant.entity.Goods;

import java.util.List;

/**
 * 库存（开发文档 11.5"库存：Redis 预扣"）
 * <pre>
 * 下单（TCC）：
 *   Try      6.2.3 tryStock    校验商品 + 加载库存进 Redis + Lua 预扣（order-service 在建单事务之前调用）
 *   Confirm  7.8  落库扣减消息   order-service 建单事务里写进本地消息表，提交后发出；消费时删在途记录
 *   Cancel   6.2.4 cancelStock 建单失败时 order-service 调用；调用方挂了由 StockPendingJob 补
 * 落库：  7.8 deductInDb：MySQL 扣减 + 写扣减流水；MySQL 不够 → 返回缺货，由调用方通知 order-service 取消
 * 回补：  7.5 restoreInDb：MySQL 回补 + 写回补流水，返回要加回 Redis 的商品，由调用方加回 Redis
 * 商户改：2.9 / 2.10 adjust：Redis 改成新值，MySQL 按差值加减
 * </pre>
 * 规则：<b>Redis 是准的，MySQL 异步跟上</b>。只要所有消息都处理完，两边就相等。
 * <p>
 * 落库、回补这两个方法只做数据库，Redis 由调用方在事务<b>提交之后</b>再做（见 StockDeductListener、StockRestoreListener）：
 * 放在事务里面的话，Redis 改了、数据库却回滚了，就对不上了。
 */
public interface StockService {

    /** 6.2.3 Try：校验商品并预扣 Redis 库存，返回商品快照。同一个 orderId 只扣一次 */
    List<GoodsSnapshotDTO> tryStock(StockTccDTO dto);

    /**
     * 6.2.4 Cancel：把 Try 扣的还回去。幂等，支持空回滚，并防止之后迟到的 Try 再扣（防悬挂）
     *
     * @return true 这次真的还了库存
     */
    boolean cancelStock(StockTccDTO dto);

    /**
     * 7.8 把下单预扣落到 MySQL（幂等）
     *
     * @return true 有商品缺货（MySQL 不够扣），调用方要通知 order-service 取消订单
     */
    boolean deductInDb(StockDeductMsg msg);

    /**
     * 7.5 订单取消后回补 MySQL（幂等）
     *
     * @return 要加回 Redis 的商品；merchantId 为 null 表示商品都查不到，不用管 Redis
     */
    RedisRestore restoreInDb(StockRestoreMsg msg);

    /**
     * 2.9 / 2.10 商户把库存改成 newStock。<b>必须在事务里调用</b>（调用方 GoodsServiceImpl 的方法带 @Transactional）
     */
    void adjust(Goods goods, int newStock);

    /** 回补后要加回 Redis 的商品 */
    record RedisRestore(Long merchantId, List<StockRestoreMsg.Item> items) {
    }
}
