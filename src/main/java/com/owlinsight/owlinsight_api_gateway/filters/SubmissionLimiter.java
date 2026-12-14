package com.owlinsight.owlinsight_api_gateway.filters;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits how many analyses a user can start, because each one costs money. Only POST requests (submit and
 * re-run) count; polling and decisions are free. Above a limit the caller gets 429 with Retry-After.
 *
 * <p>Counts are kept in memory: every gateway instance counts on its own and a restart resets them. That is
 * enough to stop runaway use; it is not exact accounting.
 */
public class SubmissionLimiter {
    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration DAY = Duration.ofDays(1);
    private static final int PURGE_THRESHOLD = 10_000;

    private final int perMinute;
    private final int perDay;
    private final Clock clock;
    private final Map<String, Usage> usageByUser = new ConcurrentHashMap<>();

    public SubmissionLimiter(int perMinute, int perDay, Clock clock) {
        this.perMinute = perMinute;
        this.perDay = perDay;
        this.clock = clock;
    }

    public HandlerFilterFunction<ServerResponse, ServerResponse> filter() {
        return (request, next) -> {
            Authentication user = SecurityContextHolder.getContext().getAuthentication();
            if (request.method() != HttpMethod.POST || user == null) {
                return next.handle(request);
            }
            Optional<Duration> wait = tryAcquire(user.getName());
            if (wait.isEmpty()) {
                return next.handle(request);
            }
            return ServerResponse.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, wait.get().toSeconds())))
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                            "You have started too many analyses. Please try again later."));
        };
    }

    /** @return empty if the user may start an analysis (it is counted), otherwise how long to wait */
    Optional<Duration> tryAcquire(String user) {
        Instant now = clock.instant();
        if (usageByUser.size() > PURGE_THRESHOLD) {
            usageByUser.values().removeIf(usage -> usage.day().isOver(now));
        }
        Duration[] wait = new Duration[1];
        usageByUser.compute(user, (key, usage) -> {
            Window minute = usage == null ? null : usage.minute();
            Window day = usage == null ? null : usage.day();
            minute = minute == null || minute.isOver(now) ? new Window(now.plus(MINUTE), 0) : minute;
            day = day == null || day.isOver(now) ? new Window(now.plus(DAY), 0) : day;
            if (day.count() >= perDay) {
                wait[0] = Duration.between(now, day.end());
            } else if (minute.count() >= perMinute) {
                wait[0] = Duration.between(now, minute.end());
            } else {
                minute = minute.plusOne();
                day = day.plusOne();
            }
            return new Usage(minute, day);
        });
        return Optional.ofNullable(wait[0]);
    }

    private record Usage(Window minute, Window day) {
    }

    private record Window(Instant end, int count) {
        boolean isOver(Instant now) {
            return !now.isBefore(end);
        }

        Window plusOne() {
            return new Window(end, count + 1);
        }
    }
}
