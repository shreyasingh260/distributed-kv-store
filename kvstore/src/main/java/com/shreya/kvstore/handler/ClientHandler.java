package com.shreya.kvstore.handler;

import com.shreya.kvstore.store.DistributedKeyValueStore;

import java.io.*;
import java.net.Socket;

/**
 * CONCEPT: One Thread Per Client (Thread-per-connection model)
 * -------------------------------------------------------------
 * Each time a client connects, the server spawns a new ClientHandler thread.
 * This ClientHandler runs independently — reading commands and sending responses.
 *
 * Implements Runnable so it can be submitted to ExecutorService (thread pool).
 *
 * Protocol (simple text-based):
 *   Client sends:  PUT key value
 *   Client sends:  GET key
 *   Client sends:  DELETE key
 *   Client sends:  STATS
 *   Client sends:  EXIT
 *   Server replies: one line response
 */
public class ClientHandler implements Runnable {

    private final Socket clientSocket;
    private final DistributedKeyValueStore store;
    private final int clientId;

    public ClientHandler(Socket clientSocket, DistributedKeyValueStore store, int clientId) {
        this.clientSocket = clientSocket;
        this.store = store;
        this.clientId = clientId;
    }

    @Override
    public void run() {
        System.out.println("[Server] Client-" + clientId + " connected from "
                + clientSocket.getInetAddress());

        // try-with-resources: auto-closes streams when done
        try (
            BufferedReader in = new BufferedReader(
                new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(clientSocket.getOutputStream()), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                String response = processCommand(line.trim());
                out.println(response); // sends response back to client

                if (line.trim().equalsIgnoreCase("EXIT")) break;
            }

        } catch (IOException e) {
            System.out.println("[Server] Client-" + clientId + " disconnected: " + e.getMessage());
        } finally {
            try { clientSocket.close(); } catch (IOException ignored) {}
            System.out.println("[Server] Client-" + clientId + " session ended.");
        }
    }

    /**
     * Parses the raw command string and delegates to the store.
     *
     * Supported commands:
     *   PUT <key> <value>   → stores value
     *   GET <key>           → retrieves value
     *   DELETE <key>        → removes key
     *   STATS               → shows node distribution
     *   EXIT                → closes connection
     */
    private String processCommand(String command) {
        if (command == null || command.isEmpty()) return "ERROR empty_command";

        // Split into parts: ["PUT", "username", "shreya"]
        String[] parts = command.split("\\s+", 3);
        String operation = parts[0].toUpperCase();

        return switch (operation) {
            case "PUT" -> {
                if (parts.length < 3) yield "ERROR usage: PUT <key> <value>";
                yield store.put(parts[1], parts[2]);
            }
            case "GET" -> {
                if (parts.length < 2) yield "ERROR usage: GET <key>";
                yield store.get(parts[1]);
            }
            case "DELETE" -> {
                if (parts.length < 2) yield "ERROR usage: DELETE <key>";
                yield store.delete(parts[1]);
            }
            case "STATS" -> store.stats();
            case "EXIT"  -> "BYE";
            default      -> "ERROR unknown_command: " + operation;
        };
    }
}
