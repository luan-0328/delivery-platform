package com.delivery.api.rider.fallback;

import com.delivery.api.rider.client.RiderClient;
import com.delivery.api.rider.dto.NearbyRiderDTO;
import com.delivery.api.rider.dto.RiderBriefDTO;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

import java.math.BigDecimal;
import java.util.List;

/**
 * rider-service 不可用时的降级：统一抛 503
 * <p>
 * 这里抛异常而不是返回默认值：返回空对象之类的默认值，调用方会拿着假数据继续往下走。
 */
@Slf4j
public class RiderClientFallbackFactory implements FallbackFactory<RiderClient> {

    @Override
    public RiderClient create(Throwable cause) {
        return new RiderClient() {

            @Override
            public Result<List<NearbyRiderDTO>> nearby(BigDecimal lng, BigDecimal lat, Integer radius, Integer limit) {
                throw unavailable("nearby", cause);
            }

            @Override
            public Result<Integer> getStatus(Long riderId) {
                throw unavailable("getStatus", cause);
            }

            @Override
            public Result<RiderBriefDTO> getByUserId(Long userId) {
                throw unavailable("getByUserId", cause);
            }
        };
    }

    private static BizException unavailable(String method, Throwable cause) {
        log.error("调用 rider-service 失败，进入降级 method={} cause={}", method, cause.toString());
        return new BizException(CommonErrorCode.SERVICE_UNAVAILABLE);
    }
}
