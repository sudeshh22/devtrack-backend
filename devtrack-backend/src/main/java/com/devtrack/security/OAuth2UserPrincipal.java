package com.devtrack.security;

import com.devtrack.model.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Map;

/**
 * Wraps our User entity as an OAuth2User so Spring Security
 * can treat it uniformly in the filter chain.
 */
@Getter
public class OAuth2UserPrincipal implements OAuth2User {

    private final User user;
    private final Map<String, Object> attributes;

    public OAuth2UserPrincipal(User user, Map<String, Object> attributes) {
        this.user = user;
        this.attributes = attributes;
    }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return user.getAuthorities(); }
    @Override public Map<String, Object> getAttributes()                      { return attributes; }
    @Override public String getName()                                          { return user.getEmail(); }
}
