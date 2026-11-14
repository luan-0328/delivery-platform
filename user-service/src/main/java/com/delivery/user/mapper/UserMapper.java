package com.delivery.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.user.entity.User;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {
}
