package com.slotqueue.booking;

import java.time.Instant;
import java.util.UUID;

public record HoldResponse(UUID holdToken, Instant expiresAt, String status) {}
