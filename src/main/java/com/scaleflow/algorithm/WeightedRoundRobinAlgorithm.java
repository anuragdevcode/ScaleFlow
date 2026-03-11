package com.scaleflow.algorithm;

import com.scaleflow.server.BackendServer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Weighted Round Robin — servers with higher weight receive proportionally
 * more requests. Useful when backends have different CPU/RAM capacities.
 *
 * A server with weight=3 gets 3 requests for every 1 request sent to
 * a server with weight=1.
 *
 * Implementation: expand servers into a virtual list based on weight,
 * then round-robin over the expanded list.
 */
public class WeightedRoundRobinAlgorithm implements Algorithm {

    private final AtomicInteger counter = new AtomicInteger(0);
    // Cached expanded list — rebuilt when pool changes
    private volatile List<BackendServer> expanded = new ArrayList<>();

    /** Call this whenever the server pool changes. */
    public void rebuildWeightList(List<BackendServer> servers) {
        List<BackendServer> newList = new ArrayList<>();
        for (BackendServer s : servers) {
            int w = Math.max(1, s.getWeight());
            for (int i = 0; i < w; i++) newList.add(s);
        }
        this.expanded = newList;
    }

    @Override
    public BackendServer selectServer(List<BackendServer> servers) {
        if (servers == null || servers.isEmpty()) return null;
        // Rebuild if sizes differ (new server added/removed)
        if (expanded.size() == 0 || expanded.stream().distinct().count() != servers.size()) {
            rebuildWeightList(servers);
        }
        if (expanded.isEmpty()) return null;
        int index = counter.getAndIncrement() % expanded.size();
        if (counter.get() > 1_000_000) counter.set(0);
        return expanded.get(index);
    }

    @Override
    public String name() { return "Weighted Round Robin"; }
}
