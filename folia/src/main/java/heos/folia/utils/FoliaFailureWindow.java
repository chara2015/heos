package heos.folia.utils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe failure counter with an expiring lock period. */
final class FoliaFailureWindow {
    private final Map<String, FailureState> failures = new ConcurrentHashMap<>();

    boolean record(String key, int limit, int lockSeconds) {
        long now = System.currentTimeMillis();
        FailureState state = failures.computeIfAbsent(key, ignored -> new FailureState());
        if (state.lockedUntilMillis > now) return true;
        state.failedAttempts++;
        if (state.failedAttempts < limit) return false;
        state.failedAttempts = 0;
        state.lockedUntilMillis = now + lockSeconds * 1000L;
        return true;
    }

    boolean isBlocked(String key) {
        FailureState state = failures.get(key);
        if (state == null) return false;
        if (state.lockedUntilMillis > System.currentTimeMillis()) return true;
        state.lockedUntilMillis = 0L;
        return false;
    }

    long remainingSeconds(String key) {
        FailureState state = failures.get(key);
        if (state == null) return 0L;
        long remainingMillis = state.lockedUntilMillis - System.currentTimeMillis();
        return remainingMillis <= 0L ? 0L : (remainingMillis + 999L) / 1000L;
    }

    void reset(String key) { failures.remove(key); }

    private static final class FailureState {
        private int failedAttempts;
        private long lockedUntilMillis;
    }
}
