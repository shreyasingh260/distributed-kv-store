package com.shreya.kvstore.server;

import java.io.*;
import java.net.Socket;
import java.util.Scanner;

/**
 * Simple TCP client to interact with the KV Store server.
 * Run this AFTER starting KVServer.
 *
 * Usage in terminal:
 *   PUT name Shreya
 *   GET name
 *   DELETE name
 *   STATS
 *   EXIT
 */
public class KVClient {

    private static final String HOST = "localhost";
    private static final int PORT = 8080;

    public static void main(String[] args) {
        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║       KV Store Client — Connected        ║");
        System.out.println("║  Commands: PUT <k> <v> | GET <k>         ║");
        System.out.println("║            DELETE <k> | STATS | EXIT     ║");
        System.out.println("╚══════════════════════════════════════════╝\n");

        try (
            Socket socket = new Socket(HOST, PORT);
            BufferedReader serverIn = new BufferedReader(
                new InputStreamReader(socket.getInputStream()));
            PrintWriter serverOut = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()), true);
            Scanner userInput = new Scanner(System.in)
        ) {
            System.out.println("[Client] Connected to server at " + HOST + ":" + PORT);

            while (true) {
                System.out.print("\n> ");
                String command = userInput.nextLine().trim();

                if (command.isEmpty()) continue;

                serverOut.println(command);         // send to server
                String response = serverIn.readLine(); // wait for response
                System.out.println("← " + response);

                if (command.equalsIgnoreCase("EXIT")) break;
            }

        } catch (IOException e) {
            System.err.println("[Client] Connection error: " + e.getMessage());
            System.err.println("[Client] Is the server running on port " + PORT + "?");
        }
    }
}
