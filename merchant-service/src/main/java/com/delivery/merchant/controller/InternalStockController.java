package com.delivery.merchant.controller;

import com.delivery.api.merchant.dto.GoodsSnapshotDTO;
import com.delivery.api.merchant.dto.StockTccDTO;
import com.delivery.common.core.result.Result;
import com.delivery.merchant.service.StockService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 库存预扣内部接口（接口文档 6.2.3、6.2.4），只给 order-service 通过 Feign（MerchantClient）调用
 * <p>
 * 下单预扣是 TCC：Try、Cancel 在这里；Confirm 是落库扣减消息（7.8），不需要 HTTP 接口。
 * 网关 deny 了 /*&#47;internal/**，这里不做鉴权，不加 @RequireRole。
 */
@Hidden
@RestController
@RequestMapping("/internal/stock")
@RequiredArgsConstructor
public class InternalStockController {

    private final StockService stockService;

    /** 6.2.3 Try：校验商品 + 预扣库存，返回商品名、单价快照 */
    @PostMapping("/try")
    public Result<List<GoodsSnapshotDTO>> tryStock(@RequestBody @Valid StockTccDTO dto) {
        return Result.ok(stockService.tryStock(dto));
    }

    /** 6.2.4 Cancel：把 Try 扣的还回去 */
    @PostMapping("/cancel")
    public Result<Boolean> cancelStock(@RequestBody @Valid StockTccDTO dto) {
        return Result.ok(stockService.cancelStock(dto));
    }
}
