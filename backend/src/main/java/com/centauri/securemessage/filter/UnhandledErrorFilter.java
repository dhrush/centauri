package com.centauri.securemessage.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Catches anything nothing else handled, before the server logs it. Exception messages can carry SQL values
 * or parts of a request, so only exception types and stack frames are logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UnhandledErrorFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(UnhandledErrorFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            log.error("unhandled error {}", describe(e));
            if (!response.isCommitted()) {
                response.resetBuffer();
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                try {
                    response.getWriter().write("{\"message\":\"Unexpected error\",\"fields\":{}}");
                } catch (IOException clientGone) {
                    log.warn("could not write error response");
                }
            }
        }
    }

    private static String describe(Throwable error) {
        var text = new StringBuilder();
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            text.append(cause == error ? "" : "\ncaused by ").append(cause.getClass().getName());
            for (StackTraceElement frame : cause.getStackTrace()) {
                text.append("\n\tat ").append(frame);
            }
        }
        return text.toString();
    }
}
