package com.bank.security.service;

import com.bank.security.exception.ConflictException;
import com.bank.security.exception.UnauthorizedException;
import com.bank.security.model.*;
import com.bank.security.model.entity.User;
import com.bank.security.repository.UserRepository;
import com.bank.security.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;

    public Mono<LoginResponse> authenticate(LoginRequest request) {
        return userRepository.findByUsername(request.getUsername())
                .switchIfEmpty(Mono.error(new UnauthorizedException("Credenciales inválidas")))
                .flatMap(user -> {
                    // Validar password
                    if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
                        return Mono.error(new UnauthorizedException("Credenciales inválidas"));
                    }

                    // Generar tokens
                    String accessToken = jwtUtil.generateToken(user.getUsername(), user.getRoles());
                    String refreshToken = UUID.randomUUID().toString();

                    // Actualizar refresh token
                    user.setRefreshToken(refreshToken);

                    return userRepository.save(user)
                            .map(savedUser -> new LoginResponse()
                                    .token(accessToken)
                                    .refreshToken(refreshToken)
                                    .tokenType("Bearer")
                                    .expiresIn(3600L)
                                    .username(savedUser.getUsername())
                                    .roles(savedUser.getRoles()));
                });
    }

    public Mono<ValidationResponse> validateToken(String token) {
        return Mono.fromCallable(() -> {
            if (!jwtUtil.validateToken(token)) {
                return new ValidationResponse().valid(false);
            }

            String username = jwtUtil.extractUsername(token);
            List<String> roles = jwtUtil.extractRoles(token);
            OffsetDateTime expiresAt = jwtUtil.extractExpiration(token);

            return new ValidationResponse()
                    .valid(true)
                    .username(username)
                    .roles(roles)
                    .expiresAt(expiresAt);
        });
    }

    public Mono<UserResponse> registerUser(RegisterRequest request) {
        log.info("========== REGISTER USER REQUEST ==========");
        log.info("Username: {}", request.getUsername());
        log.info("Email: {}", request.getEmail());
        log.info("FirstName: {}", request.getFirstName());
        log.info("LastName: {}", request.getLastName());
        log.info("Roles: {}", request.getRoles());
        log.info("==========================================");

        // Validar que no exista el usuario
        return userRepository.existsByUsername(request.getUsername())
                .doOnNext(exists -> log.info("Username exists: {}", exists))
                .flatMap(exists -> {
                    if (exists) {
                        log.warn("Username already exists: {}", request.getUsername());
                        return Mono.error(new ConflictException("El usuario ya existe"));
                    }
                    return userRepository.existsByEmail(request.getEmail());
                })
                .doOnNext(exists -> log.info("Email exists: {}", exists))
                .flatMap(exists -> {
                    if (exists) {
                        log.warn("Email already exists: {}", request.getEmail());
                        return Mono.error(new ConflictException("El email ya está registrado"));
                    }

                    // Crear usuario
                    User user = new User();
                    user.setUsername(request.getUsername());
                    user.setEmail(request.getEmail());
                    user.setPassword(passwordEncoder.encode(request.getPassword()));
                    user.setFirstName(request.getFirstName());
                    user.setLastName(request.getLastName());
                    user.setRoles(request.getRoles() != null ? request.getRoles() : List.of("ROLE_USER"));
                    user.setCreatedAt(LocalDateTime.now());
                    user.setUpdatedAt(LocalDateTime.now());

                    log.info("Creating new user: {}", user.getUsername());
                    log.info("User object: {}", user);

                    return userRepository.save(user);
                })
                .map(this::mapToUserResponse)
                .doOnSuccess(response -> log.info("User registered successfully: {}", response.getUsername()))
                .doOnError(error -> log.error("Error registering user", error));
    }

    public Mono<LoginResponse> refreshToken(String refreshToken) {
        return userRepository.findByRefreshToken(refreshToken)
                .switchIfEmpty(Mono.error(new UnauthorizedException("Refresh token inválido")))
                .flatMap(user -> {
                    String newAccessToken = jwtUtil.generateToken(user.getUsername(), user.getRoles());
                    String newRefreshToken = UUID.randomUUID().toString();

                    user.setRefreshToken(newRefreshToken);

                    return userRepository.save(user)
                            .map(savedUser -> new LoginResponse()
                                    .token(newAccessToken)
                                    .refreshToken(newRefreshToken)
                                    .tokenType("Bearer")
                                    .expiresIn(3600L)
                                    .username(savedUser.getUsername())
                                    .roles(savedUser.getRoles()));
                });
    }

    private UserResponse mapToUserResponse(User user) {
        return new UserResponse()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .roles(user.getRoles())
                .createdAt(user.getCreatedAt().atOffset(ZoneOffset.UTC))
                .updatedAt(user.getUpdatedAt().atOffset(ZoneOffset.UTC));
    }
}