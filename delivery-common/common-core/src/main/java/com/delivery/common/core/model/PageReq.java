package com.delivery.common.core.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 分页查询参数基类，列表查询的 Req 继承它
 * <p>
 * Controller 用法：{@code public Result<PageResult<XxxVO>> list(@Valid XxxQueryReq req)}（Query 参数，不加 @RequestBody）
 */
@Data
@Schema(description = "分页参数")
public class PageReq {

    @Schema(description = "页码，从 1 开始", example = "1")
    @Min(value = 1, message = "页码最小为 1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数 1~50", example = "10")
    @Min(value = 1, message = "每页条数最小为 1")
    @Max(value = 50, message = "每页条数最大为 50")
    private Integer pageSize = 10;
}
