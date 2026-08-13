package com.example.app.auth.dto;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        String username,
        String role
) {
}
