package com.delivery.merchant.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.api.merchant.dto.MerchantBriefDTO;
import com.delivery.common.core.result.PageResult;
import com.delivery.merchant.dto.MerchantQueryReq;
import com.delivery.merchant.dto.MerchantReq;
import com.delivery.merchant.entity.Merchant;
import com.delivery.merchant.vo.MerchantVO;

/**
 * 商户档案（接口文档 2.1 ~ 2.6）
 * <p>
 * Service 不返回 Result：Result 是给前端的包装，由 Controller 负责；Service 返回业务数据，出错直接抛 BizException。
 * userId 由 Controller 从 UserContext 取出后传进来，Service 不直接依赖"当前请求"，内部接口也能复用。
 */
public interface MerchantService extends IService<Merchant> {

    /** 2.1 创建商户档案，返回 merchantId */
    Long create(Long userId, MerchantReq req);

    /** 2.2 我的商户档案（查库，不走缓存） */
    MerchantVO getMine(Long userId);

    /** 2.3 修改商户档案（整体覆盖），改完删缓存 */
    void updateMine(Long userId, MerchantReq req);

    /** 2.4 修改营业状态，改完删缓存 */
    void updateBusinessStatus(Long userId, Integer businessStatus);

    /** 2.5 商户列表（分页，不走缓存） */
    PageResult<MerchantVO> list(MerchantQueryReq req);

    /** 2.6 商户详情（Cache Aside），2.7、6.2.1 也可以复用 */
    MerchantVO getMerchantCached(Long merchantId);

    /** 当前账号对应的商户，没有 → 20001。MERCHANT 角色的接口（含商品接口）都先调它拿 merchantId */
    Merchant getByUserIdOrThrow(Long userId);

    // ---------------- 内部接口（接口文档 6.2），只给 order-service 通过 Feign 调用 ----------------

    /** 6.2.1 下单前校验商户：不存在 → 20001，打烊 → 20002 */
    MerchantBriefDTO checkForOrder(Long merchantId);

    /** 6.2.2 商户账号 → 商户，不存在 → 20001；不判断营业状态 */
    MerchantBriefDTO getBriefByUserId(Long userId);
}
