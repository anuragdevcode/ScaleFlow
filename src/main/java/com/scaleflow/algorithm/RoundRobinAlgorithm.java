package com.scaleflow.algorithm;

import com.scaleflow.server.BackendServer;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Round Robin — distributes requests evenly across all healthy servers
 * in a circular fashion. Thread-safe via AtomicInteger.
 *
 * Example (3 servers): REQ1→S1, REQ2→S2, REQ3→S3, REQ4→S1 ...
 */
public class RoundRobinAlgorithm implements Algorithm {

    private final AtomicInteger counter = new AtomicInteger(0);

    @Override
    public BackendServer selectServer(List<BackendServer> servers) {
        if (servers == null || servers.isEmpty()) return null;
        int index = counter.getAndIncrement() % servers.size();
        // Keep counter from overflowing on very long runs
        if (counter.get() > 1_000_000) counter.set(0);
        return servers.get(index);
    }

    @Override
    public String name() { return "Round Robin"; }
}
