package com.delivery.gateway.handler;

import com.delivery.common.core.exception.CommonErrorCode;
import com.delivery.common.core.exception.ErrorCode;
import com.delivery.gateway.util.ResponseUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * 网关异常统一返回 Result JSON：路由不存在 404，下游没有实例 / 连不上 / 超时 503，其他 500
 */
@Slf4j
@Order(-2)
@Component
@RequiredArgsConstructor
public class GatewayExceptionHandler implements ErrorWebExceptionHandler {

    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        String path = exchange.getRequest().getPath().value();
        ErrorCode errorCode = resolve(ex);
        if (errorCode == CommonErrorCode.SYSTEM_ERROR) {
            log.error("网关异常 {}", path, ex);
        } else {
            log.warn("网关异常 {} -> {} {}", path, errorCode.getCode(), ex.getMessage());
        }
        return ResponseUtils.write(exchange.getResponse(), objectMapper, errorCode);
    }

    private ErrorCode resolve(Throwable ex) {
        // 服务名对了但没有可用实例（服务没启动 / 没注册到 Nacos）
        if (ex instanceof NotFoundException) {
            return CommonErrorCode.SERVICE_UNAVAILABLE;
        }
        if (ex instanceof ConnectException || ex instanceof TimeoutException
                || ex.getCause() instanceof ConnectException || ex.getCause() instanceof TimeoutException) {
            return CommonErrorCode.SERVICE_UNAVAILABLE;
        }
        if (ex instanceof ResponseStatusException rse) {
            if (rse.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return CommonErrorCode.NOT_FOUND;
            }
            if (rse.getStatusCode().value() == HttpStatus.SERVICE_UNAVAILABLE.value()
                    || rse.getStatusCode().value() == HttpStatus.GATEWAY_TIMEOUT.value()) {
                return CommonErrorCode.SERVICE_UNAVAILABLE;
            }
            if (rse.getStatusCode().value() == HttpStatus.METHOD_NOT_ALLOWED.value()) {
                return CommonErrorCode.METHOD_NOT_ALLOWED;
            }
        }
        return CommonErrorCode.SYSTEM_ERROR;
    }
}
