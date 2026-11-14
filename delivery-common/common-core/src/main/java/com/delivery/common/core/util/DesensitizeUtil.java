package com.delivery.common.core.util;

/**
 * 脱敏工具
 * <p>
 * 用在：user-service 的 /user/me（手机号）、order-service 给商户和骑手看的收货人电话。
 */
public final class DesensitizeUtil {

    private DesensitizeUtil() {
    }

    /**
     * 手机号脱敏：13800000001 → 138****0001；不是 11 位的原样返回
     */
    public static String phone(String phone) {
        if (phone == null || phone.length() != 11) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }
}
