package com.scaleflow.monitor;

import com.scaleflow.balancer.LoadBalancer;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Lightweight HTTP server that serves metrics JSON for the dashboard.
 * Runs on port 8081.
 *
 * Endpoints:
 *   GET /api/metrics  — returns full JSON metrics snapshot
 *   GET /api/health   — simple liveness probe
 */
public class DashboardApiServer implements Runnable {

    private static final Logger LOG = Logger.getLogger(DashboardApiServer.class.getName());
    private static final int API_PORT = 8081;

    private final LoadBalancer lb;

    public DashboardApiServer(LoadBalancer lb) {
        this.lb = lb;
    }

    @Override
    public void run() {
        try (ServerSocket ss = new ServerSocket(API_PORT)) {
            ss.setReuseAddress(true);
            LOG.info("[API] Dashboard API running on http://localhost:" + API_PORT);

            var pool = Executors.newFixedThreadPool(5);
            while (true) {
                Socket client = ss.accept();
                pool.submit(() -> handleRequest(client));
            }
        } catch (IOException e) {
            LOG.warning("[API] Server error: " + e.getMessage());
        }
    }

    private void handleRequest(Socket client) {
        try (client;
             BufferedReader in  = new BufferedReader(new InputStreamReader(client.getInputStream()));
             PrintWriter    out = new PrintWriter(new OutputStreamWriter(client.getOutputStream()), true)) {

            String requestLine = in.readLine();
            if (requestLine == null) return;

            // Read and discard remaining headers
            String line;
            while ((line = in.readLine()) != null && !line.isBlank()) { /* drain */ }

            String path = extractPath(requestLine);
            String body;
            String contentType = "application/json";

            switch (path) {
                case "/api/metrics" -> body = lb.getMetrics().toJson(
                        lb.getAlgorithm().name(),
                        lb.getServerPool().toJson()
                );
                case "/api/health"  -> body = "{\"status\":\"UP\",\"requests\":" + lb.getTotalRequests() + "}";
                default             -> { body = "{\"error\":\"Not found\"}"; }
            }

            // CORS headers so the HTML dashboard can call from file://
            out.println("HTTP/1.1 200 OK");
            out.println("Content-Type: " + contentType);
            out.println("Access-Control-Allow-Origin: *");
            out.println("Access-Control-Allow-Methods: GET, OPTIONS");
            out.println("Connection: close");
            out.println("Content-Length: " + body.getBytes().length);
            out.println();
            out.print(body);
            out.flush();

        } catch (IOException e) {
            LOG.fine("[API] Request error: " + e.getMessage());
        }
    }

    private String extractPath(String requestLine) {
        // "GET /api/metrics HTTP/1.1"
        String[] parts = requestLine.split(" ");
        return parts.length >= 2 ? parts[1] : "/";
    }
}
