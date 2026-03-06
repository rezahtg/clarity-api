package com.clarity.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT authentication filter.
 *
 * <h3>Request Flow</h3>
 * <ol>
 * <li>Read {@code Authorization: Bearer &lt;token&gt;} header</li>
 * <li>Validate token via {@link JwtService}</li>
 * <li>On success: populate {@code SecurityContextHolder} with a
 * {@link ClarityPrincipal}-based authentication</li>
 * <li>On failure: do nothing — Spring Security's access control
 * will return 401 for protected routes</li>
 * </ol>
 *
 * <p>
 * The filter is stateless — it never creates an HttpSession.
 * </p>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (!StringUtils.hasText(header) || !header.startsWith(BEARER_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        String token = header.substring(BEARER_PREFIX.length());

        jwtService.validateToken(token).ifPresent(principal -> {
            // Grant ROLE_USER for all authenticated users.
            // Role hierarchy (OWNER/PARTNER) is in the principal — not exposed via
            // authorities.
            var auth = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_USER")));
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(auth);
            log.debug("JWT auth: userId={}, household={}", principal.userId(), principal.householdId());
        });

        chain.doFilter(request, response);
    }
}
