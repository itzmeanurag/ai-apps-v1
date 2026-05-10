package com.rag.common.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Logs every API request with method, URI, status, and latency.
 * Registered in WebConfig for /api/** paths.
 */
@Slf4j
@Component
public class RequestLoggingInterceptor implements HandlerInterceptor {

    private static final String START_TIME_ATTR = "requestStartTime";

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        request.setAttribute(START_TIME_ATTR, System.currentTimeMillis());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        Long start = (Long) request.getAttribute(START_TIME_ATTR);
        long latency = start != null ? System.currentTimeMillis() - start : -1;

        log.info("method={} uri={} status={} latency_ms={} ip={}",
                request.getMethod(),
                request.getRequestURI(),
                response.getStatus(),
                latency,
                request.getRemoteAddr());
    }
}
