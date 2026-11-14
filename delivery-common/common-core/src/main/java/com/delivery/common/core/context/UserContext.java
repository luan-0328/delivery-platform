package com.delivery.common.core.context;

import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;

/**
 * 当前请求的登录用户（ThreadLocal）
 * <p>
 * Servlet 服务由 common-web 的 UserContextInterceptor 在请求进来时设置、请求结束时清理。
 * MQ 消费线程里没有登录用户，不要在消费逻辑里调用 getUserId()。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    /**
     * 当前登录用户，未登录返回 null
     */
    public static LoginUser get() {
        return HOLDER.get();
    }

    /**
     * 当前登录用户ID，未登录直接抛 401
     */
    public static Long getUserId() {
        return require().getUserId();
    }

    /**
     * 当前登录角色，未登录直接抛 401
     */
    public static UserRole getRole() {
        return require().getRole();
    }

    public static void clear() {
        HOLDER.remove();
    }

    private static LoginUser require() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        return user;
    }
}
