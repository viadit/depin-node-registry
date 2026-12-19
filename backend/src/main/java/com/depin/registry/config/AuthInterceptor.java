package com.depin.registry.config;

import com.depin.registry.auth.JwtService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Lightweight JWT guard for operator-only endpoints (node registration,
 * heartbeat ingestion). Public read endpoints stay open — a DePIN registry
 * is meant to be publicly auditable.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String WALLET_ATTR = "authenticatedWallet";
    public static final String PUBKEY_ATTR = "authenticatedPubkey";

    private final JwtService jwtService;

    public AuthInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwtService.parse(header.substring(7));
                request.setAttribute(WALLET_ATTR, claims.getSubject());
                request.setAttribute(PUBKEY_ATTR, claims.get("pubkey", String.class));
                return true;
            } catch (Exception ignored) {
                // fall through to 401
            }
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Missing or invalid bearer token\"}");
        return false;
    }
}
