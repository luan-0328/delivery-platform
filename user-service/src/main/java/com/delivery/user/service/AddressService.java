package com.delivery.user.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.user.dto.AddressReq;
import com.delivery.user.entity.UserAddress;
import com.delivery.user.vo.AddressVO;

import java.util.List;

/**
 * 收货地址
 * <p>
 * 所有方法都带 userId，查询条件里都加上 user_id = 当前用户：
 * 别人的地址和不存在的地址统一返回 10004，不暴露别人的地址是否存在。
 */
public interface AddressService extends IService<UserAddress> {

    /** 每个用户最多 20 个地址 */
    int MAX_ADDRESS_COUNT = 20;

    /**
     * 地址列表，默认地址排第一个
     */
    List<AddressVO> listByUser(Long userId);

    /**
     * 新增地址，返回地址 id
     */
    Long addAddress(Long userId, AddressReq req);

    /**
     * 修改地址
     */
    void updateAddress(Long userId, Long addressId, AddressReq req);

    /**
     * 删除地址（逻辑删除）
     */
    void deleteAddress(Long userId, Long addressId);

    /**
     * 设为默认地址
     */
    void setDefault(Long userId, Long addressId);

    /**
     * 内部接口：下单时取地址快照
     */
    AddressDTO getAddressForOrder(Long addressId, Long userId);
}
