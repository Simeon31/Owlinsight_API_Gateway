package com.owlinsight.owlinsight_api_gateway.filters;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SubmissionLimiterTest {
    private Instant now = Instant.parse("2026-12-14T10:00:00Z");
    private final SubmissionLimiter limiter = new SubmissionLimiter(2, 3, new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    });

    @Test
    void limitsEachUserPerMinuteAndPerDay() {
        assertThat(limiter.tryAcquire("a")).isEmpty();
        assertThat(limiter.tryAcquire("a")).isEmpty();
        now = now.plusSeconds(20);
        assertThat(limiter.tryAcquire("a")).contains(Duration.ofSeconds(40));
        assertThat(limiter.tryAcquire("b")).isEmpty();

        now = now.plusSeconds(40);
        assertThat(limiter.tryAcquire("a")).as("a new minute").isEmpty();
        assertThat(limiter.tryAcquire("a")).as("the day's limit").contains(Duration.ofDays(1).minusMinutes(1));

        now = now.plus(Duration.ofDays(1));
        assertThat(limiter.tryAcquire("a")).as("a new day").isEmpty();
    }
}
