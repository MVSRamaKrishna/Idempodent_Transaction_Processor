package com.assessment.txn.apiserver;

import com.assessment.txn.config.AdminToken;
import com.assessment.txn.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Bearer-token check with a constant-time comparison. 401 = no credentials, 403 = wrong credentials. */
public class AdminAuthInterceptor implements HandlerInterceptor {
    private final byte[] expected;

    public AdminAuthInterceptor(AdminToken token) { this.expected = token.value().getBytes(StandardCharsets.UTF_8); }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        String header = req.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) throw ApiException.unauthorized();
        byte[] given = header.substring(7).trim().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(given, expected)) throw ApiException.forbidden();
        return true;
    }
}
