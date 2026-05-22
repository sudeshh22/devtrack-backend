package com.devtrack.security;

import com.devtrack.service.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * After successful Google OAuth2 login, redirect to the React frontend
 * with a JWT in the URL fragment (or query param).
 *
 * Frontend handles: /oauth2/redirect#token=<jwt>
 * and stores it in memory (not localStorage) for subsequent API calls.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final JwtService jwtService;

    @Value("${cors.allowed-origins}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {

        OAuth2UserPrincipal principal = (OAuth2UserPrincipal) authentication.getPrincipal();

        String accessToken  = jwtService.generateAccessToken(principal.getUser());
        String refreshToken = jwtService.generateRefreshToken(principal.getUser());

        log.info("OAuth2 login successful for: {}", principal.getUser().getEmail());

        // Redirect to React app with JWT — frontend extracts and stores in memory
        String redirectUrl = frontendUrl.split(",")[0]
            + "/oauth2/redirect"
            + "?token=" + URLEncoder.encode(accessToken, StandardCharsets.UTF_8)
            + "&refresh=" + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8);

        response.sendRedirect(redirectUrl);
    }
}
