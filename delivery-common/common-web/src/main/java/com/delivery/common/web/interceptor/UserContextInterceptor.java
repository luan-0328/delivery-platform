package com.delivery.common.web.interceptor;

import com.delivery.common.core.constant.AuthConstants;
import com.delivery.common.core.context.LoginUser;
import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.security.InternalAuthProperties;
import com.delivery.common.web.annotation.RequireRole;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;

/**
 * 下游服务的登录用户拦截器
 * <ol>
 *     <li>校验服务间凭证 X-Internal-Token（开发文档 9.7）：没带或不对 → 403。只有网关转发和 Feign 调用会带，
 *     所以绕过网关直连端口的请求，伪造的 X-User-Id 根本到不了下一步；</li>
 *     <li>读取网关透传的 X-User-Id、X-User-Role，放进 UserContext；</li>
 *     <li>接口上有 {@link RequireRole} 时校验角色；</li>
 *     <li>请求结束清理 UserContext（线程池复用，不清会串用户）。</li>
 * </ol>
 * token 的校验在网关做（AuthGlobalFilter），这里只信任带了正确凭证的请求头。
 * 直连服务端口调试时，要手动加 X-Internal-Token（值见 yml 的 delivery.internal-auth.token）和这两个请求头。
 */
@RequiredArgsConstructor
public class UserContextInterceptor implements HandlerInterceptor {

    private final InternalAuthProperties internalAuthProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!internalAuthProperties.matches(request.getHeader(InternalAuthProperties.HEADER))) {
            throw new BizException(CommonErrorCode.FORBIDDEN);
        }
        LoginUser user = resolveUser(request);
        if (user != null) {
            UserContext.set(user);
        }
        if (handler instanceof HandlerMethod handlerMethod) {
            checkRole(handlerMethod, user);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private LoginUser resolveUser(HttpServletRequest request) {
        String userId = request.getHeader(AuthConstants.HEADER_USER_ID);
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        try {
            return new LoginUser(Long.valueOf(userId), UserRole.of(request.getHeader(AuthConstants.HEADER_USER_ROLE)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void checkRole(HandlerMethod handlerMethod, LoginUser user) {
        RequireRole requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequireRole.class);
        if (requireRole == null) {
            requireRole = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequireRole.class);
        }
        if (requireRole == null) {
            return;
        }
        if (user == null) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        if (user.getRole() == null || Arrays.stream(requireRole.value()).noneMatch(r -> r == user.getRole())) {
            throw new BizException(CommonErrorCode.FORBIDDEN);
        }
    }
}
