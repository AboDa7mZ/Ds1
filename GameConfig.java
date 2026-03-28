import java.io.*;
import java.util.*;




public class GameConfig {
    private int minPlayersPerTeam = 2;
    private int maxPlayersPerTeam = 4;
    private int questionTimeSeconds = 30;
    private int easyQuestionTimeSeconds = 30;
    private int mediumQuestionTimeSeconds = 20;
    private int hardQuestionTimeSeconds = 15;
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
                        case "easyQuestionTimeSeconds": easyQuestionTimeSeconds = Integer.parseInt(value); break;
                        case "mediumQuestionTimeSeconds": mediumQuestionTimeSeconds = Integer.parseInt(value); break;
                        case "hardQuestionTimeSeconds": hardQuestionTimeSeconds = Integer.parseInt(value); break;
                        case "port": port = Integer.parseInt(value); break;
                    }
                }
            }
            System.out.println("[Config] Loaded configuration: port=" + port +
                    ", questionTime(default)=" + questionTimeSeconds + "s, easy=" + easyQuestionTimeSeconds +
                    "s, medium=" + mediumQuestionTimeSeconds + "s, hard=" + hardQuestionTimeSeconds +
                    "s, teamSize=" + minPlayersPerTeam + "-" + maxPlayersPerTeam);
        } catch (IOException e) {
            System.out.println("[Config] Warning: Could not load config file, using defaults. " + e.getMessage());
        } catch (NumberFormatException e) {
            System.out.println("[Config] Warning: Invalid number in config file, using defaults. " + e.getMessage());
        }
    }

    public int getMinPlayersPerTeam() { return minPlayersPerTeam; }
    public int getMaxPlayersPerTeam() { return maxPlayersPerTeam; }
    public int getQuestionTimeSeconds() { return questionTimeSeconds; }
    public int getEasyQuestionTimeSeconds() { return easyQuestionTimeSeconds; }
    public int getMediumQuestionTimeSeconds() { return mediumQuestionTimeSeconds; }
    public int getHardQuestionTimeSeconds() { return hardQuestionTimeSeconds; }
    public int getPort() { return port; }

    public int getTimeForDifficulty(String difficulty) {
        if (difficulty == null) {
            return questionTimeSeconds;
        }
        switch (difficulty.trim().toLowerCase()) {
            case "easy":
                return easyQuestionTimeSeconds;
            case "medium":
                return mediumQuestionTimeSeconds;
            case "hard":
                return hardQuestionTimeSeconds;
            default:
                return questionTimeSeconds;
        }
    }

    public Set<Integer> getTimerCheckpointsForDuration(int seconds) {
        LinkedHashSet<Integer> checkpoints = new LinkedHashSet<>();
        if (seconds <= 0) {
            return checkpoints;
        }

        checkpoints.add(seconds);
        int half = seconds / 2;
        if (half > 10) {
            checkpoints.add(half);
        }
        if (seconds >= 10) {
            checkpoints.add(10);
        }
        if (seconds >= 5) {
            checkpoints.add(5);
        }
        checkpoints.add(4);
        checkpoints.add(3);
        checkpoints.add(2);
        checkpoints.add(1);

        checkpoints.removeIf(c -> c > seconds || c <= 0);
        return checkpoints;
    }
}
