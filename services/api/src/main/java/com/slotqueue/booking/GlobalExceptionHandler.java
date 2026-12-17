package com.slotqueue.booking;

import com.slotqueue.tenant.Tenant.Plan;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(QuotaExceededException.class)
    public ResponseEntity<Map<String,Object>> quota(QuotaExceededException e) {
        return ResponseEntity.status(402).body(Map.of(
            "code", e.getCode(),
            "plan", e.getPlan(),
            "limit", e.getLimit(),
            "used", e.getUsed()
        ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String,Object>> unknownTenant(IllegalArgumentException e) {
        return ResponseEntity.status(404).body(Map.of("code", "TENANT_NOT_FOUND"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String,Object>> generic(Exception e) {
        log.error("Unhandled API exception", e);
        return ResponseEntity.status(500).body(Map.of("code", "INTERNAL_ERROR"));
    }
}
