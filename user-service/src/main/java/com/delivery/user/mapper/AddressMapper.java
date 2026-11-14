package com.delivery.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.user.entity.UserAddress;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AddressMapper extends BaseMapper<UserAddress> {
}
