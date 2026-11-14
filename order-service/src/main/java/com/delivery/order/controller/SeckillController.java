package com.delivery.order.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.model.PageReq;
import com.delivery.common.core.result.PageResult;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.order.dto.SeckillBuyReq;
import com.delivery.order.dto.SeckillGoodsReq;
import com.delivery.order.service.SeckillService;
import com.delivery.order.vo.SeckillGoodsVO;
import com.delivery.order.vo.SeckillListVO;
import com.delivery.order.vo.SeckillReconcileVO;
import com.delivery.order.vo.SeckillResultVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 秒杀（接口文档 3.15）。商户和顾客的接口都在这个类里，所以 {@code @RequireRole} 加在方法上
 */
@Slf4j
@Tag(name = "秒杀")
@RestController
@RequestMapping("/seckill")
@RequiredArgsConstructor
public class SeckillController {

    private final SeckillService seckillService;

    // ======================== 商户 ========================

    @Operation(summary = "新增秒杀商品")
    @RequireRole(UserRole.MERCHANT)
    @PostMapping
    public Result<Long> create(@RequestBody @Valid SeckillGoodsReq req) {
        return Result.ok(seckillService.create(UserContext.getUserId(), req));
    }

    @Operation(summary = "修改秒杀商品（活动开始前）")
    @RequireRole(UserRole.MERCHANT)
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") Long id, @RequestBody @Valid SeckillGoodsReq req) {
        seckillService.update(UserContext.getUserId(), id, req);
        return Result.ok();
    }

    @Operation(summary = "删除秒杀商品（活动开始前）")
    @RequireRole(UserRole.MERCHANT)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        seckillService.delete(UserContext.getUserId(), id);
        return Result.ok();
    }

    @Operation(summary = "我的秒杀商品")
    @RequireRole(UserRole.MERCHANT)
    @GetMapping("/mine")
    public Result<PageResult<SeckillGoodsVO>> mine(@Valid PageReq req) {
        return Result.ok(seckillService.listMine(UserContext.getUserId(), req));
    }

    @Operation(summary = "对账")
    @RequireRole(UserRole.MERCHANT)
    @GetMapping("/{id}/reconcile")
    public Result<SeckillReconcileVO> reconcile(@PathVariable("id") Long id) {
        return Result.ok(seckillService.reconcile(UserContext.getUserId(), id));
    }

    // ======================== 顾客 ========================

    @Operation(summary = "秒杀页列表")
    @RequireRole(UserRole.USER)
    @GetMapping("/list")
    public Result<SeckillListVO> list() {
        return Result.ok(seckillService.list(UserContext.getUserId()));
    }

    /**
     * 抢购：返回"排队中"，结果用 {@link #result} 轮询。
     * Sentinel 资源 seckillBuy，被限流时返回 429，业务异常不会进 blockHandler
     */
    @Operation(summary = "抢购")
    @RequireRole(UserRole.USER)
    @SentinelResource(value = "seckillBuy", blockHandler = "buyBlocked")
    @PostMapping("/{id}/buy")
    public Result<SeckillResultVO> buy(@PathVariable("id") Long id, @RequestBody @Valid SeckillBuyReq req) {
        return Result.ok(seckillService.buy(UserContext.getUserId(), id, req.getAddressId()));
    }

    public Result<SeckillResultVO> buyBlocked(Long id, SeckillBuyReq req, BlockException e) {
        log.warn("抢购被限流 id={} rule={}", id, e.getRule());
        return Result.fail(CommonErrorCode.TOO_MANY_REQUESTS);
    }

    @Operation(summary = "抢购结果")
    @RequireRole(UserRole.USER)
    @GetMapping("/{id}/result")
    public Result<SeckillResultVO> result(@PathVariable("id") Long id) {
        return Result.ok(seckillService.result(UserContext.getUserId(), id));
    }
}
