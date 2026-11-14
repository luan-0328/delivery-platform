package com.delivery.dispatch.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.delivery.dispatch.entity.LocalMessage;
import org.apache.ibatis.annotations.Mapper;

/** t_local_message 本地消息表 */
@Mapper
public interface LocalMessageMapper extends BaseMapper<LocalMessage> {
}
