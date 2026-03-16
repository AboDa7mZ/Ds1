import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Manages a single-player trivia game session.
 */
public class GameSession {
    private final Player player;
    private final List<Question> questions;
    private final int timePerQuestion;
    private final ScoreManager scoreManager;
    private final List<String[]> questionResults = new ArrayList<>(); // [question, playerAnswer, correctAnswer, result]

    public GameSession(Player player, List<Question> questions, int timePerQuestion, ScoreManager scoreManager) {
        this.player = player;
        this.questions = questions;
        this.timePerQuestion = timePerQuestion;
        this.scoreManager = scoreManager;
    }

    public void start() {
        player.setCurrentScore(0);
        player.sendMessage("\n╔══════════════════════════════════════╗");
        player.sendMessage("║       SINGLE PLAYER TRIVIA GAME      ║");
        player.sendMessage("║  " + questions.size() + " questions | " + timePerQuestion + "s per question   ║");
        player.sendMessage("║  Press '-' anytime to quit           ║");
        player.sendMessage("╚══════════════════════════════════════╝");

        for (int i = 0; i < questions.size(); i++) {
            if (!player.isConnected()) break;

            Question q = questions.get(i);
            player.sendMessage(q.getFormattedQuestion(i + 1));

            String answer = getTimedAnswer(q, i + 1);

            if (answer != null && answer.equals("-")) {
                player.sendMessage("\n[Game] You quit the game.");
                break;
            }

            processAnswer(q, answer, i + 1);
        }

        showGameSummary();
        scoreManager.addScore(player.getUsername(), "single", player.getCurrentScore());
    }

    private String getTimedAnswer(Question q, int questionNum) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        final String[] result = {null};
        final boolean[] answered = {false};
        long startTime = System.currentTimeMillis();
        long endTime = startTime + (timePerQuestion * 1000L);

        // Start timer broadcast thread
        Thread timerThread = new Thread(() -> {
            try {
                int[] warnings = {15, 10, 5, 3, 2, 1};
                for (int warn : warnings) {
                    if (answered[0]) return;
                    long remaining = endTime - System.currentTimeMillis();
                    long warnMs = warn * 1000L;
                    if (remaining > warnMs) {
                        Thread.sleep(remaining - warnMs);
                        if (!answered[0]) {
                            player.sendMessage("[Timer] " + warn + " seconds remaining!");
                        }
                    }
                }
            } catch (InterruptedException e) {
                // Timer interrupted
            }
        });
        timerThread.setDaemon(true);
        timerThread.start();

        // Get answer with timeout
        Future<String> future = executor.submit(() -> {
            try {
                player.sendMessage("Your answer (A/B/C/D or '-' to quit): ");
                // Set socket timeout
                player.getSocket().setSoTimeout(timePerQuestion * 1000);
                String ans = player.readMessage();
                answered[0] = true;
                return ans;
            } catch (java.net.SocketTimeoutException e) {
                return null;
            } catch (IOException e) {
                player.setConnected(false);
                return null;
            }
        });

        try {
            result[0] = future.get(timePerQuestion, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            result[0] = null;
        } catch (Exception e) {
            result[0] = null;
        }

        // Reset socket timeout
        try {
            player.getSocket().setSoTimeout(0);
        } catch (Exception e) { /* ignore */ }

        answered[0] = true;
        timerThread.interrupt();
        executor.shutdownNow();
        return result[0];
    }

    private void processAnswer(Question q, String answer, int questionNum) {
        if (answer == null || answer.trim().isEmpty()) {
            player.sendMessage("[Result] ⏰ Time's up! The correct answer was: " + q.getCorrectAnswer());
            questionResults.add(new String[]{q.getText(), "No answer", q.getCorrectAnswer(), "TIMEOUT"});
        } else if (q.isCorrect(answer)) {
            int points = q.getPoints();
            player.addScore(points);
            player.sendMessage("[Result] ✓ Correct! +" + points + " points. Total: " + player.getCurrentScore());
            questionResults.add(new String[]{q.getText(), answer.toUpperCase(), q.getCorrectAnswer(), "CORRECT"});
        } else {
            player.sendMessage("[Result] ✗ Wrong! The correct answer was: " + q.getCorrectAnswer());
            questionResults.add(new String[]{q.getText(), answer.toUpperCase(), q.getCorrectAnswer(), "WRONG"});
        }
    }

    private void showGameSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n╔══════════════════════════════════════╗\n");
        sb.append("║           GAME SUMMARY               ║\n");
        sb.append("╚══════════════════════════════════════╝\n");
        sb.append("Player: ").append(player.getUsername()).append("\n");
        sb.append("Final Score: ").append(player.getCurrentScore()).append(" points\n\n");

        int correct = 0, wrong = 0, timeout = 0;
        for (int i = 0; i < questionResults.size(); i++) {
            String[] r = questionResults.get(i);
            String status;
            switch (r[3]) {
                case "CORRECT": status = "✓"; correct++; break;
                case "WRONG": status = "✗"; wrong++; break;
                default: status = "⏰"; timeout++; break;
            }
            sb.append("  Q").append(i + 1).append(": ").append(status).append(" ").append(r[0]).append("\n");
            sb.append("      Your answer: ").append(r[1]).append(" | Correct: ").append(r[2]).append("\n");
        }
        sb.append("\nCorrect: ").append(correct).append(" | Wrong: ").append(wrong).append(" | Timeout: ").append(timeout).append("\n");
        player.sendMessage(sb.toString());
    }
}
