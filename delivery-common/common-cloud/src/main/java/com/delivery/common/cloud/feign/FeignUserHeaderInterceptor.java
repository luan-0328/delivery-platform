package com.delivery.common.cloud.feign;

import com.delivery.common.core.constant.AuthConstants;
import com.delivery.common.core.context.LoginUser;
import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.security.InternalAuthProperties;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.RequiredArgsConstructor;

/**
 * Feign 调用时：
 * <ol>
 *     <li>一律带上服务间凭证 X-Internal-Token（开发文档 9.7），下游没收到会直接 403；</li>
 *     <li>有登录用户时，把 X-User-Id、X-User-Role 继续往下游传。MQ 消费线程里没有登录用户，就不加这两个。</li>
 * </ol>
 */
@RequiredArgsConstructor
public class FeignUserHeaderInterceptor implements RequestInterceptor {

    private final InternalAuthProperties internalAuthProperties;

    @Override
    public void apply(RequestTemplate template) {
        template.header(InternalAuthProperties.HEADER, internalAuthProperties.getToken());

        LoginUser user = UserContext.get();
        if (user == null) {
            return;
        }
        template.header(AuthConstants.HEADER_USER_ID, String.valueOf(user.getUserId()));
        if (user.getRole() != null) {
            template.header(AuthConstants.HEADER_USER_ROLE, user.getRole().name());
        }
    }
}
