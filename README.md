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
