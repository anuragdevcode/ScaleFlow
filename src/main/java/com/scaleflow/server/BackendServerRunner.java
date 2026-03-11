package com.scaleflow.server;

import java.io.*;
import java.net.*;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.*;

/**
 * Starts multiple simulated backend servers.
 * Each server:
 *   - Responds to HEALTH_CHECK with "PONG"
 *   - Processes regular requests with a simulated delay (mimics DB/CPU work)
 *   - Returns a response with its own name and a timestamp
 *
 * Run this class FIRST, then start LoadBalancer.
 */
public class BackendServerRunner {

    private static final Logger LOG = Logger.getLogger(BackendServerRunner.class.getName());

    public static void main(String[] args) throws InterruptedException {
        // Start 3 backend servers on ports 9001, 9002, 9003
        int[] ports = {9001, 9002, 9003};
        String[] names = {"Server-1", "Server-2", "Server-3"};

        for (int i = 0; i < ports.length; i++) {
            final int port = ports[i];
            final String name = names[i];
            Thread t = new Thread(() -> startServer(name, port));
            t.setName("Backend-" + name);
            t.setDaemon(false);
            t.start();
        }

        System.out.println("[BACKENDS] All 3 backend servers started on ports 9001, 9002, 9003");
        System.out.println("[BACKENDS] Press Ctrl+C to stop.");

        // Keep main thread alive
        Thread.currentThread().join();
    }

    private static void startServer(String name, int port) {
        ExecutorService pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        });

        try (ServerSocket ss = new ServerSocket(port)) {
            ss.setReuseAddress(true);
            LOG.info("[" + name + "] Listening on port " + port);

            while (true) {
                Socket client = ss.accept();
                pool.submit(() -> handleRequest(name, client));
            }
        } catch (IOException e) {
            LOG.severe("[" + name + "] Failed to start: " + e.getMessage());
        }
    }

    private static void handleRequest(String serverName, Socket client) {
        try (client;
             BufferedReader in  = new BufferedReader(new InputStreamReader(client.getInputStream()));
             PrintWriter    out = new PrintWriter(new OutputStreamWriter(client.getOutputStream()), true)) {

            String requestLine = in.readLine();
            if (requestLine == null) return;

            // Health check — respond immediately without delay
            if ("HEALTH_CHECK".equals(requestLine.trim())) {
                out.println("PONG");
                return;
            }

            // Simulate variable processing time (50ms – 300ms)
            Random rng = new Random();
            int delay = 50 + rng.nextInt(250);
            Thread.sleep(delay);

            // Build response
            String timestamp = new java.util.Date().toString();
            String requestId = "?";
            String line;
            // Read remaining headers for request ID
            while ((line = in.readLine()) != null && !line.isBlank()) {
                if (line.startsWith("X-Request-Id:")) {
                    requestId = line.split(":", 2)[1].trim();
                }
            }

            out.println("HTTP/1.1 200 OK");
            out.println("Server: ScaleFlow/" + serverName);
            out.println("Content-Type: text/plain");
            out.println();
            out.println("OK | Handled by: " + serverName
                + " | ReqID: " + requestId
                + " | ProcessTime: " + delay + "ms"
                + " | Time: " + timestamp);

            LOG.info("[" + serverName + "] Served REQ#" + requestId + " in " + delay + "ms");

        } catch (IOException | InterruptedException e) {
            LOG.warning("[Backend] Error handling request: " + e.getMessage());
        }
    }
}
