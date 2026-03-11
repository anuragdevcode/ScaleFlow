package com.scaleflow.algorithm;

import com.scaleflow.server.BackendServer;
import java.util.List;

/**
 * Least Connections — always routes the next request to the server
 * currently handling the fewest active connections.
 *
 * Best for workloads with variable request processing times
 * (some requests take much longer than others).
 *
 * Uses a Min-Heap conceptually — implemented here as a linear scan
 * since server counts are typically small (< 100).
 */
public class LeastConnectionsAlgorithm implements Algorithm {

    @Override
    public BackendServer selectServer(List<BackendServer> servers) {
        if (servers == null || servers.isEmpty()) return null;

        BackendServer best = null;
        int minConnections = Integer.MAX_VALUE;

        for (BackendServer server : servers) {
            int conns = server.getActiveConnections();
            if (conns < minConnections) {
                minConnections = conns;
                best = server;
            }
        }
        return best;
    }

    @Override
    public String name() { return "Least Connections"; }
}
