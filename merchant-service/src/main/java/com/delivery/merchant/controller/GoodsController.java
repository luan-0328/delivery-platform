package com.delivery.merchant.controller;

import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.merchant.dto.GoodsQueryReq;
import com.delivery.merchant.dto.GoodsReq;
import com.delivery.merchant.dto.GoodsStatusReq;
import com.delivery.merchant.dto.GoodsStockReq;
import com.delivery.merchant.dto.GoodsUpdateReq;
import com.delivery.merchant.service.GoodsService;
import com.delivery.merchant.vo.GoodsVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户管理自己的商品（接口文档 2.8 ~ 2.12），只有 MERCHANT 角色能访问
 * <p>
 * 用户浏览商品是 2.7 {@code GET /merchant/{id}/goods}，在 MerchantController 里。
 */
@Tag(name = "商品")
@RequireRole(UserRole.MERCHANT)
@RestController
@RequestMapping("/goods")
@RequiredArgsConstructor
public class GoodsController {

    private final GoodsService goodsService;

    @Operation(summary = "新增商品")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid GoodsReq req) {
        return Result.ok(goodsService.addGoods(UserContext.getUserId(), req));
    }

    @Operation(summary = "修改商品")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") Long id, @RequestBody @Valid GoodsUpdateReq req) {
        goodsService.updateGoods(UserContext.getUserId(), id, req);
        return Result.ok();
    }

    @Operation(summary = "修改库存")
    @PutMapping("/{id}/stock")
    public Result<Void> updateStock(@PathVariable("id") Long id, @RequestBody @Valid GoodsStockReq req) {
        goodsService.updateStock(UserContext.getUserId(), id, req.getStock());
        return Result.ok();
    }

    @Operation(summary = "上架 / 下架")
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable("id") Long id, @RequestBody @Valid GoodsStatusReq req) {
        goodsService.updateStatus(UserContext.getUserId(), id, req.getStatus());
        return Result.ok();
    }

    /** Query 参数：只加 @Valid，不加 @RequestBody */
    @Operation(summary = "我的商品列表")
    @GetMapping("/mine")
    public Result<PageResult<GoodsVO>> mine(@Valid GoodsQueryReq req) {
        return Result.ok(goodsService.listMine(UserContext.getUserId(), req));
    }
}
