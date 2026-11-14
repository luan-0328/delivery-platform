package com.delivery.user.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.delivery.api.user.dto.AddressDTO;
import com.delivery.api.user.enums.UserErrorCode;
import com.delivery.common.core.exception.BizException;
import com.delivery.user.dto.AddressReq;
import com.delivery.user.entity.UserAddress;
import com.delivery.user.mapper.AddressMapper;
import com.delivery.user.service.AddressService;
import com.delivery.user.vo.AddressVO;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AddressServiceImpl extends ServiceImpl<AddressMapper, UserAddress> implements AddressService {

    /** t_user_address.is_default 的取值 */
    private static final int DEFAULT_YES = 1;
    private static final int DEFAULT_NO = 0;

    @Override
    public List<AddressVO> listByUser(Long userId) {
        return lambdaQuery()
                .eq(UserAddress::getUserId, userId)
                .orderByDesc(UserAddress::getIsDefault)   // 默认地址排第一
                .orderByDesc(UserAddress::getCreateTime)
                .list()
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addAddress(Long userId, AddressReq req) {
        // 1. 数量上限。两个请求并发时可能都通过检查变成 21 个，收货地址这种场景可以接受，不加锁
        long count = lambdaQuery().eq(UserAddress::getUserId, userId).count();
        if (count >= MAX_ADDRESS_COUNT) {
            throw new BizException(UserErrorCode.ADDRESS_LIMIT);
        }

        // 2. 第一个地址自动设为默认；要求设为默认时，先把其他地址的默认标记去掉
        boolean makeDefault = count == 0 || Boolean.TRUE.equals(req.getIsDefault());
        if (makeDefault && count > 0) {
            clearDefault(userId);
        }

        // 3. 保存。userId 用服务端的当前用户，不信任前端
        UserAddress address = new UserAddress();
        // isDefault 在请求里是 Boolean、在实体里是 Integer，类型不同 BeanUtils 会静默跳过，所以单独处理
        BeanUtils.copyProperties(req, address, "isDefault");
        address.setUserId(userId);
        address.setIsDefault(makeDefault ? DEFAULT_YES : DEFAULT_NO);
        save(address);
        return address.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAddress(Long userId, Long addressId, AddressReq req) {
        UserAddress address = getOwnedAddress(userId, addressId);

        BeanUtils.copyProperties(req, address, "id", "userId", "isDefault");
        // isDefault：true 设为默认；false 取消默认；不传保持不变
        if (Boolean.TRUE.equals(req.getIsDefault()) && !isDefault(address)) {
            clearDefault(userId);
            address.setIsDefault(DEFAULT_YES);
        } else if (Boolean.FALSE.equals(req.getIsDefault())) {
            address.setIsDefault(DEFAULT_NO);
        }
        updateById(address);
    }

    @Override
    public void deleteAddress(Long userId, Long addressId) {
        getOwnedAddress(userId, addressId);
        // 实体上有 @TableLogic，removeById 实际执行的是 UPDATE ... SET deleted = 1
        // 删除默认地址时不自动指定新的默认地址（接口文档 1.9）
        removeById(addressId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long userId, Long addressId) {
        UserAddress address = getOwnedAddress(userId, addressId);
        if (isDefault(address)) {
            return;
        }
        clearDefault(userId);
        lambdaUpdate()
                .eq(UserAddress::getId, addressId)
                .set(UserAddress::getIsDefault, DEFAULT_YES)
                .update();
    }

    @Override
    public AddressDTO getAddressForOrder(Long addressId, Long userId) {
        UserAddress address = getOwnedAddress(userId, addressId);
        AddressDTO dto = new AddressDTO();
        BeanUtils.copyProperties(address, dto);
        return dto;
    }

    /**
     * 查地址并校验属于该用户：不存在、已删除、属于别人，都返回 10004
     */
    private UserAddress getOwnedAddress(Long userId, Long addressId) {
        UserAddress address = lambdaQuery()
                .eq(UserAddress::getId, addressId)
                .eq(UserAddress::getUserId, userId)
                .one();
        if (address == null) {
            throw new BizException(UserErrorCode.ADDRESS_NOT_FOUND);
        }
        return address;
    }

    /**
     * 取消该用户所有地址的默认标记
     */
    private void clearDefault(Long userId) {
        lambdaUpdate()
                .eq(UserAddress::getUserId, userId)
                .eq(UserAddress::getIsDefault, DEFAULT_YES)
                .set(UserAddress::getIsDefault, DEFAULT_NO)
                .update();
    }

    /**
     * isDefault 是 Integer，直接用 == 比较会自动拆箱，值为 null 时空指针，所以用 equals
     */
    private boolean isDefault(UserAddress address) {
        return Integer.valueOf(DEFAULT_YES).equals(address.getIsDefault());
    }

    private AddressVO toVO(UserAddress address) {
        AddressVO vo = new AddressVO();
        BeanUtils.copyProperties(address, vo, "isDefault");
        vo.setIsDefault(isDefault(address));
        return vo;
    }
}
