import java.io.*;
import java.util.*;
import java.util.concurrent.*;




public class GameSession {
    private final Player player;
    private final List<Question> questions;
    private final GameConfig config;
    private final ScoreManager scoreManager;
    private final List<String[]> questionResults = new ArrayList<>(); 

    public GameSession(Player player, List<Question> questions, GameConfig config, ScoreManager scoreManager) {
        this.player = player;
        this.questions = questions;
        this.config = config;
        this.scoreManager = scoreManager;
    }

    public void start() {
        player.setCurrentScore(0);
        player.sendMessage("\n╔══════════════════════════════════════╗");
        player.sendMessage("║       SINGLE PLAYER TRIVIA GAME      ║");
        player.sendMessage("║  " + questions.size() + " questions | difficulty-based timer ║");
        player.sendMessage("║  Press '-' anytime to quit           ║");
        player.sendMessage("╚══════════════════════════════════════╝");
        player.sendMessage("[Timer Policy] easy=" + config.getEasyQuestionTimeSeconds() + "s, medium=" +
            config.getMediumQuestionTimeSeconds() + "s, hard=" + config.getHardQuestionTimeSeconds() + "s");

        for (int i = 0; i < questions.size(); i++) {
            if (!player.isConnected()) break;

            Question q = questions.get(i);
            int staleInputs = player.drainPendingMessages();
            if (staleInputs > 0) {
                player.sendMessage("[System] Ignored " + staleInputs + " late input(s) from previous question.");
            }
            player.sendMessage(q.getFormattedQuestion(i + 1));
            int questionTime = resolveQuestionTime(q);
            player.sendMessage("[Timer] This question is active for " + questionTime + " seconds.");

            String answer = getTimedAnswer(questionTime);

            if (answer != null && answer.equals("-")) {
                player.sendMessage("\n[Game] You quit the game.");
                break;
            }

            processAnswer(q, answer);
        }

        showGameSummary();
        scoreManager.addScore(player.getUsername(), "single", player.getCurrentScore());
    }

    private String getTimedAnswer(int questionTime) {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        ScheduledExecutorService timerExecutor = Executors.newSingleThreadScheduledExecutor();

        final long deadline = System.currentTimeMillis() + (questionTime * 1000L);
        final Set<Integer> timerCheckpoints = config.getTimerCheckpointsForDuration(questionTime);
        final int[] lastAnnounced = {-1};

        timerExecutor.scheduleAtFixedRate(() -> {
            if (!player.isConnected()) {
                return;
            }
            int remaining = (int) Math.ceil((deadline - System.currentTimeMillis()) / 1000.0);
            if (remaining > 0 && remaining != lastAnnounced[0] && timerCheckpoints.contains(remaining)) {
                player.sendMessage("[Timer] " + remaining + " second" + (remaining == 1 ? "" : "s") + " remaining!");
                lastAnnounced[0] = remaining;
            }
        }, 0, 200, TimeUnit.MILLISECONDS);

        Future<String> future = executor.submit(() -> {
            try {
                player.sendMessage("Your answer (A/B/C/D or '-' to quit): ");
                
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                player.drainPendingMessages();
                player.getSocket().setSoTimeout(questionTime * 1000);
                return player.readMessage();
            } catch (java.net.SocketTimeoutException e) {
                return null;
            } catch (IOException e) {
                player.setConnected(false);
                return null;
            }
        });

        String rawAnswer;
        try {
            rawAnswer = future.get(questionTime + 1L, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            rawAnswer = null;
        } catch (InterruptedException | ExecutionException e) {
            rawAnswer = null;
        }

        try {
            player.getSocket().setSoTimeout(0);
        } catch (IOException e) {
            
        }

        timerExecutor.shutdownNow();
        executor.shutdownNow();

        if (rawAnswer == null) {
            return null;
        }

        String normalized = normalizeAnswer(rawAnswer);
        if (normalized == null) {
            return "INVALID";
        }
        return normalized;
    }

    private int resolveQuestionTime(Question q) {
        return config.getTimeForDifficulty(q.getDifficulty());
    }

    private void processAnswer(Question q, String answer) {
        if (answer == null || answer.trim().isEmpty()) {
            player.sendMessage("[Result] ⏰ Time's up! The correct answer was: " + q.getCorrectAnswer());
            questionResults.add(new String[]{q.getText(), "No answer", q.getCorrectAnswer(), "TIMEOUT"});
        } else if ("INVALID".equals(answer)) {
            player.sendMessage("[Result] ⚠ Invalid answer. Allowed: A/B/C/D. The correct answer was: " + q.getCorrectAnswer());
            player.sendMessage("[Score] Current score: " + player.getCurrentScore());
            questionResults.add(new String[]{q.getText(), "Invalid", q.getCorrectAnswer(), "INVALID"});
        } else if (q.isCorrect(answer)) {
            int points = q.getPoints();
            player.addScore(points);
            player.sendMessage("[Result] ✓ Correct! +" + points + " points. Total: " + player.getCurrentScore());
            questionResults.add(new String[]{q.getText(), answer.toUpperCase(), q.getCorrectAnswer(), "CORRECT"});
        } else {
            player.sendMessage("[Result] ✗ Wrong! The correct answer was: " + q.getCorrectAnswer());
            player.sendMessage("[Score] Current score: " + player.getCurrentScore());
            questionResults.add(new String[]{q.getText(), answer.toUpperCase(), q.getCorrectAnswer(), "WRONG"});
        }

        int lateInputs = player.drainPendingMessages();
        if (lateInputs > 0) {
            player.sendMessage("[System] Ignored " + lateInputs + " late answer(s) after timeout/lock.");
        }
    }

    private String normalizeAnswer(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toUpperCase();
        if (trimmed.equals("-")) {
            return "-";
        }
        if (trimmed.length() == 1 && "ABCD".contains(trimmed)) {
            return trimmed;
        }
        return null;
    }

    private void showGameSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append("\n╔══════════════════════════════════════╗\n");
        sb.append("║           GAME SUMMARY               ║\n");
        sb.append("╚══════════════════════════════════════╝\n");
        sb.append("Player: ").append(player.getUsername()).append("\n");
        sb.append("Final Score: ").append(player.getCurrentScore()).append(" points\n\n");

        int correct = 0, wrong = 0, timeout = 0, invalid = 0;
        for (int i = 0; i < questionResults.size(); i++) {
            String[] r = questionResults.get(i);
            String status;
            switch (r[3]) {
                case "CORRECT" -> {
                    status = "✓";
                    correct++;
                }
                case "WRONG" -> {
                    status = "✗";
                    wrong++;
                }
                case "INVALID" -> {
                    status = "!";
                    invalid++;
                }
                default -> {
                    status = "⏰";
                    timeout++;
                }
            }
            sb.append("  Q").append(i + 1).append(": ").append(status).append(" ").append(r[0]).append("\n");
            sb.append("      Your answer: ").append(r[1]).append(" | Correct: ").append(r[2]).append("\n");
        }
        sb.append("\nCorrect: ").append(correct)
                .append(" | Wrong: ").append(wrong)
                .append(" | Invalid: ").append(invalid)
                .append(" | Timeout: ").append(timeout)
                .append("\n");
        player.sendMessage(sb.toString());
    }
}
