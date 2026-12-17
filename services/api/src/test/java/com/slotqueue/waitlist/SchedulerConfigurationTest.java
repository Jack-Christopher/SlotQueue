package com.slotqueue.waitlist;

import com.slotqueue.booking.ReservationHoldRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class SchedulerConfigurationTest {

    private final ApplicationContextRunner contextRunner =
        new ApplicationContextRunner().withUserConfiguration(TestConfig.class);

    @Test
    void falsePropertyDoesNotRegisterExpiryJob() {
        contextRunner
            .withPropertyValues("slotqueue.scheduler-enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(ExpiryJob.class));
    }

    @Test
    void truePropertyRegistersExpiryJob() {
        contextRunner
            .withPropertyValues("slotqueue.scheduler-enabled=true")
            .run(context -> assertThat(context).hasSingleBean(ExpiryJob.class));
    }

    @Configuration(proxyBeanMethods = false)
    @Import(ExpiryJob.class)
    static class TestConfig {
        @Bean JdbcTemplate jdbcTemplate() {
            return mock(JdbcTemplate.class);
        }
        @Bean WaitlistEntryRepository waitlistEntryRepository() {
            return mock(WaitlistEntryRepository.class);
        }
        @Bean WaitlistService waitlistService() {
            return mock(WaitlistService.class);
        }
        @Bean io.micrometer.core.instrument.MeterRegistry meterRegistry() {
            return io.micrometer.core.instrument.Metrics.globalRegistry;
        }
    }
}
