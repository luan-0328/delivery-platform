package com.delivery.merchant.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.common.core.result.PageResult;
import com.delivery.merchant.dto.GoodsQueryReq;
import com.delivery.merchant.dto.GoodsReq;
import com.delivery.merchant.dto.GoodsUpdateReq;
import com.delivery.merchant.entity.Goods;
import com.delivery.merchant.vo.GoodsVO;

import java.util.List;

/**
 * 商品（接口文档 2.7 ~ 2.12）
 * <p>
 * userId 由 Controller 从 UserContext 取出后传进来，和 MerchantService 保持一致。
 * GoodsService 依赖 MerchantService，反过来 MerchantService 不要再依赖 GoodsService，否则循环依赖。
 */
public interface GoodsService extends IService<Goods> {

    /** 2.7 用户浏览某个商户的上架商品 */
    List<GoodsVO> listOnShelf(Long merchantId);

    /** 2.8 新增商品，返回 goodsId */
    Long addGoods(Long userId, GoodsReq req);

    /** 2.9 修改名称、价格、库存（只改传了的字段） */
    void updateGoods(Long userId, Long goodsId, GoodsUpdateReq req);

    /** 2.10 只改库存（改成"现在能卖多少"，内部按差值同步 MySQL） */
    void updateStock(Long userId, Long goodsId, Integer stock);

    /** 2.11 上架 / 下架 */
    void updateStatus(Long userId, Long goodsId, Integer status);

    /** 2.12 我的商品列表 */
    PageResult<GoodsVO> listMine(Long userId, GoodsQueryReq req);
}
