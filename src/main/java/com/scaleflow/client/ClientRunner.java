package com.scaleflow.client;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.logging.*;

/**
 * Simulated Load Test Client.
 * Fires configurable numbers of concurrent requests at the Load Balancer.
 *
 * Usage: java ClientRunner [numRequests] [concurrency]
 * Default: 30 requests, 10 concurrent threads
 */
public class ClientRunner {

    private static final Logger LOG = Logger.getLogger(ClientRunner.class.getName());

    private static final String LB_HOST = "localhost";
    private static final int    LB_PORT = 8080;

    public static void main(String[] args) throws InterruptedException {
        int totalRequests = args.length >= 1 ? Integer.parseInt(args[0]) : 30;
        int concurrency   = args.length >= 2 ? Integer.parseInt(args[1]) : 10;

        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║     ScaleFlow — Load Test Client         ║");
        System.out.printf ("║  Requests : %-28d║%n", totalRequests);
        System.out.printf ("║  Threads  : %-28d║%n", concurrency);
        System.out.println("╚══════════════════════════════════════════╝");

        AtomicInteger success  = new AtomicInteger(0);
        AtomicInteger failures = new AtomicInteger(0);
        AtomicLong    totalMs  = new AtomicLong(0);

        ExecutorService pool = Executors.newFixedThreadPool(concurrency);
        CountDownLatch  latch = new CountDownLatch(totalRequests);
        long testStart = System.currentTimeMillis();

        for (int i = 1; i <= totalRequests; i++) {
            final int reqNum = i;
            pool.submit(() -> {
                long start = System.currentTimeMillis();
                try (Socket s = new Socket(LB_HOST, LB_PORT)) {
                    s.setSoTimeout(8000);
                    PrintWriter out = new PrintWriter(s.getOutputStream(), true);
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));

                    // Send HTTP-like GET request
                    out.println("GET /resource/" + reqNum + " HTTP/1.1");
                    out.println("Host: scaleflow-lb");
                    out.println("X-Client-ReqNum: " + reqNum);
                    out.println();

                    // Read response
                    StringBuilder resp = new StringBuilder();
                    String line;
                    while ((line = in.readLine()) != null) {
                        resp.append(line).append("\n");
                    }

                    long latency = System.currentTimeMillis() - start;
                    totalMs.addAndGet(latency);
                    success.incrementAndGet();

                    // Print the meaningful line (last non-empty)
                    String[] lines = resp.toString().split("\n");
                    String body = "";
                    for (String l : lines) if (!l.isBlank()) body = l;
                    System.out.printf("[REQ %3d] ✓ %dms | %s%n", reqNum, latency, body.trim());

                } catch (IOException e) {
                    failures.incrementAndGet();
                    System.out.printf("[REQ %3d] ✗ FAILED: %s%n", reqNum, e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        pool.shutdown();

        long elapsed = System.currentTimeMillis() - testStart;
        int total = success.get() + failures.get();

        System.out.println("\n╔══════════════════════ RESULTS ════════════════════════╗");
        System.out.printf ("║  Total Requests : %-35d║%n", total);
        System.out.printf ("║  Successes      : %-35d║%n", success.get());
        System.out.printf ("║  Failures       : %-35d║%n", failures.get());
        System.out.printf ("║  Total Time     : %-33dms ║%n", elapsed);
        System.out.printf ("║  Avg Latency    : %-33dms ║%n",
            total == 0 ? 0 : totalMs.get() / total);
        System.out.printf ("║  Throughput     : %-28.1f req/s ║%n",
            elapsed == 0 ? 0 : (total * 1000.0 / elapsed));
        System.out.println("╚═══════════════════════════════════════════════════════╝");
    }
}
