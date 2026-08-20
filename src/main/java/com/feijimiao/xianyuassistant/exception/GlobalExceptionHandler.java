package com.feijimiao.xianyuassistant.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常拦截器
 * 捕获所有异常并返回统一格式的错误信息
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    
    /**
     * 处理业务异常
     */
    @ExceptionHandler(BusinessException.class)
    public Map<String, Object> handleBusinessException(BusinessException e) {
        Map<String, Object> result = new HashMap<>();
        result.put("code", e.getCode());
        result.put("message", e.getMessage());
        return result;
    }
    
    /**
     * 处理验证码异常
     */
    @ExceptionHandler(CaptchaRequiredException.class)
    public Map<String, Object> handleCaptchaRequiredException(CaptchaRequiredException e) {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 401);
        result.put("message", e.getMessage());
        result.put("captchaUrl", e.getCaptchaUrl());
        return result;
    }

    /**
     * 处理 SSE / 异步请求超时：不写响应体，让连接静默关闭。
     * 否则 catch-all 的 Exception handler 会尝试向 text/event-stream 响应写 JSON，导致 HttpMessageNotWritableException。
     */
    @ExceptionHandler(AsyncRequestTimeoutException.class)
    public void handleAsyncTimeout(AsyncRequestTimeoutException e) {
        log.debug("异步请求超时(SSE 连接关闭): {}", e.getMessage());
    }

    /**
     * 处理所有未捕获的异常
     */
    @ExceptionHandler(Exception.class)
    public Map<String, Object> handleException(Exception e) {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 500);
        result.put("message", e.getMessage() != null ? e.getMessage() : "系统异常");
        return result;
    }
}
