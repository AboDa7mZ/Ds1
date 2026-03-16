import java.io.*;
import java.net.*;
import java.util.Scanner;

/**
 * Game client - connects to the trivia server and handles user I/O.
 * Runs two threads: one for reading server messages, one for reading user input.
 */
public class GameClient {
    private static volatile boolean running = true;

    public static void main(String[] args) {
        String host = "localhost";
        int port = 5000;

        // Allow command-line override
        if (args.length >= 1) host = args[0];
        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.out.println("Invalid port number, using default 5000.");
            }
        }

        System.out.println("Connecting to trivia server at " + host + ":" + port + "...");

        try (Socket socket = new Socket(host, port)) {
            System.out.println("Connected!\n");

            BufferedReader serverIn = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter serverOut = new PrintWriter(socket.getOutputStream(), true);
            Scanner userInput = new Scanner(System.in);

            // Thread to read and display server messages
            Thread readerThread = new Thread(() -> {
                try {
                    String line;
                    while (running && (line = serverIn.readLine()) != null) {
                        System.out.println(line);
                    }
                } catch (IOException e) {
                    if (running) {
                        System.out.println("\n[Client] Disconnected from server.");
                    }
                } finally {
                    running = false;
                }
            });
            readerThread.setDaemon(true);
            readerThread.start();

            // Main thread reads user input and sends to server
            try {
                while (running) {
                    if (userInput.hasNextLine()) {
                        String input = userInput.nextLine();
                        if (!running) break;
                        serverOut.println(input);

                        // If user types quit command
                        if (input.trim().equals("-")) {
                            // Give server a moment to respond
                            Thread.sleep(500);
                        }
                    } else {
                        break;
                    }
                }
            } catch (Exception e) {
                if (running) {
                    System.out.println("[Client] Error: " + e.getMessage());
                }
            }

            running = false;
            System.out.println("[Client] Goodbye!");

        } catch (ConnectException e) {
            System.out.println("[Client] Could not connect to server. Make sure the server is running.");
            System.out.println("[Client] Details: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("[Client] Connection error: " + e.getMessage());
        }
    }
}
