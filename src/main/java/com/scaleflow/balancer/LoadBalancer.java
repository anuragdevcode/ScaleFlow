package com.scaleflow.balancer;

import com.scaleflow.algorithm.Algorithm;
import com.scaleflow.algorithm.RoundRobinAlgorithm;
import com.scaleflow.algorithm.LeastConnectionsAlgorithm;
import com.scaleflow.algorithm.WeightedRoundRobinAlgorithm;
import com.scaleflow.monitor.MetricsCollector;
import com.scaleflow.server.BackendServer;
import com.scaleflow.server.ServerPool;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.*;

/**
 * ScaleFlow — High Performance Traffic Distribution Engine
 * Core Load Balancer: listens on port 8080, forwards requests to backend servers.
 */
public class LoadBalancer {

    private static final Logger LOG = Logger.getLogger(LoadBalancer.class.getName());

    private final int port;
    private final ServerPool serverPool;
    private final MetricsCollector metrics;
    private final ExecutorService threadPool;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong totalRequests = new AtomicLong(0);
    private ServerSocket serverSocket;
    private Algorithm algorithm;

    public LoadBalancer(int port, Algorithm algorithm) {
        this.port = port;
        this.algorithm = algorithm;
        this.serverPool = new ServerPool();
        this.metrics = new MetricsCollector();
        // Fixed thread pool — handles up to 50 concurrent client connections
        this.threadPool = Executors.newFixedThreadPool(50, r -> {
            Thread t = new Thread(r);
            t.setName("LB-Worker-" + t.threadId());
            t.setDaemon(true);
            return t;
        });
    }

    /** Register a backend server into the pool. */
    public void addServer(BackendServer server) {
        serverPool.addServer(server);
        LOG.info("[POOL] Registered backend: " + server);
    }

    /** Switch algorithm at runtime (thread-safe). */
    public synchronized void setAlgorithm(Algorithm algorithm) {
        this.algorithm = algorithm;
        LOG.info("[CONFIG] Algorithm switched to: " + algorithm.name());
    }

    public Algorithm getAlgorithm() { return algorithm; }
    public ServerPool getServerPool() { return serverPool; }
    public MetricsCollector getMetrics() { return metrics; }
    public long getTotalRequests() { return totalRequests.get(); }
    public boolean isRunning() { return running.get(); }

    /** Start accepting connections. Blocks until stop() is called. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        serverSocket.setReuseAddress(true);
        running.set(true);
        LOG.info("╔══════════════════════════════════════════╗");
        LOG.info("║   ScaleFlow Load Balancer  — Port " + port + "   ║");
        LOG.info("║   Algorithm : " + algorithm.name());
        LOG.info("║   Servers   : " + serverPool.size());
        LOG.info("╚══════════════════════════════════════════╝");

        // Start health-check daemon
        HealthCheckScheduler healthCheck = new HealthCheckScheduler(serverPool);
        healthCheck.start();

        while (running.get()) {
            try {
                Socket clientSocket = serverSocket.accept();
                long reqId = totalRequests.incrementAndGet();
                // Dispatch to thread pool
                threadPool.submit(new RequestHandler(clientSocket, reqId, serverPool, algorithm, metrics));
            } catch (SocketException e) {
                if (running.get()) LOG.warning("[LB] Accept error: " + e.getMessage());
            }
        }
    }

    /** Gracefully stop the load balancer. */
    public void stop() {
        running.set(false);
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        threadPool.shutdown();
        try { threadPool.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
        LOG.info("[LB] Stopped. Total requests handled: " + totalRequests.get());
    }

    // ─────────────────────────────────────────────────────────
    // Main entry point
    // ─────────────────────────────────────────────────────────
    public static void main(String[] args) throws Exception {
        setupLogging();

        // Default: Round Robin
        Algorithm algo = new RoundRobinAlgorithm();

        LoadBalancer lb = new LoadBalancer(8080, algo);

        // Register 3 backend servers on ports 9001–9003
        lb.addServer(new BackendServer("Server-1", "localhost", 9001, 100));
        lb.addServer(new BackendServer("Server-2", "localhost", 9002, 100));
        lb.addServer(new BackendServer("Server-3", "localhost", 9003, 100));

        // Print a quick-start usage banner
        printBanner();

        // Start the dashboard API server (port 8081) as a daemon thread
        Thread apiThread = new Thread(new com.scaleflow.monitor.DashboardApiServer(lb));
        apiThread.setName("Dashboard-API");
        apiThread.setDaemon(true);
        apiThread.start();

        // Handle Ctrl+C gracefully
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            lb.stop();
            lb.getMetrics().printSummary();
        }));

        lb.start();
    }

    private static void setupLogging() {
        Logger root = Logger.getLogger("");
        root.setLevel(Level.INFO);
        for (Handler h : root.getHandlers()) root.removeHandler(h);
        ConsoleHandler ch = new ConsoleHandler();
        ch.setFormatter(new SimpleFormatter() {
            @Override public String format(LogRecord r) {
                return String.format("[%tT] [%-7s] %s%n",
                    new java.util.Date(r.getMillis()), r.getLevel(), r.getMessage());
            }
        });
        root.addHandler(ch);
    }

    private static void printBanner() {
        System.out.println();
        System.out.println("  ╔══════════════════════════════════════════════════╗");
        System.out.println("  ║          ScaleFlow — Load Balancer v1.0          ║");
        System.out.println("  ║  Team Fantastic 3  |  B.Tech CSE — JAVA T210     ║");
        System.out.println("  ╠══════════════════════════════════════════════════╣");
        System.out.println("  ║  Usage:                                          ║");
        System.out.println("  ║  1. Start backends:  BackendServerRunner         ║");
        System.out.println("  ║  2. Run clients:     ClientRunner                ║");
        System.out.println("  ║  3. Dashboard:       open dashboard/index.html   ║");
        System.out.println("  ╚══════════════════════════════════════════════════╝");
        System.out.println();
    }
}
