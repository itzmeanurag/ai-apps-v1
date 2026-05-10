package com.rag.auth.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * In-memory user entity implementing Spring Security's UserDetails.
 *
 * <p>Roles: EMPLOYEE, HR_ADMIN, ADMIN (hierarchy: EMPLOYEE < HR_ADMIN < ADMIN)
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEntity implements UserDetails {

    private String userId;
    private String username;
    private String password;       // BCrypt hashed
    private String role;           // ROLE_EMPLOYEE | ROLE_HR_ADMIN | ROLE_ADMIN
    private boolean enabled;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role));
    }

    @Override
    public boolean isAccountNonExpired()  { return true; }

    @Override
    public boolean isAccountNonLocked()   { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return enabled; }

    /** Convenience: strip ROLE_ prefix for display / JWT claims. */
    public String getRoleSimple() {
        return role.startsWith("ROLE_") ? role.substring(5) : role;
    }
}
