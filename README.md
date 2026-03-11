# ScaleFlow - High Performance Traffic Distribution Engine

[![Java](https://img.shields.io/badge/Java-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](#)
[![Networking](https://img.shields.io/badge/Sockets-java.net-blue?style=for-the-badge)](#)
[![Concurrency](https://img.shields.io/badge/Multithreading-java.util.concurrent-success?style=for-the-badge)](#)

## 📌 Overview
In modern computing, high-traffic websites and applications rely heavily on distributed systems to maintain uptime and speed. A single server cannot handle thousands of concurrent requests without crashing or slowing down significantly. 

ScaleFlow is a custom-built Load Balancer developed entirely from scratch in Java. The purpose of this project is to explore the core mechanics of distributed computing and network management, demonstrating how enterprise-level systems distribute traffic efficiently, manage server health, and prevent system failure under load.

## 🚀 Core Features
* **Algorithm-Based Routing:** Implements specific load balancing algorithms, prioritizing Round Robin for even distribution across the server pool.
* **High Concurrency:** The system is inherently multithreaded to handle concurrent requests without blocking, utilizing `ExecutorService` to manage multiple client connections simultaneously.
* **Active Health Checking:** Incorporates a health check system for active server validation. If a backend server fails or drops offline, the engine detects it and instantly halts traffic routing to that node.
* **Optimized Data Structures:** Built using robust data structures including a FIFO Queue for request management, a Min Heap for least-load server selection, and Hash Tables for quick server lookup and request mapping.

## 🏗️ System Architecture
The architecture is designed as a three-tier system utilizing `java.net.Socket`, `java.net.ServerSocket`, and `java.util.concurrent`:

1. **The Clients:** Independent processes that generate and send HTTP-like requests to simulate traffic.
2. **The Load Balancer (The Core):** A multi-threaded central server listening on a primary port. It maintains a registry of available backend servers and applies the routing algorithm to dispatch incoming requests.
3. **The Backend Servers:** Worker threads simulating backend infrastructure. They receive forwarded requests, simulate database or processing workloads, and return responses back through the network.

## ⚙️ Assumptions & Constraints
* **Homogeneous Backend Environment:** All backend servers in the cluster are assumed to have identical processing power and resources.
* **Stateless Requests:** Client requests are stateless (e.g., standard RESTful HTTP GET requests) without session stickiness.
* **Single Point of Entry:** The Load Balancer acts as the exclusive entry point for all traffic; clients cannot bypass it to hit backend servers directly.
* **Reliable Local Network:** Built and tested within a stable local environment to isolate and validate the load balancing logic over network troubleshooting.

## Project Structure

```
scaleflow/
├── src/main/java/com/scaleflow/
│   ├── balancer/
│   │   ├── LoadBalancer.java          ← Core LB — listens on :8080
│   │   ├── RequestHandler.java        ← Per-request thread — forwards traffic
│   │   └── HealthCheckScheduler.java  ← Pings backends every 5s
│   ├── algorithm/
│   │   ├── Algorithm.java             ← Strategy interface
│   │   ├── RoundRobinAlgorithm.java   ← Even distribution (default)
│   │   ├── LeastConnectionsAlgorithm.java ← Min active connections
│   │   └── WeightedRoundRobinAlgorithm.java ← Weight-proportional
│   ├── server/
│   │   ├── BackendServer.java         ← Server model (health, metrics)
│   │   ├── ServerPool.java            ← Thread-safe CopyOnWriteArrayList
│   │   └── BackendServerRunner.java   ← Simulated worker servers
│   ├── client/
│   │   └── ClientRunner.java          ← Load test client
│   └── monitor/
│       ├── MetricsCollector.java      ← Request tracking, histograms
│       └── DashboardApiServer.java    ← HTTP API on :8081
├── dashboard/
│   └── index.html                     ← Live real-time dashboard
├── build.sh                           ← Compile + run script
└── README.md
```

---

## Quick Start (3 Terminal Windows)

### Terminal 1 — Start Backend Servers
```bash
chmod +x build.sh
./build.sh backends
```
Starts 3 simulated backend servers on ports **9001, 9002, 9003**.
Each server simulates 50–300ms processing time.

### Terminal 2 — Start Load Balancer
```bash
./build.sh lb
```
- Load Balancer on **port 8080**
- Dashboard API on **port 8081**
- Health checks run every **5 seconds**

### Terminal 3 — Fire Test Requests
```bash
./build.sh client            # 30 requests, 10 concurrent
./build.sh client 100 20     # 100 requests, 20 concurrent
```

### Dashboard
Open `dashboard/index.html` in your browser. It polls the API every 2 seconds.

---

## Architecture

```
┌─────────────────────┐
│   CLIENT REQUESTS   │  (ClientRunner.java — concurrent threads)
└────────┬────────────┘
         │ TCP :8080
         ▼
┌─────────────────────────────────────────────────────┐
│            LOAD BALANCER  (port 8080)               │
│                                                     │
│  ┌──────────────┐  ┌────────────────────────────┐  │
│  │  Algorithm   │  │   HealthCheckScheduler     │  │
│  │  • RoundRobin│  │   Pings every 5s via TCP   │  │
│  │  • LeastConn │  │   Marks UP / DOWN          │  │
│  │  • Weighted  │  └────────────────────────────┘  │
│  └──────┬───────┘                                   │
│         │  ExecutorService (50 threads)             │
│         ▼                                           │
│  ┌──────────────────────────────────────────────┐  │
│  │         RequestHandler (per-request)         │  │
│  │  1. Select server via algorithm              │  │
│  │  2. Open TCP connection to backend           │  │
│  │  3. Forward request + headers                │  │
│  │  4. Stream response back to client           │  │
│  │  5. Record latency in MetricsCollector       │  │
│  └──────────────────────────────────────────────┘  │
└──────────┬───────────────────────────────┬─────────┘
           │                               │
    ┌──────┴───────┐  ┌───────────────┐  ┌┴──────────────┐
    │   Server-1   │  │   Server-2    │  │   Server-3    │
    │   :9001      │  │   :9002       │  │   :9003       │
    └──────────────┘  └───────────────┘  └───────────────┘
           │
    Dashboard API (:8081) → dashboard/index.html
```

---

## Algorithms

| Algorithm | Best For | Key Property |
|---|---|---|
| **Round Robin** | Uniform workloads, identical servers | Each server gets exactly 1/N of traffic |
| **Least Connections** | Variable request duration | Always picks server with min active conns |
| **Weighted Round Robin** | Different server capacities | Weight=3 gets 3× more traffic than weight=1 |

---

## Key Concepts Implemented

| Concept | Implementation |
|---|---|
| Socket Programming | `java.net.Socket`, `ServerSocket` |
| Multithreading | `ExecutorService` with fixed thread pool (50 threads) |
| Thread Safety | `AtomicInteger`, `AtomicLong`, `CopyOnWriteArrayList` |
| Design Pattern | Strategy Pattern for swappable algorithms |
| Health Checking | `ScheduledExecutorService` — TCP ping every 5s |
| Metrics | Per-server counters, latency histogram, request log |

---

## Health Check Protocol
The load balancer sends `HEALTH_CHECK\n` to each backend.
A healthy backend replies `PONG\n` within 2 seconds.
On failure: server is marked `unhealthy` and removed from routing.
On recovery: server is marked `healthy` and re-added to pool.

---