package com.supermail.auth.dto;

import java.util.UUID;

public record SessionResponse(UUID userId, String email) {}
