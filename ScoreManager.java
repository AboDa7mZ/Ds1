import java.io.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Manages score history for all users.
 * File format: username,gameType,score,date
 */
public class ScoreManager {
    private final String filePath;
    // username -> list of score records
    private final Map<String, List<ScoreRecord>> scores = new HashMap<>();

    public static class ScoreRecord {
        public String username;
        public String gameType; // "single" or "team"
        public int score;
        public String date;

        public ScoreRecord(String username, String gameType, int score, String date) {
            this.username = username;
            this.gameType = gameType;
            this.score = score;
            this.date = date;
        }

        @Override
        public String toString() {
            return gameType + " game: " + score + " pts (" + date + ")";
        }
    }

    public ScoreManager(String filePath) {
        this.filePath = filePath;
        loadScores();
    }

    private synchronized void loadScores() {
        scores.clear();
        try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split(",");
                if (parts.length == 4) {
                    String username = parts[0].trim();
                    String gameType = parts[1].trim();
                    int score = Integer.parseInt(parts[2].trim());
                    String date = parts[3].trim();
                    scores.computeIfAbsent(username, k -> new ArrayList<>())
                            .add(new ScoreRecord(username, gameType, score, date));
                }
            }
            System.out.println("[Scores] Loaded score history for " + scores.size() + " users.");
        } catch (IOException e) {
            System.out.println("[Scores] Warning: Could not load scores file. " + e.getMessage());
        } catch (NumberFormatException e) {
            System.out.println("[Scores] Warning: Invalid score data in file. " + e.getMessage());
        }
    }

    public synchronized void addScore(String username, String gameType, int score) {
        String date = LocalDate.now().toString();
        scores.computeIfAbsent(username, k -> new ArrayList<>())
                .add(new ScoreRecord(username, gameType, score, date));
        saveScores();
    }

    private synchronized void saveScores() {
        try (PrintWriter pw = new PrintWriter(new FileWriter(filePath))) {
            for (Map.Entry<String, List<ScoreRecord>> entry : scores.entrySet()) {
                for (ScoreRecord record : entry.getValue()) {
                    pw.println(record.username + "," + record.gameType + "," + record.score + "," + record.date);
                }
            }
        } catch (IOException e) {
            System.out.println("[Scores] Error saving scores: " + e.getMessage());
        }
    }

    public synchronized List<ScoreRecord> getHistory(String username) {
        return scores.getOrDefault(username, new ArrayList<>());
    }

    public synchronized String getFormattedHistory(String username) {
        List<ScoreRecord> history = getHistory(username);
        if (history.isEmpty()) {
            return "No score history found for " + username + ".";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("\n=== Score History for ").append(username).append(" ===\n");
        for (int i = 0; i < history.size(); i++) {
            sb.append("  ").append(i + 1).append(". ").append(history.get(i)).append("\n");
        }
        return sb.toString();
    }
}
