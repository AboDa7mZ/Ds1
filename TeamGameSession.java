import java.io.*;
import java.util.*;
import java.util.concurrent.*;





public class TeamGameSession {
    private static final String TIMEOUT_TOKEN = "__TIMEOUT__";
    private final String team1Name;
    private final String team2Name;
    private final List<Player> team1Players;
    private final List<Player> team2Players;
    private final List<Question> questions;
    private final GameConfig config;
    private final ScoreManager scoreManager;

    
    private int team1Score = 0;
    private int team2Score = 0;

    
    private final List<QuestionResult> results = new ArrayList<>();

    private static class QuestionResult {
        String questionText;
        String correctAnswer;
        Map<String, String> playerAnswers = new HashMap<>(); 
        Map<String, Boolean> playerCorrect = new HashMap<>(); 
        Map<String, String> playerStatus = new HashMap<>(); 
    }

    public TeamGameSession(String team1Name, List<Player> team1Players,
                           String team2Name, List<Player> team2Players,
                           List<Question> questions, GameConfig config,
                           ScoreManager scoreManager) {
        this.team1Name = team1Name;
        this.team1Players = team1Players;
        this.team2Name = team2Name;
        this.team2Players = team2Players;
        this.questions = questions;
        this.config = config;
        this.scoreManager = scoreManager;
    }

    public void start() {
        
        team1Score = 0;
        team2Score = 0;
        for (Player p : getAllPlayers()) {
            p.setCurrentScore(0);
        }

        broadcastAll("\n╔══════════════════════════════════════╗");
        broadcastAll("║         TEAM TRIVIA GAME             ║");
        broadcastAll("║  " + team1Name + " vs " + team2Name + "");
        broadcastAll("║  " + questions.size() + " questions | difficulty-based timer ║");
        broadcastAll("║  Press '-' anytime to quit           ║");
        broadcastAll("╚══════════════════════════════════════╝");
        broadcastAll("[Timer Policy] easy=" + config.getEasyQuestionTimeSeconds() + "s, medium=" +
                config.getMediumQuestionTimeSeconds() + "s, hard=" + config.getHardQuestionTimeSeconds() + "s");

        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            int questionTime = resolveQuestionTime(q);
            QuestionResult qr = new QuestionResult();
            qr.questionText = q.getText();
            qr.correctAnswer = q.getCorrectAnswer();

            
            String formattedQ = q.getFormattedQuestion(i + 1);
            broadcastAll(formattedQ);
            broadcastAll("[Timer] This question is active for " + questionTime + " seconds.");
            broadcastAll("Your answer (A/B/C/D or '-' to quit): ");

            
            Map<String, String> answers = collectAnswers(questionTime);

            
            boolean gameQuit = false;
            for (Map.Entry<String, String> entry : answers.entrySet()) {
                if (entry.getValue() != null && entry.getValue().equals("-")) {
                    broadcastAll("\n[Game] Player " + entry.getKey() + " quit the game.");
                    gameQuit = true;
                    break;
                }
            }

            if (gameQuit) break;

            
            processTeamAnswers(q, answers, qr);
            results.add(qr);

            
            broadcastAll("\n[Standings] " + team1Name + ": " + team1Score + " pts | " + team2Name + ": " + team2Score + " pts");
        }

        showGameSummary();

        
        for (Player p : getAllPlayers()) {
            scoreManager.addScore(p.getUsername(), "team", p.getCurrentScore());
        }
    }

    private Map<String, String> collectAnswers(int questionTime) {
        Map<String, String> answers = new ConcurrentHashMap<>();
        List<Player> allPlayers = getAllPlayers();
        CountDownLatch latch = new CountDownLatch(allPlayers.size());
        long endTime = System.currentTimeMillis() + (questionTime * 1000L);

        for (Player p : allPlayers) {
            int staleInputs = p.drainPendingMessages();
            if (staleInputs > 0) {
                p.sendMessage("[System] Ignored " + staleInputs + " stale input(s) before this question.");
            }
        }

        try {
            Thread.sleep(250);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        for (Player p : allPlayers) {
            int staleInputs = p.drainPendingMessages();
            if (staleInputs > 0) {
                p.sendMessage("[System] Ignored " + staleInputs + " early input(s) before answer window opened.");
            }
        }

        
        Thread timerThread = new Thread(() -> {
            Set<Integer> timerCheckpoints = config.getTimerCheckpointsForDuration(questionTime);
            int last = -1;
            while (!Thread.currentThread().isInterrupted()) {
                int remaining = (int) Math.ceil((endTime - System.currentTimeMillis()) / 1000.0);
                if (remaining <= 0) {
                    break;
                }
                if (remaining != last && timerCheckpoints.contains(remaining)) {
                    broadcastAll("[Timer] " + remaining + " second" + (remaining == 1 ? "" : "s") + " remaining!");
                    last = remaining;
                }
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        timerThread.setDaemon(true);
        timerThread.start();

        
        ExecutorService executor = Executors.newFixedThreadPool(allPlayers.size());
        for (Player player : allPlayers) {
            executor.submit(() -> {
                try {
                    long remaining = endTime - System.currentTimeMillis();
                    if (remaining <= 0) {
                        answers.put(player.getUsername(), TIMEOUT_TOKEN);
                        latch.countDown();
                        return;
                    }
                    player.getSocket().setSoTimeout((int) remaining);
                    String ans = player.readMessage();
                    if (ans != null) {
                        answers.put(player.getUsername(), normalizeAnswer(ans));
                    } else {
                        player.setConnected(false);
                        answers.put(player.getUsername(), "DISCONNECTED");
                    }
                } catch (java.net.SocketTimeoutException e) {
                    answers.put(player.getUsername(), TIMEOUT_TOKEN);
                } catch (IOException e) {
                    player.setConnected(false);
                    answers.put(player.getUsername(), "DISCONNECTED");
                } finally {
                    try {
                        player.getSocket().setSoTimeout(0);
                    } catch (IOException e) {
                        player.setConnected(false);
                    }
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(questionTime + 2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            
        }

        for (Player p : allPlayers) {
            answers.putIfAbsent(p.getUsername(), TIMEOUT_TOKEN);
        }

        timerThread.interrupt();
        executor.shutdownNow();

        broadcastAll("[Timer] Time is up. Answer collection closed.");

        for (Player p : allPlayers) {
            int lateInputs = p.drainPendingMessages();
            if (lateInputs > 0) {
                p.sendMessage("[System] Ignored " + lateInputs + " late answer(s) after timeout.");
            }
        }

        return answers;
    }

    private int resolveQuestionTime(Question q) {
        return config.getTimeForDifficulty(q.getDifficulty());
    }

    private void processTeamAnswers(Question q, Map<String, String> answers, QuestionResult qr) {
        int t1Points = 0, t2Points = 0;

        
        for (Player p : team1Players) {
            String ans = answers.get(p.getUsername());
            boolean disconnected = "DISCONNECTED".equals(ans);
            boolean invalid = "INVALID".equals(ans);
            boolean timedOut = TIMEOUT_TOKEN.equals(ans);
            boolean correct = ans != null && !disconnected && !invalid && q.isCorrect(ans);

            String shownAnswer;
            String status;
            if (disconnected) {
                shownAnswer = "DISCONNECTED";
                status = "DISCONNECTED";
            } else if (timedOut || ans == null || ans.trim().isEmpty()) {
                shownAnswer = "TIMEOUT";
                status = "TIMEOUT";
            } else if (invalid) {
                shownAnswer = "INVALID";
                status = "INVALID";
            } else if (correct) {
                shownAnswer = ans.toUpperCase();
                status = "CORRECT";
            } else {
                shownAnswer = ans.toUpperCase();
                status = "WRONG";
            }

            qr.playerAnswers.put(p.getUsername(), shownAnswer);
            qr.playerCorrect.put(p.getUsername(), correct);
            qr.playerStatus.put(p.getUsername(), status);
            if (correct) {
                int pts = q.getPoints();
                p.addScore(pts);
                t1Points += pts;
            }
        }

        
        for (Player p : team2Players) {
            String ans = answers.get(p.getUsername());
            boolean disconnected = "DISCONNECTED".equals(ans);
            boolean invalid = "INVALID".equals(ans);
            boolean timedOut = TIMEOUT_TOKEN.equals(ans);
            boolean correct = ans != null && !disconnected && !invalid && q.isCorrect(ans);

            String shownAnswer;
            String status;
            if (disconnected) {
                shownAnswer = "DISCONNECTED";
                status = "DISCONNECTED";
            } else if (timedOut || ans == null || ans.trim().isEmpty()) {
                shownAnswer = "TIMEOUT";
                status = "TIMEOUT";
            } else if (invalid) {
                shownAnswer = "INVALID";
                status = "INVALID";
            } else if (correct) {
                shownAnswer = ans.toUpperCase();
                status = "CORRECT";
            } else {
                shownAnswer = ans.toUpperCase();
                status = "WRONG";
            }

            qr.playerAnswers.put(p.getUsername(), shownAnswer);
            qr.playerCorrect.put(p.getUsername(), correct);
            qr.playerStatus.put(p.getUsername(), status);
            if (correct) {
                int pts = q.getPoints();
                p.addScore(pts);
                t2Points += pts;
            }
        }

        team1Score += t1Points;
        team2Score += t2Points;

        
        broadcastAll("\n[Result] Correct answer: " + q.getCorrectAnswer());
        broadcastAll("[Result] " + team1Name + " earned: " + t1Points + " pts | " + team2Name + " earned: " + t2Points + " pts");

        
        for (Player p : getAllPlayers()) {
            String ans = answers.get(p.getUsername());
            if ("DISCONNECTED".equals(ans)) {
            } else if (TIMEOUT_TOKEN.equals(ans) || ans == null || ans.trim().isEmpty()) {
                p.sendMessage("[Your Result] ⏰ Time's up! Score: " + p.getCurrentScore());
            } else if ("INVALID".equals(ans)) {
                p.sendMessage("[Your Result] ⚠ Invalid answer. Score: " + p.getCurrentScore());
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
                String status = qr.playerStatus.getOrDefault(entry.getKey(), "WRONG");
                sb.append("  ").append(entry.getKey()).append(": ").append(entry.getValue())
                        .append(" [").append(status).append("]").append("\n");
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

    private String normalizeAnswer(String rawAnswer) {
        if (rawAnswer == null) {
            return null;
        }
        String normalized = rawAnswer.trim().toUpperCase();
        if (normalized.equals("-")) {
            return "-";
        }
        if (normalized.length() == 1 && "ABCD".contains(normalized)) {
            return normalized;
        }
        return "INVALID";
    }

    private void broadcastAll(String message) {
        for (Player p : getAllPlayers()) {
            if (p.isConnected()) {
                p.sendMessage(message);
            }
        }
    }
}
