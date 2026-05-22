package com.devtrack.config;

import com.devtrack.security.JwtAuthFilter;
import com.devtrack.security.OAuth2AuthenticationSuccessHandler;
import com.devtrack.security.CustomOAuth2UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;

/**
 * Spring Security 6 configuration.
 *
 * Key design decisions:
 *  - STATELESS sessions  → JWT handles auth; no HttpSession created
 *  - CSRF disabled       → safe for stateless REST APIs
 *  - RBAC via @PreAuthorize on controller methods (@EnableMethodSecurity)
 *  - OAuth2 login issues a JWT on success (not a session cookie)
 *  - JwtAuthFilter runs before UsernamePasswordAuthenticationFilter
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // enables @PreAuthorize, @Secured on controller methods
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;
    private final CustomOAuth2UserService customOAuth2UserService;
    private final OAuth2AuthenticationSuccessHandler oAuth2SuccessHandler;

    @Value("${cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // ── CSRF disabled (stateless JWT API) ────────────────────────────
            .csrf(AbstractHttpConfigurer::disable)

            // ── CORS ─────────────────────────────────────────────────────────
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // ── Authorization rules ───────────────────────────────────────────
            .authorizeHttpRequests(auth -> auth
                // Public endpoints
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers("/oauth2/**", "/login/**").permitAll()
                .requestMatchers("/ws/**").permitAll()           // WebSocket handshake
                .requestMatchers("/actuator/health").permitAll()

                // Swagger (optional, for demo)
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**").permitAll()

                // Read-only endpoints: VIEWER and above
                .requestMatchers(HttpMethod.GET, "/api/projects/**").hasAnyRole("ADMIN","DEVELOPER","VIEWER")
                .requestMatchers(HttpMethod.GET, "/api/tasks/**").hasAnyRole("ADMIN","DEVELOPER","VIEWER")
                .requestMatchers(HttpMethod.GET, "/api/users/**").hasAnyRole("ADMIN","DEVELOPER","VIEWER")

                // Write endpoints: DEVELOPER and above
                .requestMatchers(HttpMethod.POST, "/api/tasks/**").hasAnyRole("ADMIN","DEVELOPER")
                .requestMatchers(HttpMethod.PUT,  "/api/tasks/**").hasAnyRole("ADMIN","DEVELOPER")
                .requestMatchers(HttpMethod.POST, "/api/projects/**").hasAnyRole("ADMIN","DEVELOPER")

                // Admin-only endpoints
                .requestMatchers(HttpMethod.DELETE, "/**").hasRole("ADMIN")
                .requestMatchers("/api/users/*/role").hasRole("ADMIN")

                // Everything else requires authentication
                .anyRequest().authenticated()
            )

            // ── Stateless session (no HttpSession) ───────────────────────────
            .sessionManagement(sess ->
                sess.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // ── Authentication provider ───────────────────────────────────────
            .authenticationProvider(authenticationProvider())

            // ── JWT filter (before Spring's username/password filter) ─────────
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)

            // ── OAuth 2.0 (Google) ────────────────────────────────────────────
            .oauth2Login(oauth2 -> oauth2
                .userInfoEndpoint(info -> info.userService(customOAuth2UserService))
                .successHandler(oAuth2SuccessHandler)
            );

        return http.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    /** BCrypt with strength 12 — industry standard for password hashing */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(allowedOrigins.split(",")));
        config.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
