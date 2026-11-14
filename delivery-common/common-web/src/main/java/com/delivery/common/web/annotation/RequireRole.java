package com.delivery.common.web.annotation;

import com.delivery.common.core.enums.UserRole;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口角色校验，加在 Controller 类或方法上（方法上的优先）
 * <pre>
 * &#64;RequireRole(UserRole.MERCHANT)
 * &#64;PostMapping("/order/{id}/merchant-accept")
 * </pre>
 * 未登录返回 401，角色不符返回 403。
 * 不加注解的接口不校验角色；内部接口（/internal/**）不要加。
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {

    /** 允许访问的角色，满足其一即可 */
    UserRole[] value();
}
