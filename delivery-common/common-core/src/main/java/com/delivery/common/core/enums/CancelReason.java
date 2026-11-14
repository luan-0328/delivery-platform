package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 订单取消原因，以字符串（枚举名）存 t_order.cancel_reason
 */
@Getter
@AllArgsConstructor
public enum CancelReason {

    PAY_TIMEOUT("支付超时"),
    USER_CANCEL("用户取消"),
    MERCHANT_REJECT("商户拒单"),
    DISPATCH_TIMEOUT("派单超时，无骑手接单"),
    /** Redis 预扣成功了，但数据库落库时发现实际库存不够（Redis 数据丢失后重新加载等情况），系统自动取消 */
    OUT_OF_STOCK("商品缺货");

    private final String desc;
}
