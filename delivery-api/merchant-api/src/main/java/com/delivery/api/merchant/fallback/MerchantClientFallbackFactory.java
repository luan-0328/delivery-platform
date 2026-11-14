package com.delivery.api.merchant.fallback;

import com.delivery.api.merchant.client.MerchantClient;
import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.common.core.exception.BizException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

import java.util.List;

/**
 * merchant-service 不可用时的降级：统一抛 503
 * <p>
 * 这里抛异常而不是返回默认值：返回空列表之类的默认值，下单会拿着错误的数据继续往下走。
 */
@Slf4j
public class MerchantClientFallbackFactory implements FallbackFactory<MerchantClient> {

    @Override
    public MerchantClient create(Throwable cause) {
        return new MerchantClient() {

            @Override
            public Result<MerchantBriefDTO> check(Long merchantId) {
                throw unavailable("check", cause);
            }

            @Override
            public Result<MerchantBriefDTO> getByUserId(Long userId) {
                throw unavailable("getByUserId", cause);
            }

            @Override
            public Result<List<GoodsSnapshotDTO>> tryStock(StockTccDTO dto) {
                throw unavailable("tryStock", cause);
            }

            @Override
            public Result<Boolean> cancelStock(StockTccDTO dto) {
                throw unavailable("cancelStock", cause);
            }
        };
    }

    private static BizException unavailable(String method, Throwable cause) {
        log.error("调用 merchant-service 失败，进入降级 method={} cause={}", method, cause.toString());
        return new BizException(CommonErrorCode.SERVICE_UNAVAILABLE);
    }
}
