package com.travel.common.logging.filter;

import com.travel.common.core.constant.MdcKey;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MdcLoggingFilter extends OncePerRequestFilter {
    public static final String X_TRACE_ID = "X-Trace-Id";
    private static final Pattern SAFE_TRACE_ID = Pattern.compile("^[a-zA-Z0-9\\-_]{1,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String traceId = request.getHeader(X_TRACE_ID);
            if (traceId == null || !SAFE_TRACE_ID.matcher(traceId.trim()).matches()) {
                traceId = UUID.randomUUID().toString();
            } else {
                traceId = traceId.trim();
            }
            MDC.put(MdcKey.TRACE_ID, traceId);
            response.setHeader(X_TRACE_ID, traceId);

            filterChain.doFilter(request, response);
        } finally {
            MDC.clear();
        }
    }
}
