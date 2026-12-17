package com.slotqueue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.junit.jupiter.api.Assertions;

@SpringBootTest
@TestPropertySource(properties = "slotqueue.seed-demo=false")
class ContextLoadsTest {
    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void contextLoads() {
    }

    @Test
    void passwordEncoderMatchesBcryptHash() {
        String raw = "demo-secret";
        String hash = passwordEncoder.encode(raw);
        Assertions.assertTrue(passwordEncoder.matches(raw, hash));
        Assertions.assertTrue(hash.startsWith("$2"));
    }

}
