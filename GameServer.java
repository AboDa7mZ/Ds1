import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Main game server - listens for client connections and spawns handler threads.
 */
public class GameServer {
    private static final List<Player> onlinePlayers = Collections.synchronizedList(new ArrayList<>());
    private static GameConfig config;
    private static AuthManager authManager;
    private static QuestionBank questionBank;
    private static ScoreManager scoreManager;

    public static void main(String[] args) {
        System.out.println("╔══════════════════════════════════════╗");
        System.out.println("║   MULTIPLAYER TRIVIA GAME SERVER     ║");
        System.out.println("╚══════════════════════════════════════╝");
        System.out.println();

        // Determine data directory (same directory as the server class)
        String dataDir = ".";
        if (args.length > 0) {
            dataDir = args[0];
        }

        // Load configuration
        System.out.println("[Server] Loading configuration...");
        config = new GameConfig(dataDir + File.separator + "config.txt");

        // Load users
        System.out.println("[Server] Loading user database...");
        authManager = new AuthManager(dataDir + File.separator + "users.txt");

        // Load questions
        System.out.println("[Server] Loading questions bank...");
        questionBank = new QuestionBank(dataDir + File.separator + "questions.txt");

        // Load scores
        System.out.println("[Server] Loading score history...");
        scoreManager = new ScoreManager(dataDir + File.separator + "scores.txt");

        // Start server
        int port = config.getPort();
        ExecutorService threadPool = Executors.newCachedThreadPool();

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("\n[Server] Server started on port " + port);
            System.out.println("[Server] Waiting for players to connect...\n");

            while (true) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("[Server] New connection from: " + clientSocket.getInetAddress().getHostAddress() + ":" + clientSocket.getPort());

                    Player player = new Player(clientSocket);
                    ClientHandler handler = new ClientHandler(player, authManager, questionBank, scoreManager, config);
                    threadPool.execute(handler);
                } catch (IOException e) {
                    System.out.println("[Server] Error accepting connection: " + e.getMessage());
                }
            }
        } catch (IOException e) {
            System.out.println("[Server] Fatal error: " + e.getMessage());
            e.printStackTrace();
        } finally {
            threadPool.shutdown();
        }
    }

    public static synchronized void addPlayer(Player player) {
        onlinePlayers.add(player);
        System.out.println("[Server] Player logged in: " + player.getUsername() + " (Total online: " + onlinePlayers.size() + ")");
    }

    public static synchronized void removePlayer(Player player) {
        onlinePlayers.remove(player);
        if (player.getUsername() != null) {
            System.out.println("[Server] Player disconnected: " + player.getUsername() + " (Total online: " + onlinePlayers.size() + ")");
        }
    }

    public static synchronized boolean isPlayerOnline(String username) {
        return onlinePlayers.stream().anyMatch(p -> username.equals(p.getUsername()) && p.isConnected());
    }

    public static synchronized List<Player> getOnlinePlayers() {
        return new ArrayList<>(onlinePlayers);
    }
}
