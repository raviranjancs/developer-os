package com.raviranjan.os.security;

import com.raviranjan.os.domain.entity.AdminUser;
import com.raviranjan.os.domain.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Authenticated principal for both account types. principalType ("USER" or
 * "ADMIN") is embedded in the JWT and decides which table the filter loads
 * from — a user token can never resolve to an admin record.
 */
public class UserPrincipal implements UserDetails {

    public static final String TYPE_USER = "USER";
    public static final String TYPE_ADMIN = "ADMIN";

    private final UUID id;
    private final String username;
    private final String email;
    private final String password;
    private final boolean active;
    private final String principalType;
    private final Collection<? extends GrantedAuthority> authorities;

    public UserPrincipal(UUID id, String username, String email, String password, boolean active,
                         String principalType, Collection<? extends GrantedAuthority> authorities) {
        this.id = id;
        this.username = username;
        this.email = email;
        this.password = password;
        this.active = active;
        this.principalType = principalType;
        this.authorities = authorities;
    }

    public static UserPrincipal create(User user) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (user.getRoles() != null) {
            user.getRoles().forEach(role -> {
                if (role != null && role.getName() != null && !role.getName().isBlank()) {
                    String rName = role.getName().trim();
                    authorities.add(new SimpleGrantedAuthority(
                            rName.startsWith("ROLE_") ? rName : "ROLE_" + rName));
                }
            });
        }
        // A platform user can never carry admin authorities, even if a role
        // row was mis-assigned; admin access requires an AdminUser record.
        authorities.removeIf(a -> a.getAuthority().equals("ROLE_SUPER_ADMIN")
                || a.getAuthority().equals("ROLE_ADMIN"));
        return new UserPrincipal(user.getId(), user.getUsername(), user.getEmail(),
                user.getPasswordHash(), user.isActive(), TYPE_USER, authorities);
    }

    public static UserPrincipal create(AdminUser user) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
        authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        if (user.getRoles() != null) {
            user.getRoles().forEach(role -> {
                if (role != null && role.getName() != null && !role.getName().isBlank()) {
                    String rName = role.getName().trim();
                    authorities.add(new SimpleGrantedAuthority(rName));
                    if (!rName.startsWith("ROLE_")) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + rName));
                    }
                }
            });
        }
        return new UserPrincipal(user.getId(), user.getUsername(), user.getEmail(),
                user.getPasswordHash(), user.isActive() && user.getDeletedAt() == null,
                TYPE_ADMIN, authorities);
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPrincipalType() { return principalType; }
    public boolean isAdmin() { return TYPE_ADMIN.equals(principalType); }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }
    @Override
    public String getPassword() { return password; }
    @Override
    public String getUsername() { return username; }
    @Override
    public boolean isAccountNonExpired() { return true; }
    @Override
    public boolean isAccountNonLocked() { return true; }
    @Override
    public boolean isCredentialsNonExpired() { return true; }
    @Override
    public boolean isEnabled() { return active; }
}
