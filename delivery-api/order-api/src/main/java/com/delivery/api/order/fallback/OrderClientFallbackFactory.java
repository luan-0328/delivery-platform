package com.delivery.api.order.fallback;

import com.delivery.api.order.client.OrderClient;
import com.delivery.api.order.dto.OrderBriefDTO;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

/**
 * order-service 不可用时的降级：统一抛 503
 * <p>
 * 这里抛异常而不是返回默认值：返回空对象之类的默认值，调用方会拿着假数据继续往下走。
 */
@Slf4j
public class OrderClientFallbackFactory implements FallbackFactory<OrderClient> {

    @Override
    public OrderClient create(Throwable cause) {
        return new OrderClient() {

            @Override
            public Result<Boolean> assignRider(Long orderId, Long riderId) {
                throw unavailable("assignRider", cause);
            }

            @Override
            public Result<OrderBriefDTO> getBrief(Long orderId) {
                throw unavailable("getBrief", cause);
            }

            @Override
            public Result<Boolean> exists(Long orderId) {
                throw unavailable("exists", cause);
            }
        };
    }

    private static BizException unavailable(String method, Throwable cause) {
        log.error("调用 order-service 失败，进入降级 method={} cause={}", method, cause.toString());
        return new BizException(CommonErrorCode.SERVICE_UNAVAILABLE);
    }
}
