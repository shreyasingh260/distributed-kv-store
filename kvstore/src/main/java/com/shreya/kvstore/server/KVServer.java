package com.shreya.kvstore.server;

import com.shreya.kvstore.handler.ClientHandler;
import com.shreya.kvstore.store.DistributedKeyValueStore;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * CONCEPT: ExecutorService (Thread Pool)
 * ----------------------------------------
 * Problem: Creating a new Thread() for every client is expensive.
 *   - Thread creation = ~1MB memory + OS overhead
 *   - 500 clients = 500 threads = server crash
 *
 * Solution: Thread Pool via ExecutorService
 *   - Pre-create a fixed pool of N threads
 *   - When a client connects, assign it to an available thread
 *   - When done, thread returns to pool (not destroyed)
 *
 * newFixedThreadPool(50) = max 50 concurrent clients handled at any time.
 * Additional connections WAIT in queue until a thread is free.
 *
 * This is the industry-standard pattern for TCP servers at scale.
 */
public class KVServer {

    private static final int PORT = 8080;
    private static final int THREAD_POOL_SIZE = 50;  // max concurrent clients
    private static final int NUM_NODES = 3;           // simulated distributed nodes
    private static final int VIRTUAL_NODES = 10;      // virtual nodes per server

    public static void main(String[] args) {
        // Initialize the distributed store
        DistributedKeyValueStore store = new DistributedKeyValueStore(NUM_NODES, VIRTUAL_NODES);

        // Create thread pool — ExecutorService manages lifecycle of threads
        ExecutorService threadPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);

        // AtomicInteger: thread-safe counter (no lock needed for simple increment)
        AtomicInteger clientCounter = new AtomicInteger(0);

        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║   Distributed KV Store — Shreya Singh   ║");
        System.out.println("╠══════════════════════════════════════════╣");
        System.out.println("║  Port        : " + PORT + "                       ║");
        System.out.println("║  Max Clients : " + THREAD_POOL_SIZE + "                        ║");
        System.out.println("║  Nodes       : " + NUM_NODES + "                         ║");
        System.out.println("║  Virtual/Node: " + VIRTUAL_NODES + "                        ║");
        System.out.println("╚══════════════════════════════════════════╝");
        System.out.println("[Server] Waiting for connections on port " + PORT + "...\n");

        // Add shutdown hook — gracefully shut down thread pool on Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n[Server] Shutting down gracefully...");
            threadPool.shutdown();
            System.out.println("[Server] Thread pool shut down. Bye!");
        }));

        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            while (true) {
                // Blocks here until a client connects
                Socket clientSocket = serverSocket.accept();

                int clientId = clientCounter.incrementAndGet();

                // Hand off to thread pool — non-blocking, server immediately
                // loops back to accept() to handle next client
                threadPool.submit(new ClientHandler(clientSocket, store, clientId));

                System.out.println("[Server] Accepted Client-" + clientId
                        + " | Active threads: " + clientCounter.get());
            }
        } catch (IOException e) {
            System.err.println("[Server] Fatal error: " + e.getMessage());
            threadPool.shutdown();
        }
    }
}
