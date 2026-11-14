package com.delivery.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@Schema(description = "秒杀页数据")
public class SeckillListVO {

    @Schema(description = "服务器当前时间。倒计时要用它校正，不能依赖用户手机的时钟")
    private LocalDateTime serverTime;

    private List<SeckillGoodsVO> list;
}
