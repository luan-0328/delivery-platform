package com.delivery.rider.controller;

import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.rider.dto.LocationReq;
import com.delivery.rider.dto.RiderReq;
import com.delivery.rider.service.RiderService;
import com.delivery.rider.vo.RiderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 骑手（接口文档 4.1 ~ 4.5），只有 RIDER 角色能访问
 * <p>
 * 参数从哪来：
 * <ul>
 *     <li>当前骑手 → UserContext.getUserId() 查 t_rider.user_id（RiderService#getByUserIdOrThrow），不接收前端传的 riderId；</li>
 *     <li>档案、位置 → JSON 请求体，{@code @RequestBody @Valid}；</li>
 *     <li>这几个接口都没有路径参数，也没有 Query 参数。</li>
 * </ul>
 */
@Tag(name = "骑手")
@RequireRole(UserRole.RIDER)
@RestController
@RequestMapping("/rider")
@RequiredArgsConstructor
public class RiderController {

    private final RiderService riderService;

    /** 4.1 创建骑手档案：已有档案 → 40002 */
    @Operation(summary = "创建骑手档案")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid RiderReq req) {
        return Result.ok(riderService.create(UserContext.getUserId(), req));
    }

    /** 4.2 我的骑手档案：位置、最近上报时间可能为 null */
    @Operation(summary = "我的骑手档案")
    @GetMapping("/mine")
    public Result<RiderVO> mine() {
        return Result.ok(riderService.getMine(UserContext.getUserId()));
    }

    /** 4.3 上线：条件更新 0 → 1，写 GEO 和心跳 key */
    @Operation(summary = "上线")
    @PostMapping("/online")
    public Result<Void> online(@RequestBody @Valid LocationReq req) {
        riderService.online(UserContext.getUserId(), req);
        return Result.ok();
    }

    /** 4.4 下线（无请求体）：手上有单也能下线，只是不再接新单 */
    @Operation(summary = "下线")
    @PostMapping("/offline")
    public Result<Void> offline() {
        riderService.offline(UserContext.getUserId());
        return Result.ok();
    }

    /** 4.5 位置上报（心跳，前端每 15 秒一次）：离线 → 40003，只写 Redis */
    @Operation(summary = "位置上报")
    @PostMapping("/location")
    public Result<Void> reportLocation(@RequestBody @Valid LocationReq req) {
        riderService.reportLocation(UserContext.getUserId(), req);
        return Result.ok();
    }
}
