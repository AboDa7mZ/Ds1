import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Manages a team vs team trivia game session.
 * Two teams play against each other answering the same questions simultaneously.
 */
public class TeamGameSession {
    private final String team1Name;
    private final String team2Name;
    private final List<Player> team1Players;
    private final List<Player> team2Players;
    private final List<Question> questions;
    private final int timePerQuestion;
    private final ScoreManager scoreManager;

    // Track team scores
    private int team1Score = 0;
    private int team2Score = 0;

    // Track per-question results for summary
    private final List<QuestionResult> results = new ArrayList<>();

    private static class QuestionResult {
        String questionText;
        String correctAnswer;
        Map<String, String> playerAnswers = new HashMap<>(); // username -> answer
        Map<String, Boolean> playerCorrect = new HashMap<>(); // username -> correct?
    }

    public TeamGameSession(String team1Name, List<Player> team1Players,
                           String team2Name, List<Player> team2Players,
                           List<Question> questions, int timePerQuestion,
                           ScoreManager scoreManager) {
        this.team1Name = team1Name;
        this.team1Players = team1Players;
        this.team2Name = team2Name;
        this.team2Players = team2Players;
        this.questions = questions;
        this.timePerQuestion = timePerQuestion;
        this.scoreManager = scoreManager;
    }

    public void start() {
        // Reset scores
        team1Score = 0;
        team2Score = 0;
        for (Player p : getAllPlayers()) {
            p.setCurrentScore(0);
        }

        broadcastAll("\n╔══════════════════════════════════════╗");
        broadcastAll("║         TEAM TRIVIA GAME             ║");
        broadcastAll("║  " + team1Name + " vs " + team2Name + "");
        broadcastAll("║  " + questions.size() + " questions | " + timePerQuestion + "s per question   ║");
        broadcastAll("║  Press '-' anytime to quit           ║");
        broadcastAll("╚══════════════════════════════════════╝");

        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            QuestionResult qr = new QuestionResult();
            qr.questionText = q.getText();
            qr.correctAnswer = q.getCorrectAnswer();

            // Broadcast question to all players
            String formattedQ = q.getFormattedQuestion(i + 1);
            broadcastAll(formattedQ);
            broadcastAll("Your answer (A/B/C/D or '-' to quit): ");

            // Collect answers from all players with timeout
            Map<String, String> answers = collectAnswers(q, i + 1);

            // Check if any player quit
            boolean gameQuit = false;
            for (Map.Entry<String, String> entry : answers.entrySet()) {
                if (entry.getValue() != null && entry.getValue().equals("-")) {
                    broadcastAll("\n[Game] Player " + entry.getKey() + " quit the game.");
                    gameQuit = true;
                    break;
                }
            }

            if (gameQuit) break;

            // Process answers
            processTeamAnswers(q, answers, qr);
            results.add(qr);

            // Show current standings
            broadcastAll("\n[Standings] " + team1Name + ": " + team1Score + " pts | " + team2Name + ": " + team2Score + " pts");
        }

        showGameSummary();

        // Save scores for each player
        for (Player p : getAllPlayers()) {
            scoreManager.addScore(p.getUsername(), "team", p.getCurrentScore());
        }
    }

    private Map<String, String> collectAnswers(Question q, int questionNum) {
        Map<String, String> answers = new ConcurrentHashMap<>();
        List<Player> allPlayers = getAllPlayers();
        CountDownLatch latch = new CountDownLatch(allPlayers.size());
        long startTime = System.currentTimeMillis();
        long endTime = startTime + (timePerQuestion * 1000L);

        // Timer thread for broadcasting time warnings
        Thread timerThread = new Thread(() -> {
            try {
                int[] warnings = {15, 10, 5, 3, 2, 1};
                for (int warn : warnings) {
                    long remaining = endTime - System.currentTimeMillis();
                    long warnMs = warn * 1000L;
                    if (remaining > warnMs) {
                        Thread.sleep(remaining - warnMs);
                        broadcastAll("[Timer] " + warn + " seconds remaining!");
                    }
                }
            } catch (InterruptedException e) {
                // Timer stopped
            }
        });
        timerThread.setDaemon(true);
        timerThread.start();

        // Collect answer from each player in separate threads
        ExecutorService executor = Executors.newFixedThreadPool(allPlayers.size());
        for (Player player : allPlayers) {
            executor.submit(() -> {
                try {
                    long remaining = endTime - System.currentTimeMillis();
                    if (remaining <= 0) {
                        answers.put(player.getUsername(), null);
                        latch.countDown();
                        return;
                    }
                    player.getSocket().setSoTimeout((int) remaining);
                    String ans = player.readMessage();
                    if (ans != null) {
                        answers.put(player.getUsername(), ans.trim());
                    } else {
                        player.setConnected(false);
                        answers.put(player.getUsername(), null);
                    }
                } catch (java.net.SocketTimeoutException e) {
                    answers.put(player.getUsername(), null);
                } catch (IOException e) {
                    player.setConnected(false);
                    answers.put(player.getUsername(), null);
                } finally {
                    try { player.getSocket().setSoTimeout(0); } catch (Exception e) { /* ignore */ }
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(timePerQuestion + 2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            // Interrupted
        }

        timerThread.interrupt();
        executor.shutdownNow();
        return answers;
    }

    private void processTeamAnswers(Question q, Map<String, String> answers, QuestionResult qr) {
        int t1Points = 0, t2Points = 0;

        // Process team 1 answers
        for (Player p : team1Players) {
            String ans = answers.get(p.getUsername());
            boolean correct = ans != null && q.isCorrect(ans);
            qr.playerAnswers.put(p.getUsername(), ans != null ? ans.toUpperCase() : "TIMEOUT");
            qr.playerCorrect.put(p.getUsername(), correct);
            if (correct) {
                int pts = q.getPoints();
                p.addScore(pts);
                t1Points += pts;
            }
        }

        // Process team 2 answers
        for (Player p : team2Players) {
            String ans = answers.get(p.getUsername());
            boolean correct = ans != null && q.isCorrect(ans);
            qr.playerAnswers.put(p.getUsername(), ans != null ? ans.toUpperCase() : "TIMEOUT");
            qr.playerCorrect.put(p.getUsername(), correct);
            if (correct) {
                int pts = q.getPoints();
                p.addScore(pts);
                t2Points += pts;
            }
        }

        team1Score += t1Points;
        team2Score += t2Points;

        // Broadcast results to all players
        broadcastAll("\n[Result] Correct answer: " + q.getCorrectAnswer());
        broadcastAll("[Result] " + team1Name + " earned: " + t1Points + " pts | " + team2Name + " earned: " + t2Points + " pts");

        // Show each player their individual result
        for (Player p : getAllPlayers()) {
            String ans = answers.get(p.getUsername());
            if (ans == null || ans.trim().isEmpty()) {
                p.sendMessage("[Your Result] ⏰ Time's up! Score: " + p.getCurrentScore());
            } else if (q.isCorrect(ans)) {
                p.sendMessage("[Your Result] ✓ Correct! Score: " + p.getCurrentScore());
            } else {
                p.sendMessage("[Your Result] ✗ Wrong! Score: " + p.getCurrentScore());
            }
        }
    }

    private void showGameSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n╔══════════════════════════════════════╗\n");
        sb.append("║         TEAM GAME SUMMARY            ║\n");
        sb.append("╚══════════════════════════════════════╝\n\n");

        // Winner announcement
        if (team1Score > team2Score) {
            sb.append("🏆 WINNER: ").append(team1Name).append("!\n\n");
        } else if (team2Score > team1Score) {
            sb.append("🏆 WINNER: ").append(team2Name).append("!\n\n");
        } else {
            sb.append("🤝 IT'S A TIE!\n\n");
        }

        sb.append("--- ").append(team1Name).append(": ").append(team1Score).append(" points ---\n");
        for (Player p : team1Players) {
            sb.append("  ").append(p.getUsername()).append(": ").append(p.getCurrentScore()).append(" pts\n");
        }

        sb.append("\n--- ").append(team2Name).append(": ").append(team2Score).append(" points ---\n");
        for (Player p : team2Players) {
            sb.append("  ").append(p.getUsername()).append(": ").append(p.getCurrentScore()).append(" pts\n");
        }

        sb.append("\n--- Question Details ---\n");
        for (int i = 0; i < results.size(); i++) {
            QuestionResult qr = results.get(i);
            sb.append("\nQ").append(i + 1).append(": ").append(qr.questionText).append("\n");
            sb.append("  Correct Answer: ").append(qr.correctAnswer).append("\n");
            for (Map.Entry<String, String> entry : qr.playerAnswers.entrySet()) {
                boolean correct = qr.playerCorrect.getOrDefault(entry.getKey(), false);
                sb.append("  ").append(entry.getKey()).append(": ").append(entry.getValue())
                        .append(correct ? " ✓" : " ✗").append("\n");
            }
        }

        broadcastAll(sb.toString());
    }

    private List<Player> getAllPlayers() {
        List<Player> all = new ArrayList<>();
        all.addAll(team1Players);
        all.addAll(team2Players);
        return all;
    }

    private void broadcastAll(String message) {
        for (Player p : getAllPlayers()) {
            if (p.isConnected()) {
                p.sendMessage(message);
            }
        }
    }
}
