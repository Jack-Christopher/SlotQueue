package com.slotqueue.booking;

import java.util.UUID;

public record HoldRequest(UUID slotId, String email) {}
