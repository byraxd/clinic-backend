package com.clinic.patientservice.aop;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Thread-safe in-memory registry of per-method timing statistics fed by {@link TimingAspect}.
 */
@Component
public class MethodStatsRegistry {

    /**
     * Immutable snapshot of one method's accumulated stats.
     */
    public record MethodStats(String method, long count, long totalMs, double avgMs, long maxMs) {
    }

    private static final class Accumulator {
        private long count;
        private long totalMs;
        private long maxMs;

        private synchronized void record(long millis) {
            count++;
            totalMs += millis;
            maxMs = Math.max(maxMs, millis);
        }

        private synchronized MethodStats snapshot(String method) {
            return new MethodStats(method, count, totalMs, count == 0 ? 0 : (double) totalMs / count, maxMs);
        }
    }

    private final ConcurrentMap<String, Accumulator> stats = new ConcurrentHashMap<>();

    public void record(String method, long millis) {
        stats.computeIfAbsent(method, key -> new Accumulator()).record(millis);
    }

    public List<MethodStats> snapshot() {
        return stats.entrySet().stream()
                .map(entry -> entry.getValue().snapshot(entry.getKey()))
                .sorted(Comparator.comparing(MethodStats::method))
                .toList();
    }

    public void reset() {
        stats.clear();
    }
}
