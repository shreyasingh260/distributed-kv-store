package com.shreya.kvstore.store;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * CONCEPT: ReentrantReadWriteLock
 * --------------------------------
 * Problem: Multiple threads hitting GET/PUT at same time = data corruption.
 * Solution: ReadWriteLock allows:
 *   - Multiple threads to READ simultaneously (no conflict)
 *   - Only ONE thread to WRITE at a time (blocks all readers too)
 *
 * This is exactly what Google means by "thread-safe concurrent data access."
 */
public class DistributedKeyValueStore {

    // Each virtual node holds its own data partition + its own lock
    private final Map<Integer, Map<String, String>> partitions;
    private final Map<Integer, ReentrantReadWriteLock> locks;

    // Consistent hashing: sorted ring of virtual node positions
    private final TreeMap<Integer, Integer> hashRing;

    private final int numberOfNodes;
    private final int virtualNodesPerServer;

    public DistributedKeyValueStore(int numberOfNodes, int virtualNodesPerServer) {
        this.numberOfNodes = numberOfNodes;
        this.virtualNodesPerServer = virtualNodesPerServer;
        this.partitions = new ConcurrentHashMap<>();
        this.locks = new ConcurrentHashMap<>();
        this.hashRing = new TreeMap<>();

        initializeHashRing();
    }

    /**
     * CONCEPT: Consistent Hashing
     * ----------------------------
     * Instead of key % N (breaks when you add/remove nodes),
     * we place nodes on a circular ring using hash positions.
     * Each key maps to the nearest node clockwise on the ring.
     *
     * Why Google cares: Adding a new server only remaps ~1/N keys
     * instead of rehashing everything. Critical for large-scale systems.
     */
    private void initializeHashRing() {
        for (int node = 0; node < numberOfNodes; node++) {
            partitions.put(node, new ConcurrentHashMap<>());
            locks.put(node, new ReentrantReadWriteLock());

            // Each physical node gets multiple virtual positions on the ring
            // More virtual nodes = more even distribution
            for (int v = 0; v < virtualNodesPerServer; v++) {
                String virtualNodeKey = "node-" + node + "-virtual-" + v;
                int hashPosition = Math.abs(virtualNodeKey.hashCode()) % 360000;
                hashRing.put(hashPosition, node);
            }
        }
        System.out.println("[KVStore] Initialized " + numberOfNodes + " nodes with "
                + virtualNodesPerServer + " virtual nodes each on hash ring.");
    }

    /**
     * Maps a key to its responsible node using consistent hashing.
     * Finds the next clockwise node on the ring.
     */
    private int getResponsibleNode(String key) {
        int keyHash = Math.abs(key.hashCode()) % 360000;
        Map.Entry<Integer, Integer> entry = hashRing.ceilingEntry(keyHash);
        if (entry == null) {
            // Wrap around the ring
            entry = hashRing.firstEntry();
        }
        return entry.getValue();
    }

    /**
     * PUT: Write a key-value pair.
     * Uses WRITE lock — exclusive, blocks all other readers/writers.
     */
    public String put(String key, String value) {
        int node = getResponsibleNode(key);
        ReentrantReadWriteLock.WriteLock writeLock = locks.get(node).writeLock();

        writeLock.lock(); // 🔒 Acquire write lock
        try {
            partitions.get(node).put(key, value);
            System.out.println("[Node-" + node + "] PUT " + key + " = " + value);
            return "OK stored on Node-" + node;
        } finally {
            writeLock.unlock(); // 🔓 Always release — even if exception thrown
        }
    }

    /**
     * GET: Read a value by key.
     * Uses READ lock — shared, multiple threads can read simultaneously.
     */
    public String get(String key) {
        int node = getResponsibleNode(key);
        ReentrantReadWriteLock.ReadLock readLock = locks.get(node).readLock();

        readLock.lock(); // 🔒 Acquire read lock (shared)
        try {
            String value = partitions.get(node).get(key);
            System.out.println("[Node-" + node + "] GET " + key + " = " + value);
            return value != null ? value : "ERROR key_not_found";
        } finally {
            readLock.unlock(); // 🔓 Always release
        }
    }

    /**
     * DELETE: Remove a key.
     * Uses WRITE lock — exclusive.
     */
    public String delete(String key) {
        int node = getResponsibleNode(key);
        ReentrantReadWriteLock.WriteLock writeLock = locks.get(node).writeLock();

        writeLock.lock();
        try {
            String removed = partitions.get(node).remove(key);
            System.out.println("[Node-" + node + "] DELETE " + key);
            return removed != null ? "OK deleted" : "ERROR key_not_found";
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * STATS: Show how many keys each node holds.
     * Useful to verify consistent hashing is distributing evenly.
     */
    public String stats() {
        StringBuilder sb = new StringBuilder("=== Node Distribution ===\n");
        int total = 0;
        for (int i = 0; i < numberOfNodes; i++) {
            int count = partitions.get(i).size();
            total += count;
            sb.append("Node-").append(i).append(": ").append(count).append(" keys\n");
        }
        sb.append("Total keys: ").append(total);
        return sb.toString();
    }
}
