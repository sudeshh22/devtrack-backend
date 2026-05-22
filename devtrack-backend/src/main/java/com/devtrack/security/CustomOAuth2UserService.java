package com.devtrack.security;

import com.devtrack.model.Role;
import com.devtrack.model.User;
import com.devtrack.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Custom OAuth2 user service for Google login.
 *
 * Flow:
 *  1. Spring fetches user info from Google UserInfo endpoint
 *  2. This service maps it to our User entity
 *  3. New users are auto-registered as DEVELOPER
 *  4. Existing users get their lastLogin updated
 *  5. OAuth2AuthenticationSuccessHandler then issues a JWT
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        // Fetch raw attributes from Google
        OAuth2User oAuth2User = super.loadUser(userRequest);
        Map<String, Object> attrs = oAuth2User.getAttributes();

        String provider   = userRequest.getClientRegistration().getRegistrationId(); // "google"
        String providerId = (String) attrs.get("sub");          // Google unique user ID
        String email      = (String) attrs.get("email");
        String name       = (String) attrs.get("name");
        String picture    = (String) attrs.get("picture");

        log.info("OAuth2 login: provider={} email={}", provider, email);

        // Find by provider + providerId first, then fall back to email
        User user = userRepository.findByProviderAndProviderId(provider, providerId)
            .orElseGet(() -> userRepository.findByEmail(email)
                .map(existing -> {
                    // Link existing local account to Google
                    existing.setProvider(provider);
                    existing.setProviderId(providerId);
                    existing.setAvatarUrl(picture);
                    return existing;
                })
                .orElseGet(() -> {
                    // Auto-register new Google user
                    log.info("Registering new OAuth2 user: {}", email);
                    return User.builder()
                        .name(name)
                        .email(email)
                        .provider(provider)
                        .providerId(providerId)
                        .avatarUrl(picture)
                        .role(Role.DEVELOPER)  // default role for new signups
                        .enabled(true)
                        .build();
                })
            );

        user.setLastLogin(LocalDateTime.now());
        userRepository.save(user);

        // Return the user wrapped with OAuth2 attributes for the success handler
        return new OAuth2UserPrincipal(user, attrs);
    }
}
