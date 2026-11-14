package com.delivery.merchant.controller;

import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.merchant.dto.BusinessStatusReq;
import com.delivery.merchant.dto.MerchantQueryReq;
import com.delivery.merchant.dto.MerchantReq;
import com.delivery.merchant.service.GoodsService;
import com.delivery.merchant.service.MerchantService;
import com.delivery.merchant.vo.GoodsVO;
import com.delivery.merchant.vo.MerchantVO;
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

import java.util.List;

/**
 * 商户档案（接口文档 2.1 ~ 2.7）
 * <p>
 * 参数从哪来：
 * <ul>
 *     <li>"我的"商户 → UserContext.getUserId() 查 t_merchant.user_id，不接收前端传的 merchantId；</li>
 *     <li>浏览别人的商户 → URL 路径 {id}，{@code @PathVariable}；</li>
 *     <li>表单内容 → JSON 请求体，{@code @RequestBody @Valid}；</li>
 *     <li>列表筛选 → Query 参数，只加 {@code @Valid}，不加 @RequestBody。</li>
 * </ul>
 */
@Tag(name = "商户")
@RestController
@RequestMapping("/merchant")
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService merchantService;
    private final GoodsService goodsService;

    @Operation(summary = "创建商户档案")
    @RequireRole(UserRole.MERCHANT)
    @PostMapping
    public Result<Long> create(@RequestBody @Valid MerchantReq req) {
        return Result.ok(merchantService.create(UserContext.getUserId(), req));
    }

    @Operation(summary = "我的商户档案")
    @RequireRole(UserRole.MERCHANT)
    @GetMapping("/mine")
    public Result<MerchantVO> mine() {
        return Result.ok(merchantService.getMine(UserContext.getUserId()));
    }

    @Operation(summary = "修改商户档案")
    @RequireRole(UserRole.MERCHANT)
    @PutMapping("/mine")
    public Result<Void> updateMine(@RequestBody @Valid MerchantReq req) {
        merchantService.updateMine(UserContext.getUserId(), req);
        return Result.ok();
    }

    @Operation(summary = "修改营业状态")
    @RequireRole(UserRole.MERCHANT)
    @PutMapping("/mine/business-status")
    public Result<Void> updateBusinessStatus(@RequestBody @Valid BusinessStatusReq req) {
        merchantService.updateBusinessStatus(UserContext.getUserId(), req.getBusinessStatus());
        return Result.ok();
    }

    /** 登录即可（网关已校验），所有角色都能浏览，所以不加 @RequireRole */
    @Operation(summary = "商户列表")
    @GetMapping("/list")
    public Result<PageResult<MerchantVO>> list(@Valid MerchantQueryReq req) {
        return Result.ok(merchantService.list(req));
    }

    @Operation(summary = "商户详情")
    @GetMapping("/{id}")
    public Result<MerchantVO> detail(@PathVariable("id") Long id) {
        return Result.ok(merchantService.getMerchantCached(id));
    }

    /** 2.7 用户浏览某个商户的上架商品，不分页 */
    @Operation(summary = "商户商品列表")
    @GetMapping("/{id}/goods")
    public Result<List<GoodsVO>> goods(@PathVariable("id") Long id) {
        return Result.ok(goodsService.listOnShelf(id));
    }
}
