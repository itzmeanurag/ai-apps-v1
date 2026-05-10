package com.rag.auth.service;

import com.rag.auth.dto.LoginRequest;
import com.rag.auth.dto.LoginResponse;
import com.rag.auth.entity.UserEntity;
import com.rag.auth.repository.UserRepository;
import com.rag.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Authentication service — validates credentials and issues JWT tokens.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public LoginResponse login(LoginRequest request) {
        UserEntity user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new BusinessException("Invalid username or password", HttpStatus.UNAUTHORIZED));

        if (!user.isEnabled()) {
            throw new BusinessException("Account is disabled", HttpStatus.UNAUTHORIZED);
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.warn("Failed login attempt for username={}", request.getUsername());
            throw new BusinessException("Invalid username or password", HttpStatus.UNAUTHORIZED);
        }

        String token = jwtService.generateToken(user.getUserId(), user.getUsername(), user.getRoleSimple());
        log.info("Successful login for username={} role={}", user.getUsername(), user.getRoleSimple());

        return LoginResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .role(user.getRoleSimple())
                .username(user.getUsername())
                .expiresIn(jwtService.getExpirationSeconds())
                .build();
    }
}
