package com.facecheckin.backend.attendance;

import java.io.IOException;
import java.time.Instant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class CheckInArrivalFilter extends OncePerRequestFilter {

    private static final String RECEIVED_AT = CheckInArrivalFilter.class.getName() + ".receivedAt";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || !request.getRequestURI().equals(request.getContextPath() + "/api/v1/check-ins");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        request.setAttribute(RECEIVED_AT, Instant.now());
        chain.doFilter(request, response);
    }

    static Instant receivedAt(HttpServletRequest request) {
        Object received = request.getAttribute(RECEIVED_AT);
        return received instanceof Instant instant ? instant : Instant.now();
    }
}
