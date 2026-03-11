package com.scaleflow.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe pool of BackendServer instances.
 * CopyOnWriteArrayList allows lock-free reads (common) with
 * slightly heavier writes (adding/removing servers — rare).
 */
public class ServerPool {

    // CopyOnWriteArrayList: safe for concurrent reads without synchronized blocks
    private final CopyOnWriteArrayList<BackendServer> servers = new CopyOnWriteArrayList<>();

    public void addServer(BackendServer server) {
        servers.addIfAbsent(server);
    }

    public void removeServer(BackendServer server) {
        servers.remove(server);
    }

    /** Returns ALL servers (healthy + unhealthy). Used by health checker. */
    public List<BackendServer> getAllServers() {
        return Collections.unmodifiableList(servers);
    }

    /**
     * Returns only HEALTHY servers. Used by routing algorithms.
     * Creates a snapshot — algorithms work on stable list without locking.
     */
    public List<BackendServer> getHealthyServers() {
        List<BackendServer> healthy = new ArrayList<>();
        for (BackendServer s : servers) {
            if (s.isHealthy()) healthy.add(s);
        }
        return healthy;
    }

    public int size()           { return servers.size(); }
    public int healthyCount()   { return getHealthyServers().size(); }

    /** Builds JSON array of all servers for the dashboard. */
    public String toJson() {
        StringBuilder sb = new StringBuilder("[");
        List<BackendServer> all = getAllServers();
        for (int i = 0; i < all.size(); i++) {
            sb.append(all.get(i).toJson());
            if (i < all.size() - 1) sb.append(",");
        }
        sb.append("]");
        return sb.toString();
    }
}
