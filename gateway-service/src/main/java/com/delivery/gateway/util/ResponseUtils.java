package com.delivery.gateway.util;

import com.delivery.common.core.exception.ErrorCode;
import com.delivery.common.core.result.Result;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关直接返回 Result JSON（HTTP 状态码统一 200，和下游服务一致）
 */
public final class ResponseUtils {

    private ResponseUtils() {
    }

    public static Mono<Void> write(ServerHttpResponse response, ObjectMapper objectMapper, ErrorCode errorCode) {
        return write(response, objectMapper, Result.fail(errorCode));
    }

    public static Mono<Void> write(ServerHttpResponse response, ObjectMapper objectMapper, Result<?> result) {
        if (response.isCommitted()) {
            return Mono.empty();
        }
        response.setStatusCode(HttpStatus.OK);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(result);
        } catch (JsonProcessingException e) {
            bytes = ("{\"code\":500,\"message\":\"系统繁忙\",\"data\":null}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
