package com.delivery.common.cloud.sentinel;

import com.alibaba.csp.sentinel.adapter.spring.webmvc_v6x.callback.BlockExceptionHandler;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.result.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

/**
 * Sentinel 拦截 Web 接口时的统一返回：限流 429，熔断降级 503（HTTP 状态码仍为 200，和其他接口一致）
 * <p>
 * 只对 Sentinel 自动埋点的 URL 资源生效；@SentinelResource 标注的方法要自己写 blockHandler。
 */
@Slf4j
public class SentinelBlockHandler implements BlockExceptionHandler {

    private final ObjectMapper objectMapper;

    public SentinelBlockHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, String resourceName,
                       BlockException e) throws Exception {
        CommonErrorCode errorCode = e instanceof DegradeException
                ? CommonErrorCode.SERVICE_UNAVAILABLE : CommonErrorCode.TOO_MANY_REQUESTS;
        log.warn("Sentinel 拦截 resource={} rule={}", resourceName, e.getClass().getSimpleName());
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(errorCode)));
    }
}
