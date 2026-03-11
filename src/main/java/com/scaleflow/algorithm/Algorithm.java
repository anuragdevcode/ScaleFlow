package com.scaleflow.algorithm;

import com.scaleflow.server.BackendServer;
import java.util.List;

/**
 * Strategy interface for load-balancing algorithms.
 * All algorithms implement this — easy to swap at runtime.
 */
public interface Algorithm {
    /**
     * Select one server from the list of healthy servers.
     * @param servers live, healthy backend servers
     * @return chosen server, or null if list is empty
     */
    BackendServer selectServer(List<BackendServer> servers);

    /** Human-readable name shown in logs and dashboard. */
    String name();
}
