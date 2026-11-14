package com.delivery.api.user.client;

import com.delivery.api.user.dto.AddressDTO;
import com.delivery.api.user.fallback.UserClientFallbackFactory;
import com.delivery.common.core.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * user-service 内部接口（接口文档第 6 章），路径都在 /internal 下，网关拒绝外部访问
 * <p>
 * 调用方用 {@code xxxClient.method(..).unwrap()} 取数据：业务失败会把下游错误码原样抛成 BizException；
 * 服务不可用（没启动、超时、熔断）走 {@link UserClientFallbackFactory}，抛 503。
 */
@FeignClient(name = "user-service", contextId = "userClient", fallbackFactory = UserClientFallbackFactory.class)
public interface UserClient {

    /**
     * 查询收货地址（校验属于该用户），下单时取地址快照
     */
    @GetMapping("/internal/user/address/{addressId}")
    Result<AddressDTO> getAddress(@PathVariable("addressId") Long addressId, @RequestParam("userId") Long userId);
}
