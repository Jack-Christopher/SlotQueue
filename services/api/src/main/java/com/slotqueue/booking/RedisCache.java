package com.slotqueue.booking;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.util.UUID;

@Component
public class RedisCache {

    private final StringRedisTemplate redis;

    public RedisCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void setHold(UUID token, int ttlSeconds) {
        try {
            redis.opsForValue().set("hold:" + token, token.toString(),
                    java.time.Duration.ofSeconds(ttlSeconds));
        } catch (Exception ignored) {
        }
    }

    public void deleteHold(UUID token) {
        try {
            redis.delete("hold:" + token);
        } catch (Exception ignored) {
        }
    }

    public void rateCheck(String key) {
        try {
            Long count = redis.opsForValue().increment(key, 1);
            if (count == 1) {
                redis.expire(key, java.time.Duration.ofMinutes(1));
            }
        } catch (Exception ignored) {
        }
    }

    public boolean isRateAllowed(String key, int limit) {
        try {
            Long count = redis.opsForValue().increment(key, 1);
            if (count == 1) {
                redis.expire(key, java.time.Duration.ofMinutes(1));
            }
            return count != null && count <= limit;
        } catch (Exception ignored) {
            return true;
        }
    }

    public String getAvailability(String key) {
        try {
            return redis.opsForValue().get(key);
        } catch (Exception ignored) {
            return null;
        }
    }

    public void setAvailability(String key, String value) {
        try {
            redis.opsForValue().set(key, value,
                java.time.Duration.ofSeconds(15));
        } catch (Exception ignored) {
        }
    }
}
