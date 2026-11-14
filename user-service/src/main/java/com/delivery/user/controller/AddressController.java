package com.delivery.user.controller;

import com.delivery.common.core.context.UserContext;
import com.delivery.common.core.enums.UserRole;
import com.delivery.common.core.result.Result;
import com.delivery.common.web.annotation.RequireRole;
import com.delivery.user.dto.AddressReq;
import com.delivery.user.service.AddressService;
import com.delivery.user.vo.AddressVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 收货地址（接口文档 1.6 ~ 1.10），只有 USER 角色能访问
 * <p>
 * 参数从哪来：
 * <ul>
 *     <li>当前用户 → UserContext.getUserId()（不从参数里拿）；</li>
 *     <li>操作哪个地址 → URL 路径 {id}，用 {@code @PathVariable} 取；</li>
 *     <li>地址内容 → JSON 请求体，用 {@code @RequestBody} 取。</li>
 * </ul>
 */
@Tag(name = "收货地址")
@RequireRole(UserRole.USER)
@RestController
@RequestMapping("/user/address")
@RequiredArgsConstructor
public class AddressController {

    private final AddressService addressService;

    @Operation(summary = "收货地址列表")
    @GetMapping("/list")
    public Result<List<AddressVO>> list() {
        return Result.ok(addressService.listByUser(UserContext.getUserId()));
    }

    @Operation(summary = "新增收货地址")
    @PostMapping
    public Result<Long> add(@RequestBody @Valid AddressReq req) {
        return Result.ok(addressService.addAddress(UserContext.getUserId(), req));
    }

    @Operation(summary = "修改收货地址")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") Long id, @RequestBody @Valid AddressReq req) {
        addressService.updateAddress(UserContext.getUserId(), id, req);
        return Result.ok();
    }

    @Operation(summary = "删除收货地址")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        addressService.deleteAddress(UserContext.getUserId(), id);
        return Result.ok();
    }

    @Operation(summary = "设为默认地址")
    @PutMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable("id") Long id) {
        addressService.setDefault(UserContext.getUserId(), id);
        return Result.ok();
    }
}
