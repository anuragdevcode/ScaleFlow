package com.scaleflow.monitor;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe metrics collection.
 * Tracks: total requests, successes, failures, per-server counts, latency histogram.
 */
public class MetricsCollector {

    private final AtomicLong totalSuccess  = new AtomicLong(0);
    private final AtomicLong totalFailures = new AtomicLong(0);

    // Per-server request counts
    private final ConcurrentHashMap<String, AtomicLong> serverRequestCount = new ConcurrentHashMap<>();
    // Per-server total latency (for average calculation)
    private final ConcurrentHashMap<String, AtomicLong> serverLatencyTotal = new ConcurrentHashMap<>();

    // Simple latency histogram buckets: <10ms, <50ms, <100ms, <250ms, 250ms+
    private final AtomicLong latBucket10  = new AtomicLong(0);
    private final AtomicLong latBucket50  = new AtomicLong(0);
    private final AtomicLong latBucket100 = new AtomicLong(0);
    private final AtomicLong latBucket250 = new AtomicLong(0);
    private final AtomicLong latBucketHigh = new AtomicLong(0);

    // Recent request log (last 100)
    private final Deque<RequestRecord> recentRequests = new ArrayDeque<>();
    private static final int MAX_RECENT = 100;

    public void recordSuccess(String serverName, long latencyMs) {
        totalSuccess.incrementAndGet();
        serverRequestCount.computeIfAbsent(serverName, k -> new AtomicLong(0)).incrementAndGet();
        serverLatencyTotal.computeIfAbsent(serverName, k -> new AtomicLong(0)).addAndGet(latencyMs);
        bucketLatency(latencyMs);
        addRecord(new RequestRecord(serverName, latencyMs, true));
    }

    public void recordFailure() {
        totalFailures.incrementAndGet();
        addRecord(new RequestRecord("N/A", 0, false));
    }

    private void bucketLatency(long ms) {
        if      (ms < 10)  latBucket10.incrementAndGet();
        else if (ms < 50)  latBucket50.incrementAndGet();
        else if (ms < 100) latBucket100.incrementAndGet();
        else if (ms < 250) latBucket250.incrementAndGet();
        else               latBucketHigh.incrementAndGet();
    }

    private synchronized void addRecord(RequestRecord r) {
        recentRequests.addFirst(r);
        if (recentRequests.size() > MAX_RECENT) recentRequests.removeLast();
    }

    // ── Getters ───────────────────────────────────────────────
    public long getTotalSuccess()  { return totalSuccess.get(); }
    public long getTotalFailures() { return totalFailures.get(); }
    public long getTotalRequests() { return totalSuccess.get() + totalFailures.get(); }

    public Map<String, Long> getServerRequestCounts() {
        Map<String, Long> result = new HashMap<>();
        serverRequestCount.forEach((k, v) -> result.put(k, v.get()));
        return result;
    }

    public synchronized List<RequestRecord> getRecentRequests(int limit) {
        List<RequestRecord> result = new ArrayList<>();
        int count = 0;
        for (RequestRecord r : recentRequests) {
            if (count++ >= limit) break;
            result.add(r);
        }
        return result;
    }

    /** Build full JSON for the dashboard API. */
    public String toJson(String algorithm, String poolJson) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"algorithm\":\"").append(algorithm).append("\",");
        sb.append("\"totalRequests\":").append(getTotalRequests()).append(",");
        sb.append("\"totalSuccess\":").append(getTotalSuccess()).append(",");
        sb.append("\"totalFailures\":").append(getTotalFailures()).append(",");
        sb.append("\"servers\":").append(poolJson).append(",");
        sb.append("\"latencyBuckets\":{");
        sb.append("\"lt10ms\":").append(latBucket10.get()).append(",");
        sb.append("\"lt50ms\":").append(latBucket50.get()).append(",");
        sb.append("\"lt100ms\":").append(latBucket100.get()).append(",");
        sb.append("\"lt250ms\":").append(latBucket250.get()).append(",");
        sb.append("\"gt250ms\":").append(latBucketHigh.get());
        sb.append("},");
        // Recent requests array
        sb.append("\"recentRequests\":[");
        List<RequestRecord> recent = getRecentRequests(20);
        for (int i = 0; i < recent.size(); i++) {
            sb.append(recent.get(i).toJson());
            if (i < recent.size() - 1) sb.append(",");
        }
        sb.append("]}");
        return sb.toString();
    }

    public void printSummary() {
        System.out.println("\n╔═══════════════════ METRICS SUMMARY ═══════════════════╗");
        System.out.printf("║  Total Requests : %-35d ║%n", getTotalRequests());
        System.out.printf("║  Successes      : %-35d ║%n", getTotalSuccess());
        System.out.printf("║  Failures       : %-35d ║%n", getTotalFailures());
        System.out.println("╠════════════════════ PER-SERVER ════════════════════════╣");
        serverRequestCount.forEach((k, v) -> {
            long totalLat = serverLatencyTotal.getOrDefault(k, new AtomicLong(0)).get();
            long avg = v.get() == 0 ? 0 : totalLat / v.get();
            System.out.printf("║  %-12s : %5d requests | avg latency: %4dms       ║%n", k, v.get(), avg);
        });
        System.out.println("╚═══════════════════════════════════════════════════════╝");
    }

    // ── Inner record ──────────────────────────────────────────
    public static class RequestRecord {
        public final String serverName;
        public final long   latencyMs;
        public final boolean success;
        public final long   timestamp;

        public RequestRecord(String serverName, long latencyMs, boolean success) {
            this.serverName = serverName;
            this.latencyMs  = latencyMs;
            this.success    = success;
            this.timestamp  = System.currentTimeMillis();
        }

        public String toJson() {
            return String.format("{\"server\":\"%s\",\"latency\":%d,\"success\":%b,\"time\":%d}",
                serverName, latencyMs, success, timestamp);
        }
    }
}
