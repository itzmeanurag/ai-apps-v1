package com.rag.auth.repository;

import com.rag.auth.entity.UserEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory user store.
 * Seeded with three default users on startup.
 *
 * <p>Default users:
 * <ul>
 *   <li>admin / admin123 — ROLE_ADMIN</li>
 *   <li>hr_manager / hr123 — ROLE_HR_ADMIN</li>
 *   <li>employee1 / emp123 — ROLE_EMPLOYEE</li>
 * </ul>
 */
@Slf4j
@Repository
public class UserRepository {

    private final Map<String, UserEntity> store = new ConcurrentHashMap<>();

    public UserRepository(PasswordEncoder passwordEncoder) {
        seed(passwordEncoder);
    }

    private void seed(PasswordEncoder encoder) {
        List.of(
            UserEntity.builder()
                .userId("usr-001").username("admin")
                .password(encoder.encode("admin123"))
                .role("ROLE_ADMIN").enabled(true).build(),
            UserEntity.builder()
                .userId("usr-002").username("hr_manager")
                .password(encoder.encode("hr123"))
                .role("ROLE_HR_ADMIN").enabled(true).build(),
            UserEntity.builder()
                .userId("usr-003").username("employee1")
                .password(encoder.encode("emp123"))
                .role("ROLE_EMPLOYEE").enabled(true).build()
        ).forEach(u -> store.put(u.getUsername(), u));

        log.info("UserRepository seeded with {} default users", store.size());
    }

    public Optional<UserEntity> findByUsername(String username) {
        return Optional.ofNullable(store.get(username));
    }

    public Optional<UserEntity> findByUserId(String userId) {
        return store.values().stream()
                .filter(u -> u.getUserId().equals(userId))
                .findFirst();
    }

    public void save(UserEntity user) {
        store.put(user.getUsername(), user);
    }

    public List<UserEntity> findAll() {
        return List.copyOf(store.values());
    }
}
