package com.scaleflow.server;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Represents a single backend worker server.
 * Tracks: health status, active connections, request count, avg latency, weight.
 * All fields are thread-safe.
 */
public class BackendServer {

    private final String name;
    private final String host;
    private final int    port;
    private final int    weight;           // Used by Weighted Round Robin

    private final AtomicBoolean healthy         = new AtomicBoolean(true);
    private final AtomicInteger activeConns     = new AtomicInteger(0);
    private final AtomicLong    totalRequests   = new AtomicLong(0);
    private final AtomicLong    totalLatencyMs  = new AtomicLong(0);
    private final AtomicLong    failureCount    = new AtomicLong(0);

    public BackendServer(String name, String host, int port, int weight) {
        this.name   = name;
        this.host   = host;
        this.port   = port;
        this.weight = weight;
    }

    // ── Connection tracking ───────────────────────────────────
    public void incrementConnections() { activeConns.incrementAndGet(); totalRequests.incrementAndGet(); }
    public void decrementConnections() { activeConns.decrementAndGet(); }
    public int  getActiveConnections() { return activeConns.get(); }

    // ── Latency tracking ──────────────────────────────────────
    public void recordLatency(long ms) { totalLatencyMs.addAndGet(ms); }
    public long getAverageLatencyMs() {
        long reqs = totalRequests.get();
        return reqs == 0 ? 0 : totalLatencyMs.get() / reqs;
    }
    public long getTotalRequests() { return totalRequests.get(); }

    // ── Health management ─────────────────────────────────────
    public boolean isHealthy()    { return healthy.get(); }
    public void markHealthy()     { healthy.set(true);  failureCount.set(0); }
    public void markUnhealthy()   { healthy.set(false); failureCount.incrementAndGet(); }
    public long getFailureCount() { return failureCount.get(); }

    // ── Getters ───────────────────────────────────────────────
    public String getName()   { return name; }
    public String getHost()   { return host; }
    public int    getPort()   { return port; }
    public int    getWeight() { return weight; }

    /** Returns a one-line JSON representation for the dashboard API. */
    public String toJson() {
        return String.format(
            "{\"name\":\"%s\",\"host\":\"%s\",\"port\":%d,\"healthy\":%b," +
            "\"activeConnections\":%d,\"totalRequests\":%d," +
            "\"avgLatencyMs\":%d,\"failureCount\":%d,\"weight\":%d}",
            name, host, port, isHealthy(),
            getActiveConnections(), getTotalRequests(),
            getAverageLatencyMs(), getFailureCount(), weight
        );
    }

    @Override
    public String toString() {
        return String.format("%s(%s:%d) healthy=%b conns=%d",
            name, host, port, isHealthy(), getActiveConnections());
    }
}
