package com.scaleflow.balancer;

import com.scaleflow.algorithm.Algorithm;
import com.scaleflow.monitor.MetricsCollector;
import com.scaleflow.server.BackendServer;
import com.scaleflow.server.ServerPool;

import java.io.*;
import java.net.Socket;
import java.util.logging.Logger;

/**
 * Handles a single client connection.
 * Picks a backend via the algorithm, forwards the request, streams the response back.
 */
public class RequestHandler implements Runnable {

    private static final Logger LOG = Logger.getLogger(RequestHandler.class.getName());

    private final Socket clientSocket;
    private final long requestId;
    private final ServerPool serverPool;
    private final Algorithm algorithm;
    private final MetricsCollector metrics;

    public RequestHandler(Socket clientSocket, long requestId,
                          ServerPool serverPool, Algorithm algorithm,
                          MetricsCollector metrics) {
        this.clientSocket = clientSocket;
        this.requestId    = requestId;
        this.serverPool   = serverPool;
        this.algorithm    = algorithm;
        this.metrics      = metrics;
    }

    @Override
    public void run() {
        long startTime = System.currentTimeMillis();
        BackendServer selected = null;

        try (clientSocket) {
            // Read request from client
            BufferedReader clientIn  = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter    clientOut = new PrintWriter(new OutputStreamWriter(clientSocket.getOutputStream()), true);

            String requestLine = clientIn.readLine();
            if (requestLine == null || requestLine.isBlank()) return;

            // Select backend server using the active algorithm
            selected = algorithm.selectServer(serverPool.getHealthyServers());
            if (selected == null) {
                clientOut.println("HTTP/1.1 503 Service Unavailable");
                clientOut.println("Content-Type: text/plain");
                clientOut.println();
                clientOut.println("ScaleFlow: No healthy backend servers available.");
                metrics.recordFailure();
                LOG.warning("[REQ#" + requestId + "] 503 — no healthy servers");
                return;
            }

            selected.incrementConnections();

            LOG.info(String.format("[REQ#%d] %-10s → %s", requestId, clientSocket.getInetAddress().getHostAddress(), selected.getName()));

            // Forward request to selected backend
            try (Socket backendSocket = new Socket(selected.getHost(), selected.getPort())) {
                backendSocket.setSoTimeout(5000);

                PrintWriter    backendOut = new PrintWriter(new OutputStreamWriter(backendSocket.getOutputStream()), true);
                BufferedReader backendIn  = new BufferedReader(new InputStreamReader(backendSocket.getInputStream()));

                // Forward original request line + routing metadata
                backendOut.println(requestLine);
                backendOut.println("X-Request-Id: " + requestId);
                backendOut.println("X-Forwarded-By: ScaleFlow");
                backendOut.println();

                // Stream response back to client
                StringBuilder responseBuilder = new StringBuilder();
                String line;
                while ((line = backendIn.readLine()) != null) {
                    clientOut.println(line);
                    responseBuilder.append(line).append("\n");
                }

                long latency = System.currentTimeMillis() - startTime;
                metrics.recordSuccess(selected.getName(), latency);
                selected.recordLatency(latency);
                LOG.info(String.format("[REQ#%d] ✓ Done via %s in %dms", requestId, selected.getName(), latency));

            } catch (IOException backendEx) {
                // Backend unreachable — mark unhealthy
                selected.markUnhealthy();
                clientOut.println("HTTP/1.1 502 Bad Gateway");
                clientOut.println();
                clientOut.println("ScaleFlow: Backend " + selected.getName() + " unreachable.");
                metrics.recordFailure();
                LOG.warning("[REQ#" + requestId + "] 502 — backend " + selected.getName() + " failed: " + backendEx.getMessage());
            } finally {
                if (selected != null) selected.decrementConnections();
            }

        } catch (IOException e) {
            metrics.recordFailure();
            LOG.warning("[REQ#" + requestId + "] Client error: " + e.getMessage());
        }
    }
}
