package com.sensorsdata.analytics.sso.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 为 SSO 请求生成关联 ID，并记录接口入口和出口。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SsoRequestLoggingFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String REQUEST_ID_MDC_KEY = "ssoRequestId";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("/sso/ping".equals(path)) {
            return true;
        }
        return !path.startsWith("/sso/") && !"/userinfo".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String requestId = requestId(request.getHeader(REQUEST_ID_HEADER));
        long startedAt = System.nanoTime();
        MDC.put(REQUEST_ID_MDC_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        log.info("SSO_HTTP_START method={}, path={}, params={}, remote={}",
                request.getMethod(),
                request.getRequestURI(),
                parameterNames(request),
                request.getRemoteAddr());
        try {
            filterChain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            log.error("SSO_HTTP_FAILED method={}, path={}, durationMs={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    elapsedMillis(startedAt),
                    e);
            throw e;
        } finally {
            log.info("SSO_HTTP_END method={}, path={}, status={}, durationMs={}",
                    request.getMethod(),
                    request.getRequestURI(),
                    response.getStatus(),
                    elapsedMillis(startedAt));
            MDC.remove(REQUEST_ID_MDC_KEY);
        }
    }

    private static String requestId(String candidate) {
        if (candidate != null && candidate.matches("[A-Za-z0-9._:-]{1,64}")) {
            return candidate;
        }
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String parameterNames(HttpServletRequest request) {
        if (request.getParameterMap().isEmpty()) {
            return "[]";
        }
        return request.getParameterMap().keySet().stream()
                .sorted()
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static long elapsedMillis(long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }
}
