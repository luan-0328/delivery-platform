package com.delivery.common.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 库存变更类型
 */
@Getter
@AllArgsConstructor
public enum StockChangeType implements CodeEnum {

    DEDUCT(1, "扣减"),
    RESTORE(2, "回补"),
    /** 商户修改库存（补货 / 盘点），change_num 是调整的差值，order_id 存这次调整自己的雪花 id */
    ADJUST(3, "商户调整");

    private final Integer code;
    private final String desc;
}
