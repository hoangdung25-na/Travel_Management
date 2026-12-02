package com.travel.common.security.filter;

import com.travel.common.security.context.UserContext;
import com.travel.common.core.security.InternalSignatureUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class UserHeaderFilter extends OncePerRequestFilter {
    public static final String X_USER_ID = "X-User-Id";
    public static final String X_USER_ROLES = "X-User-Roles";
    public static final String X_USER_EMAIL = "X-User-Email";

    private final String internalSecret;

    public UserHeaderFilter() {
        this(InternalSignatureUtils.DEFAULT_DEV_SECRET);
    }

    public UserHeaderFilter(String internalSecret) {
        this.internalSecret = (internalSecret != null && !internalSecret.isBlank())
                ? internalSecret
                : InternalSignatureUtils.DEFAULT_DEV_SECRET;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        boolean authenticatedByThisFilter = false;
        try {
            String userId = request.getHeader(X_USER_ID);
            String userRoles = request.getHeader(X_USER_ROLES);
            String userEmail = request.getHeader(X_USER_EMAIL);
            String timestamp = request.getHeader(InternalSignatureUtils.X_INTERNAL_TIMESTAMP);
            String signature = request.getHeader(InternalSignatureUtils.X_INTERNAL_SIGNATURE);

            if (userId != null && !userId.isBlank()
                    && InternalSignatureUtils.verify(userId, userRoles, userEmail, timestamp, signature, internalSecret)) {
                UserContext.setUserId(userId.trim());

                List<GrantedAuthority> authorities = Collections.emptyList();
                if (userRoles != null && !userRoles.isBlank()) {
                    UserContext.setUserRoles(userRoles.trim());
                    authorities = Arrays.stream(userRoles.split(","))
                            .map(String::trim)
                            .filter(role -> !role.isEmpty())
                            .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                            .map(SimpleGrantedAuthority::new)
                            .map(GrantedAuthority.class::cast)
                            .toList();
                }

                if (userEmail != null && !userEmail.isBlank()) {
                    UserContext.setUserEmail(userEmail.trim());
                }

                PreAuthenticatedAuthenticationToken authentication =
                        new PreAuthenticatedAuthenticationToken(userId.trim(), null, authorities);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                authenticatedByThisFilter = true;
            }

            filterChain.doFilter(request, response);
        } finally {
            UserContext.clear();
            if (authenticatedByThisFilter) {
                SecurityContextHolder.clearContext();
            }
        }
    }
}
