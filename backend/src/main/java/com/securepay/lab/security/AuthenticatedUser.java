package com.securepay.lab.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class AuthenticatedUser implements UserDetails {
    private final UUID id;
    private final String userCode;
    private final String email;
    private final List<String> roles;
    private final String jti;
    private final Instant tokenExpiresAt;

    public AuthenticatedUser(UUID id, String userCode, String email, List<String> roles, String jti, Instant tokenExpiresAt) {
        this.id = id;
        this.userCode = userCode;
        this.email = email;
        this.roles = List.copyOf(roles);
        this.jti = jti;
        this.tokenExpiresAt = tokenExpiresAt;
    }

    public UUID getId() { return id; }
    public String getUserCode() { return userCode; }
    public String getEmail() { return email; }
    public List<String> getRoles() { return roles; }
    public String getJti() { return jti; }
    public Instant getTokenExpiresAt() { return tokenExpiresAt; }

    public boolean isAdmin() {
        return roles.contains("ADMIN");
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
    }

    @Override
    public String getPassword() { return ""; }

    @Override
    public String getUsername() { return email; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }
}
