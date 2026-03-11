package com.scaleflow.balancer;

import com.scaleflow.server.BackendServer;
import com.scaleflow.server.ServerPool;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.*;
import java.util.logging.Logger;

/**
 * Periodically pings all registered backends.
 * Marks them healthy or unhealthy based on TCP reachability.
 * Runs as a daemon thread — does NOT block the main loop.
 */
public class HealthCheckScheduler {

    private static final Logger LOG = Logger.getLogger(HealthCheckScheduler.class.getName());

    private static final int CHECK_INTERVAL_SECONDS = 5;
    private static final int CONNECT_TIMEOUT_MS     = 2000;

    private final ServerPool serverPool;
    private final ScheduledExecutorService scheduler;

    public HealthCheckScheduler(ServerPool serverPool) {
        this.serverPool = serverPool;
        this.scheduler  = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r);
            t.setName("HealthCheck-Daemon");
            t.setDaemon(true);
            return t;
        });
    }

    public void start() {
        scheduler.scheduleAtFixedRate(this::runChecks, 0, CHECK_INTERVAL_SECONDS, TimeUnit.SECONDS);
        LOG.info("[HEALTH] Checker started — interval: " + CHECK_INTERVAL_SECONDS + "s");
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    private void runChecks() {
        for (BackendServer server : serverPool.getAllServers()) {
            boolean alive = ping(server.getHost(), server.getPort());
            boolean wasHealthy = server.isHealthy();

            if (alive && !wasHealthy) {
                server.markHealthy();
                LOG.info("[HEALTH] ✅  " + server.getName() + " is back ONLINE");
            } else if (!alive && wasHealthy) {
                server.markUnhealthy();
                LOG.warning("[HEALTH] ❌  " + server.getName() + " went OFFLINE");
            }
        }
    }

    private boolean ping(String host, int port) {
        try (Socket s = new Socket()) {
            s.connect(new java.net.InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            // Send PING, expect PONG
            PrintWriter out = new PrintWriter(s.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
            out.println("HEALTH_CHECK");
            String response = in.readLine();
            return "PONG".equals(response);
        } catch (IOException e) {
            return false;
        }
    }
}
