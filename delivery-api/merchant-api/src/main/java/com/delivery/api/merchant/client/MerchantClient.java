package com.delivery.api.merchant.client;

import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.api.merchant.fallback.MerchantClientFallbackFactory;
import com.delivery.common.core.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * merchant-service 内部接口（接口文档第 6 章），路径都在 /internal 下，网关拒绝外部访问
 * <p>
 * 调用方用 {@code xxxClient.method(..).unwrap()} 取数据：业务失败会把下游错误码原样抛成 BizException；
 * 服务不可用（没启动、超时、熔断）走 {@link MerchantClientFallbackFactory}，抛 503。
 */
@FeignClient(name = "merchant-service", contextId = "merchantClient", fallbackFactory = MerchantClientFallbackFactory.class)
public interface MerchantClient {

    /**
     * 商户校验：不存在 20001，打烊 20002
     */
    @GetMapping("/internal/merchant/{merchantId}/check")
    Result<MerchantBriefDTO> check(@PathVariable("merchantId") Long merchantId);

    /**
     * 用商户账号ID查商户
     */
    @GetMapping("/internal/merchant/by-user/{userId}")
    Result<MerchantBriefDTO> getByUserId(@PathVariable("userId") Long userId);

    /**
     * 6.2.3 库存预扣 Try：校验商品（不存在 20003、已下架 20004、不属于该商户 20007）并预扣库存（不够 20005），
     * 返回名称、单价快照。同一个 orderId 重复调用只扣一次。
     * <p>
     * <b>失败时调用方要分情况</b>：业务错误码说明一件都没扣；500 / 503（包括超时走降级）结果不确定，要调一次 {@link #cancelStock}。
     */
    @PostMapping("/internal/stock/try")
    Result<List<GoodsSnapshotDTO>> tryStock(@RequestBody StockTccDTO dto);

    /**
     * 6.2.4 库存预扣 Cancel：订单没建成，把 Try 扣的还回去。幂等；Try 没执行过也能调（空回滚），
     * 而且之后迟到的 Try 会被拒绝（防悬挂）。返回 true = 这次真的还了库存
     */
    @PostMapping("/internal/stock/cancel")
    Result<Boolean> cancelStock(@RequestBody StockTccDTO dto);
}
