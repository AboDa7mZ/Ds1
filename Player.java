import java.io.*;
import java.net.Socket;

/**
 * Represents a connected player with their socket, authentication info, and current game score.
 */
public class Player {
    private String username;
    private String name;
    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private int currentScore;
    private boolean connected;
    private String teamName;

    public Player(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.out = new PrintWriter(socket.getOutputStream(), true);
        this.currentScore = 0;
        this.connected = true;
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Socket getSocket() { return socket; }
    public BufferedReader getIn() { return in; }
    public PrintWriter getOut() { return out; }
    public int getCurrentScore() { return currentScore; }
    public void setCurrentScore(int score) { this.currentScore = score; }
    public void addScore(int points) { this.currentScore += points; }
    public boolean isConnected() { return connected; }
    public void setConnected(boolean connected) { this.connected = connected; }
    public String getTeamName() { return teamName; }
    public void setTeamName(String teamName) { this.teamName = teamName; }

    public void sendMessage(String message) {
        if (connected && out != null) {
            out.println(message);
        }
    }

    public String readMessage() throws IOException {
        return in.readLine();
    }

    public void close() {
        connected = false;
        try {
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            // Ignore close errors
        }
    }
}
