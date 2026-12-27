package com.raviranjan.os.security;

import com.raviranjan.os.repository.AdminUserRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Loads principals from the correct table by principal type. There is
 * deliberately NO fallback to "the first admin" (the pre-Phase-2 code had
 * one, which would have turned any valid user JWT into a super-admin).
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final AdminUserRepository adminUserRepository;
    private final UserRepository userRepository;

    public CustomUserDetailsService(AdminUserRepository adminUserRepository,
                                    UserRepository userRepository) {
        this.adminUserRepository = adminUserRepository;
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String usernameOrEmail) throws UsernameNotFoundException {
        String key = usernameOrEmail == null ? "" : usernameOrEmail.trim();
        return userRepository.findByUsernameIgnoreCase(key)
                .or(() -> userRepository.findByEmailIgnoreCase(key))
                .map(UserPrincipal::create)
                .map(p -> (UserDetails) p)
                .or(() -> adminUserRepository.findByUsernameAndDeletedAtIsNull(key)
                        .or(() -> adminUserRepository.findByEmailAndDeletedAtIsNull(key))
                        .map(UserPrincipal::create))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    public UserDetails loadUserById(UUID id, String principalType) {
        if (UserPrincipal.TYPE_USER.equals(principalType)) {
            return userRepository.findById(id)
                    .map(UserPrincipal::create)
                    .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        }
        if (UserPrincipal.TYPE_ADMIN.equals(principalType)) {
            return adminUserRepository.findById(id)
                    .filter(u -> u.getDeletedAt() == null)
                    .map(UserPrincipal::create)
                    .orElseThrow(() -> new UsernameNotFoundException("Admin not found"));
        }
        // Legacy tokens (pre-Phase-2, no principal_type claim) were only ever
        // issued to admins; accept only if the id is an admin record.
        return adminUserRepository.findById(id)
                .filter(u -> u.getDeletedAt() == null)
                .map(UserPrincipal::create)
                .orElseThrow(() -> new UsernameNotFoundException("Principal not found"));
    }
}
