import java.io.*;
import java.util.*;

/**
 * Loads game configuration from config.txt
 */
public class GameConfig {
    private int minPlayersPerTeam = 2;
    private int maxPlayersPerTeam = 4;
    private int questionTimeSeconds = 30;
    private int port = 5000;

    public GameConfig(String filePath) {
        loadConfig(filePath);
    }

    private void loadConfig(String filePath) {
        try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("=", 2);
                if (parts.length == 2) {
                    String key = parts[0].trim();
                    String value = parts[1].trim();
                    switch (key) {
                        case "minPlayersPerTeam": minPlayersPerTeam = Integer.parseInt(value); break;
                        case "maxPlayersPerTeam": maxPlayersPerTeam = Integer.parseInt(value); break;
                        case "questionTimeSeconds": questionTimeSeconds = Integer.parseInt(value); break;
                        case "port": port = Integer.parseInt(value); break;
                    }
                }
            }
            System.out.println("[Config] Loaded configuration: port=" + port +
                    ", questionTime=" + questionTimeSeconds + "s, teamSize=" + minPlayersPerTeam + "-" + maxPlayersPerTeam);
        } catch (IOException e) {
            System.out.println("[Config] Warning: Could not load config file, using defaults. " + e.getMessage());
        } catch (NumberFormatException e) {
            System.out.println("[Config] Warning: Invalid number in config file, using defaults. " + e.getMessage());
        }
    }

    public int getMinPlayersPerTeam() { return minPlayersPerTeam; }
    public int getMaxPlayersPerTeam() { return maxPlayersPerTeam; }
    public int getQuestionTimeSeconds() { return questionTimeSeconds; }
    public int getPort() { return port; }
}
