package com.bank.security.controller;

import com.bank.security.api.AuthenticationApi;
import com.bank.security.model.*;
import com.bank.security.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Slf4j
@RestController
@RequiredArgsConstructor
public class AuthController implements AuthenticationApi {

    private final AuthService authService;

    @Override
    public Mono<ResponseEntity<LoginResponse>> login(
            Mono<LoginRequest> loginRequest,
            ServerWebExchange exchange) {

        log.info("Login request received");

        return loginRequest
                .doOnNext(req -> log.info("Login attempt for username: {}", req.getUsername()))
                .flatMap(authService::authenticate)
                .map(ResponseEntity::ok)
                .doOnError(error -> log.error("Login failed", error));
    }

    @Override
    public Mono<ResponseEntity<ValidationResponse>> validateToken(
            Mono<ValidateTokenRequest> validateTokenRequest,
            ServerWebExchange exchange) {

        log.info("Validate token request received");

        return validateTokenRequest
                .flatMap(request -> authService.validateToken(request.getToken()))
                .map(ResponseEntity::ok)
                .doOnError(error -> log.error("Token validation failed", error));
    }

    @Override
    public Mono<ResponseEntity<UserResponse>> registerUser(
            Mono<RegisterRequest> registerRequest,
            ServerWebExchange exchange) {

        log.info("Register user request received");

        return registerRequest
                .doOnNext(req -> {
                    log.info("Register request details:");
                    log.info("Username: {}", req.getUsername());
                    log.info("Email: {}", req.getEmail());
                    log.info("FirstName: {}", req.getFirstName());
                    log.info("LastName: {}", req.getLastName());
                    log.info("Roles: {}", req.getRoles());
                })
                .flatMap(authService::registerUser)
                .map(response -> ResponseEntity.status(HttpStatus.CREATED).body(response))
                .doOnSuccess(response -> log.info("User registered successfully"))
                .doOnError(error -> log.error("User registration failed", error));
    }

    @Override
    public Mono<ResponseEntity<LoginResponse>> refreshToken(
            Mono<RefreshTokenRequest> refreshTokenRequest,
            ServerWebExchange exchange) {

        log.info("Refresh token request received");

        return refreshTokenRequest
                .flatMap(request -> authService.refreshToken(request.getRefreshToken()))
                .map(ResponseEntity::ok)
                .doOnError(error -> log.error("Token refresh failed", error));
    }

}
