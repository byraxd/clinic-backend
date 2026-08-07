package com.clinic.visittracker.aop;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe in-memory per-method timing statistics (lock-free per-key CAS updates). */
@Component
public class PerformanceStatsRegistry {

    public record MethodStats(String method, long count, long totalMs, double avgMs, long maxMs) {
    }

    private record Accumulated(long count, long totalMs, long maxMs) {
        Accumulated add(long elapsedMs) {
            return new Accumulated(count + 1, totalMs + elapsedMs, Math.max(maxMs, elapsedMs));
        }
    }

    private final Map<String, Accumulated> stats = new ConcurrentHashMap<>();

    public void record(String method, long elapsedMs) {
        stats.merge(method, new Accumulated(1, elapsedMs, elapsedMs), (old, ignored) -> old.add(elapsedMs));
    }

    public List<MethodStats> snapshot() {
        return stats.entrySet().stream()
                .map(e -> new MethodStats(e.getKey(), e.getValue().count(), e.getValue().totalMs(),
                        e.getValue().count() == 0 ? 0 : (double) e.getValue().totalMs() / e.getValue().count(),
                        e.getValue().maxMs()))
                .sorted(Comparator.comparing(MethodStats::method))
                .toList();
    }

    public void reset() {
        stats.clear();
    }
}
