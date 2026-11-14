package com.delivery.common.core.enums;

/**
 * 以 int code 存库的枚举都实现它，配合 {@link #of(Class, Integer)} 按 code 查枚举
 */
public interface CodeEnum {

    Integer getCode();

    String getDesc();

    /**
     * 按 code 查枚举，找不到返回 null
     */
    static <E extends Enum<E> & CodeEnum> E of(Class<E> type, Integer code) {
        if (code == null) {
            return null;
        }
        for (E e : type.getEnumConstants()) {
            if (e.getCode().equals(code)) {
                return e;
            }
        }
        return null;
    }

    /**
     * 按 code 取描述，找不到返回空串，VO 里填 statusDesc 用
     */
    static <E extends Enum<E> & CodeEnum> String descOf(Class<E> type, Integer code) {
        E e = of(type, code);
        return e == null ? "" : e.getDesc();
    }
}
