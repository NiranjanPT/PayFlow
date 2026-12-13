package com.payflow.security;

import com.payflow.exception.TooManyAttemptsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Limits failed verifications within this application instance. */
public class CredentialAttemptLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(5);

    private final Clock clock;
    private final Attempts<String> loginsByAddress = new Attempts<>(10);
    private final Attempts<Long> pinsByUser = new Attempts<>(5);

    public CredentialAttemptLimiter() {
        this(Clock.systemUTC());
    }

    CredentialAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public <T> Optional<T> verifyLogin(String address, Supplier<Optional<T>> verify) {
        return verify(loginsByAddress, address, verify, Optional::isPresent);
    }

    public boolean verifyPin(Long userId, BooleanSupplier verify) {
        return verify(pinsByUser, userId, verify::getAsBoolean, Boolean::booleanValue);
    }

    private <K, T> T verify(Attempts<K> attempts, K key, Supplier<T> verify, Predicate<T> valid) {
        AttemptWindow window = attempts.reserve(key, clock.instant());
        boolean failed = false;
        try {
            T result = verify.get();
            failed = !valid.test(result);
            return result;
        } finally {
            if (!failed) {
                attempts.release(key, window);
            }
        }
    }

    private static final class Attempts<K> {
        private final int limit;
        private final Map<K, AttemptWindow> byKey = new HashMap<>();
        private Instant nextCleanup = Instant.MIN;

        private Attempts(int limit) {
            this.limit = limit;
        }

        // In-flight verifications count toward the limit, and hashing runs outside the lock.
        private synchronized AttemptWindow reserve(K key, Instant now) {
            if (!now.isBefore(nextCleanup)) {
                byKey.values().removeIf(window -> window.expiredAt(now));
                nextCleanup = now.plus(WINDOW);
            }

            AttemptWindow window = byKey.get(key);
            if (window == null || window.expiredAt(now)) {
                window = new AttemptWindow(now.plus(WINDOW));
                byKey.put(key, window);
            }
            if (window.count >= limit) {
                long remainingMillis = Duration.between(now, window.expiresAt).toMillis();
                throw new TooManyAttemptsException(Math.max(1, Math.ceilDiv(remainingMillis, 1000)));
            }
            window.count++;
            return window;
        }

        private synchronized void release(K key, AttemptWindow window) {
            if (byKey.get(key) == window && --window.count == 0) {
                byKey.remove(key);
            }
        }
    }

    private static final class AttemptWindow {
        private final Instant expiresAt;
        private int count;

        private AttemptWindow(Instant expiresAt) {
            this.expiresAt = expiresAt;
        }

        private boolean expiredAt(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
