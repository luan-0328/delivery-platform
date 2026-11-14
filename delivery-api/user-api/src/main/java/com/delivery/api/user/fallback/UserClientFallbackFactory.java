package com.delivery.api.user.fallback;

import com.delivery.api.user.client.UserClient;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

/**
 * user-service 不可用时的降级：统一抛 503
 * <p>
 * 这里抛异常而不是返回默认值：返回空对象之类的默认值，调用方会拿着假数据继续往下走。
 */
@Slf4j
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    @Override
    public UserClient create(Throwable cause) {
        return new UserClient() {

            @Override
            public Result<AddressDTO> getAddress(Long addressId, Long userId) {
                throw unavailable("getAddress", cause);
            }
        };
    }

    private static BizException unavailable(String method, Throwable cause) {
        log.error("调用 user-service 失败，进入降级 method={} cause={}", method, cause.toString());
        return new BizException(CommonErrorCode.SERVICE_UNAVAILABLE);
    }
}
