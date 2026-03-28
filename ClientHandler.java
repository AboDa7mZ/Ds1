import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;





public class ClientHandler implements Runnable {
    private final Player player;
    private final AuthManager authManager;
    private final QuestionBank questionBank;
    private final ScoreManager scoreManager;
    private final GameConfig config;

    
    private static final Map<String, TeamLobby> teamLobbies = new ConcurrentHashMap<>();

    


    public static class TeamLobby {
        public String teamName;
        public List<Player> players;
        public String category;
        public String difficulty;
        public int numQuestions;
        public String creatorUsername;
        public volatile boolean ready = false;
        public volatile String opponentTeamName = null;
        public volatile boolean isHost = false; 

        public TeamLobby(String teamName, List<Player> players, String creatorUsername) {
            this.teamName = teamName;
            this.players = Collections.synchronizedList(new ArrayList<>(players));
            this.creatorUsername = creatorUsername;
        }
    }

    public ClientHandler(Player player, AuthManager authManager, QuestionBank questionBank,
                          ScoreManager scoreManager, GameConfig config) {
        this.player = player;
        this.authManager = authManager;
        this.questionBank = questionBank;
        this.scoreManager = scoreManager;
        this.config = config;
    }

    @Override
    public void run() {
        try {
            player.sendMessage("\n╔══════════════════════════════════════╗");
            player.sendMessage("║   WELCOME TO MULTIPLAYER TRIVIA!     ║");
            player.sendMessage("╚══════════════════════════════════════╝");

            
            if (!authenticate()) {
                player.close();
                return;
            }

            player.sendMessage("\nWelcome, " + player.getName() + "! (" + player.getUsername() + ")");

            
            boolean running = true;
            while (running && player.isConnected()) {
                showMainMenu();
                String choice = player.readMessage();
                if (choice == null) break;
                choice = choice.trim();

                if (choice.equals("-")) {
                    player.sendMessage("[System] Goodbye! Thanks for playing.");
                    break;
                }

                switch (choice) {
                    case "1":
                        playSinglePlayer();
                        break;
                    case "2":
                        playMultiplayer();
                        break;
                    case "3":
                        player.sendMessage(scoreManager.getFormattedHistory(player.getUsername()));
                        break;
                    case "4":
                        player.sendMessage("[System] Goodbye! Thanks for playing.");
                        running = false;
                        break;
                    default:
                        player.sendMessage("[Error] Invalid choice. Please enter 1-4 or '-' to quit.");
                }
            }
        } catch (IOException e) {
            System.out.println("[Server] Client disconnected: " + (player.getUsername() != null ? player.getUsername() : "unknown") + " - " + e.getMessage());
        } catch (Exception e) {
            System.out.println("[Server] Error handling client: " + e.getMessage());
            e.printStackTrace();
        } finally {
            player.setConnected(false);
            cleanupPlayerFromTeamLobbies();
            player.close();
            GameServer.removePlayer(player);
            System.out.println("[Server] Client handler ended for: " + (player.getUsername() != null ? player.getUsername() : "unknown"));
        }
    }

    private void cleanupPlayerFromTeamLobbies() {
        synchronized (teamLobbies) {
            List<String> toRemove = new ArrayList<>();
            for (Map.Entry<String, TeamLobby> entry : teamLobbies.entrySet()) {
                TeamLobby lobby = entry.getValue();
                if (!lobby.players.contains(player)) {
                    continue;
                }

                boolean gameInProgress = lobby.ready && lobby.opponentTeamName != null;
                if (gameInProgress) {
                    for (Player member : new ArrayList<>(lobby.players)) {
                        if (member != player) {
                            member.sendMessage("[Team] " + player.getUsername() + " disconnected during the game.");
                        }
                    }
                    continue;
                }

                lobby.players.remove(player);

                for (Player member : new ArrayList<>(lobby.players)) {
                    member.sendMessage("[Team] " + player.getUsername() + " disconnected.");
                }

                if (lobby.players.isEmpty()) {
                    toRemove.add(entry.getKey());
                    continue;
                }

                if (player.getUsername() != null && player.getUsername().equals(lobby.creatorUsername) && !lobby.ready) {
                    Player newCreator = lobby.players.get(0);
                    lobby.creatorUsername = newCreator.getUsername();
                    for (Player member : new ArrayList<>(lobby.players)) {
                        member.sendMessage("[Team] New creator: " + lobby.creatorUsername);
                    }
                }

                if (!lobby.ready && lobby.players.size() < config.getMinPlayersPerTeam()) {
                    for (Player member : new ArrayList<>(lobby.players)) {
                        member.sendMessage("[Team] Need at least " + config.getMinPlayersPerTeam() + " players before ready.");
                    }
                }
            }

            for (String teamName : toRemove) {
                teamLobbies.remove(teamName);
            }
        }
        player.setTeamName(null);
    }

    private boolean authenticate() throws IOException {
        int maxAttempts = 5;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            player.sendMessage("\n--- Authentication ---");
            player.sendMessage("1. Login");
            player.sendMessage("2. Register");
            player.sendMessage("Enter choice (or '-' to quit): ");
            String choice = player.readMessage();

            if (choice == null) return false;
            choice = choice.trim();

            if (choice.equals("-")) return false;

            if (choice.equals("1")) {
                
                player.sendMessage("Enter username: ");
                String username = player.readMessage();
                if (username == null || username.trim().equals("-")) return false;
                username = username.trim();

                player.sendMessage("Enter password: ");
                String password = player.readMessage();
                if (password == null || password.trim().equals("-")) return false;
                password = password.trim();

                String error = authManager.login(username, password);
                if (error == null) {
                    
                    if (GameServer.isPlayerOnline(username)) {
                        player.sendMessage("[Error] This user is already logged in from another session.");
                        continue;
                    }
                    player.setUsername(username);
                    player.setName(authManager.getName(username));
                    GameServer.addPlayer(player);
                    player.sendMessage("[Success] Login successful!");
                    return true;
                } else {
                    player.sendMessage(error);
                }
            } else if (choice.equals("2")) {
                
                player.sendMessage("Enter your full name: ");
                String name = player.readMessage();
                if (name == null || name.trim().equals("-")) return false;
                name = name.trim();

                player.sendMessage("Enter desired username: ");
                String username = player.readMessage();
                if (username == null || username.trim().equals("-")) return false;
                username = username.trim();

                player.sendMessage("Enter password: ");
                String password = player.readMessage();
                if (password == null || password.trim().equals("-")) return false;
                password = password.trim();

                String error = authManager.register(name, username, password);
                if (error == null) {
                    player.setUsername(username);
                    player.setName(name);
                    GameServer.addPlayer(player);
                    player.sendMessage("[Success] Registration successful! You are now logged in.");
                    return true;
                } else {
                    player.sendMessage(error);
                }
            } else {
                player.sendMessage("[Error] Invalid choice. Enter 1 or 2.");
            }
        }
        player.sendMessage("[Error] Too many failed attempts. Connection closing.");
        return false;
    }

    private void showMainMenu() {
        player.sendMessage("\n╔══════════════════════════════════════╗");
        player.sendMessage("║           MAIN MENU                  ║");
        player.sendMessage("╠══════════════════════════════════════╣");
        player.sendMessage("║  1. Single Player                    ║");
        player.sendMessage("║  2. Multiplayer (Teams)              ║");
        player.sendMessage("║  3. View Score History               ║");
        player.sendMessage("║  4. Quit                             ║");
        player.sendMessage("╚══════════════════════════════════════╝");
        player.sendMessage("Enter choice (or '-' to quit): ");
    }

    

    private void playSinglePlayer() throws IOException {
        player.sendMessage("\n--- Single Player Setup ---");

        
        String category = chooseCategory();
        if (category == null) return;

        
        String difficulty = chooseDifficulty();
        if (difficulty == null) return;

        
        int available = questionBank.getAvailableCount(category, difficulty);
        if (available == 0) {
            player.sendMessage("[Error] No questions available for this category/difficulty combination.");
            return;
        }

        player.sendMessage("How many questions? (1-" + available + "): ");
        String numStr = player.readMessage();
        if (numStr == null || numStr.trim().equals("-")) return;

        int numQuestions;
        try {
            numQuestions = Integer.parseInt(numStr.trim());
            if (numQuestions < 1 || numQuestions > available) {
                player.sendMessage("[Error] Invalid number. Must be between 1 and " + available + ".");
                return;
            }
        } catch (NumberFormatException e) {
            player.sendMessage("[Error] Invalid number format.");
            return;
        }

        List<Question> questions = questionBank.getQuestions(category, difficulty, numQuestions);
        GameSession session = new GameSession(player, questions, config, scoreManager);
        session.start();
    }

    

    private void playMultiplayer() throws IOException {
        player.sendMessage("\n--- Multiplayer (Team vs Team) ---");
        player.sendMessage("1. Create a team");
        player.sendMessage("2. Join a team");
        player.sendMessage("3. View available teams");
        player.sendMessage("Enter choice (or '-' to go back): ");

        String choice = player.readMessage();
        if (choice == null || choice.trim().equals("-")) return;

        switch (choice.trim()) {
            case "1":
                createTeam();
                break;
            case "2":
                joinTeam();
                break;
            case "3":
                viewTeams();
                break;
            default:
                player.sendMessage("[Error] Invalid choice.");
        }
    }

    private void createTeam() throws IOException {
        player.sendMessage("Enter team name: ");
        String teamName = player.readMessage();
        if (teamName == null || teamName.trim().equals("-")) return;
        teamName = teamName.trim();

        if (teamLobbies.containsKey(teamName)) {
            player.sendMessage("[Error] Team name '" + teamName + "' is already taken.");
            return;
        }

        List<Player> teamPlayers = new ArrayList<>();
        teamPlayers.add(player);
        player.setTeamName(teamName);

        TeamLobby lobby = new TeamLobby(teamName, teamPlayers, player.getUsername());
        teamLobbies.put(teamName, lobby);

        player.sendMessage("[Team] Team '" + teamName + "' created! You are the team creator.");
        player.sendMessage("[Team] Waiting for other players to join your team...");
        player.sendMessage("[Team] Current team size: 1/" + config.getMaxPlayersPerTeam());
        player.sendMessage("[Team] Type 'ready' when your team is ready, or '-' to disband.");

        
        while (player.isConnected()) {
            String input = player.readMessage();
            if (input == null || input.trim().equals("-")) {
                
                teamLobbies.remove(teamName);
                for (Player p : lobby.players) {
                    if (p != player) {
                        p.sendMessage("[Team] Team '" + teamName + "' has been disbanded by the creator.");
                        p.setTeamName(null);
                    }
                }
                player.setTeamName(null);
                player.sendMessage("[Team] Team disbanded.");
                return;
            }

            if (input.trim().equalsIgnoreCase("ready")) {
                if (lobby.players.size() < config.getMinPlayersPerTeam()) {
                    player.sendMessage("[Error] Need at least " + config.getMinPlayersPerTeam() + " players. Current: " + lobby.players.size());
                    continue;
                }

                
                String category = chooseCategory();
                if (category == null) { continue; }
                lobby.category = category;

                String difficulty = chooseDifficulty();
                if (difficulty == null) { continue; }
                lobby.difficulty = difficulty;

                int available = questionBank.getAvailableCount(category, difficulty);
                if (available == 0) {
                    player.sendMessage("[Error] No questions available for this combination.");
                    continue;
                }

                player.sendMessage("How many questions? (1-" + available + "): ");
                String numStr = player.readMessage();
                if (numStr == null || numStr.trim().equals("-")) continue;
                try {
                    lobby.numQuestions = Integer.parseInt(numStr.trim());
                    if (lobby.numQuestions < 1 || lobby.numQuestions > available) {
                        player.sendMessage("[Error] Invalid number.");
                        continue;
                    }
                } catch (NumberFormatException e) {
                    player.sendMessage("[Error] Invalid number.");
                    continue;
                }

                lobby.ready = true;
                player.sendMessage("[Team] Team '" + teamName + "' is ready! Waiting for opponent team...");

                
                for (Player p : lobby.players) {
                    if (p != player) {
                        p.sendMessage("[Team] Your team is now ready! Category: " + category + ", Difficulty: " + difficulty + ", Questions: " + lobby.numQuestions);
                        p.sendMessage("[Team] Waiting for opponent team...");
                    }
                }

                
                waitForOpponent(lobby);
                return;
            }

            
            player.sendMessage("[Team] Current members (" + lobby.players.size() + "/" + config.getMaxPlayersPerTeam() + "): ");
            for (Player p : lobby.players) {
                player.sendMessage("  - " + p.getUsername());
            }
            player.sendMessage("Type 'ready' when ready, or '-' to disband.");
        }
    }

    private void waitForOpponent(TeamLobby lobby) throws IOException {
        long startWait = System.currentTimeMillis();
        long maxWait = 300000; 

        while (player.isConnected() && (System.currentTimeMillis() - startWait) < maxWait) {
            
            if (lobby.opponentTeamName == null) {
                synchronized (teamLobbies) {
                    for (Map.Entry<String, TeamLobby> entry : teamLobbies.entrySet()) {
                        TeamLobby other = entry.getValue();
                        if (other != lobby && other.ready && other.opponentTeamName == null
                                && other.players.size() == lobby.players.size()) {
                            lobby.opponentTeamName = other.teamName;
                            other.opponentTeamName = lobby.teamName;
                            lobby.isHost = true; 
                            break;
                        }
                    }
                }
            }

            if (lobby.opponentTeamName != null) {
                if (lobby.isHost) {
                    
                    
                    try { Thread.sleep(4000); } catch (InterruptedException e) {}

                    TeamLobby opponentLobby = teamLobbies.get(lobby.opponentTeamName);
                    if (opponentLobby != null) {
                        
                        for (Player p : lobby.players)
                            p.sendMessage("[Team] Opponent found: " + opponentLobby.teamName + "! Game starting...");
                        for (Player p : opponentLobby.players)
                            p.sendMessage("[Team] Matched against: " + lobby.teamName + "! Game starting...");

                        List<Question> questions = questionBank.getQuestions(lobby.category, lobby.difficulty, lobby.numQuestions);
                        TeamGameSession gameSession = new TeamGameSession(
                                lobby.teamName, lobby.players,
                                opponentLobby.teamName, opponentLobby.players,
                            questions, config, scoreManager
                        );
                        gameSession.start();

                        
                        teamLobbies.remove(lobby.teamName);
                        teamLobbies.remove(opponentLobby.teamName);
                        for (Player p : lobby.players) p.setTeamName(null);
                        for (Player p : opponentLobby.players) p.setTeamName(null);
                        return;
                    }
                } else {
                    
                    player.sendMessage("[Team] Matched with opponent! Waiting for game to start...");
                    while (teamLobbies.containsKey(lobby.teamName) && player.isConnected()) {
                        try { Thread.sleep(500); } catch (InterruptedException e) { break; }
                    }
                    player.setTeamName(null);
                    return;
                }
            }

            try {
                player.getSocket().setSoTimeout(3000);
                String input = player.readMessage();
                player.getSocket().setSoTimeout(0);
                if (input != null && input.trim().equals("-")) {
                    lobby.ready = false;
                    teamLobbies.remove(lobby.teamName);
                    for (Player p : lobby.players) {
                        p.sendMessage("[Team] Team disbanded while waiting for opponent.");
                        p.setTeamName(null);
                    }
                    return;
                }
            } catch (java.net.SocketTimeoutException e) {
                try { player.getSocket().setSoTimeout(0); } catch (Exception ex) {}
            }
        }

        player.sendMessage("[Team] Timed out waiting for opponent. Returning to menu.");
        teamLobbies.remove(lobby.teamName);
        for (Player p : lobby.players) p.setTeamName(null);
    }

    private void joinTeam() throws IOException {
        
        List<String> availableTeams = new ArrayList<>();
        for (Map.Entry<String, TeamLobby> entry : teamLobbies.entrySet()) {
            TeamLobby lobby = entry.getValue();
            if (!lobby.ready && lobby.players.size() < config.getMaxPlayersPerTeam()) {
                availableTeams.add(entry.getKey());
            }
        }

        if (availableTeams.isEmpty()) {
            player.sendMessage("[Team] No teams available to join right now.");
            return;
        }

        player.sendMessage("\nAvailable teams to join:");
        for (int i = 0; i < availableTeams.size(); i++) {
            TeamLobby lobby = teamLobbies.get(availableTeams.get(i));
            player.sendMessage("  " + (i + 1) + ". " + availableTeams.get(i) +
                    " (" + lobby.players.size() + "/" + config.getMaxPlayersPerTeam() + " players, creator: " + lobby.creatorUsername + ")");
        }

        player.sendMessage("\nEnter team name to join (or '-' to go back): ");
        String teamName = player.readMessage();
        if (teamName == null || teamName.trim().equals("-")) return;
        teamName = teamName.trim();

        TeamLobby lobby = teamLobbies.get(teamName);
        if (lobby == null) {
            player.sendMessage("[Error] Team '" + teamName + "' not found.");
            return;
        }

        if (lobby.ready) {
            player.sendMessage("[Error] Team '" + teamName + "' is already ready and waiting for an opponent.");
            return;
        }

        if (lobby.players.size() >= config.getMaxPlayersPerTeam()) {
            player.sendMessage("[Error] Team '" + teamName + "' is full.");
            return;
        }

        
        lobby.players.add(player);
        player.setTeamName(teamName);

        
        for (Player p : lobby.players) {
            if (p != player) {
                p.sendMessage("[Team] " + player.getUsername() + " joined the team! (" + lobby.players.size() + "/" + config.getMaxPlayersPerTeam() + ")");
            }
        }

        player.sendMessage("[Team] You joined team '" + teamName + "'! (" + lobby.players.size() + "/" + config.getMaxPlayersPerTeam() + ")");
        player.sendMessage("[Team] Waiting for the team creator to start the game...");

        
        waitAsTeamMember(teamName);
    }

    private void waitAsTeamMember(String teamName) throws IOException {
        long startWait = System.currentTimeMillis();
        long maxWait = 600000; 

        while (player.isConnected() && (System.currentTimeMillis() - startWait) < maxWait) {
            TeamLobby lobby = teamLobbies.get(teamName);
            if (lobby == null) {
                
                player.setTeamName(null);
                return;
            }

            
            
            if (lobby.ready && lobby.opponentTeamName != null) {
                
                
                while (teamLobbies.containsKey(teamName) && player.isConnected()) {
                    try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
                }
                player.setTeamName(null);
                return;
            }

            try {
                player.getSocket().setSoTimeout(3000);
                String input = player.readMessage();
                player.getSocket().setSoTimeout(0);
                if (input != null && input.trim().equals("-")) {
                    
                    if (lobby != null) {
                        lobby.players.remove(player);
                        for (Player p : lobby.players) {
                            p.sendMessage("[Team] " + player.getUsername() + " left the team.");
                        }
                    }
                    player.setTeamName(null);
                    player.sendMessage("[Team] You left the team.");
                    return;
                }
            } catch (java.net.SocketTimeoutException e) {
                try { player.getSocket().setSoTimeout(0); } catch (Exception ex) {}
            }
        }

        player.sendMessage("[Team] Timed out waiting. Returning to menu.");
        player.setTeamName(null);
    }

    private void viewTeams() {
        if (teamLobbies.isEmpty()) {
            player.sendMessage("[Team] No teams currently active.");
            return;
        }

        player.sendMessage("\n--- Active Teams ---");
        for (Map.Entry<String, TeamLobby> entry : teamLobbies.entrySet()) {
            TeamLobby lobby = entry.getValue();
            String status = lobby.ready ? "READY (waiting for opponent)" : "FORMING";
            player.sendMessage("  " + entry.getKey() + " - " + lobby.players.size() + "/" + config.getMaxPlayersPerTeam() +
                    " players - " + status + " - Creator: " + lobby.creatorUsername);

            if (lobby.ready) {
                
                player.sendMessage("    Category: " + lobby.category + " | Difficulty: " + lobby.difficulty + " | Questions: " + lobby.numQuestions);
            }
        }

        
        boolean hasReadyTeams = teamLobbies.values().stream().anyMatch(l -> l.ready && l.opponentTeamName == null);
        if (hasReadyTeams && player.getTeamName() != null) {
            TeamLobby myTeam = teamLobbies.get(player.getTeamName());
            if (myTeam != null && myTeam.ready) {
                player.sendMessage("\nYour team '" + player.getTeamName() + "' can challenge a ready team.");
                player.sendMessage("Enter team name to challenge (or '-' to go back): ");
                try {
                    String target = player.readMessage();
                    if (target != null && !target.trim().equals("-")) {
                        challengeTeam(myTeam, target.trim());
                    }
                } catch (IOException e) {
                    
                }
            }
        }
    }

    private void challengeTeam(TeamLobby myTeam, String opponentName) {
        TeamLobby opponent = teamLobbies.get(opponentName);
        if (opponent == null) {
            player.sendMessage("[Error] Team '" + opponentName + "' not found.");
            return;
        }
        if (!opponent.ready) {
            player.sendMessage("[Error] Team '" + opponentName + "' is not ready yet.");
            return;
        }
        if (opponent.opponentTeamName != null) {
            player.sendMessage("[Error] Team '" + opponentName + "' already has an opponent.");
            return;
        }
        if (myTeam.players.size() != opponent.players.size()) {
            player.sendMessage("[Error] Teams must have equal number of players! Your team: " +
                    myTeam.players.size() + ", Opponent: " + opponent.players.size());
            return;
        }

        
        myTeam.opponentTeamName = opponentName;
        opponent.opponentTeamName = myTeam.teamName;
        
        myTeam.category = opponent.category;
        myTeam.difficulty = opponent.difficulty;
        myTeam.numQuestions = opponent.numQuestions;
        myTeam.ready = true;

        player.sendMessage("[Team] Challenge sent! The game will start shortly.");
    }

    

    private String chooseCategory() throws IOException {
        List<String> categories = questionBank.getCategories();
        player.sendMessage("\nAvailable categories:");
        for (int i = 0; i < categories.size(); i++) {
            player.sendMessage("  " + (i + 1) + ". " + categories.get(i));
        }
        player.sendMessage("  " + (categories.size() + 1) + ". Mixed (all categories)");
        player.sendMessage("Choose category (or '-' to go back): ");

        String input = player.readMessage();
        if (input == null || input.trim().equals("-")) return null;

        try {
            int choice = Integer.parseInt(input.trim());
            if (choice >= 1 && choice <= categories.size()) {
                return categories.get(choice - 1);
            } else if (choice == categories.size() + 1) {
                return "mixed";
            }
        } catch (NumberFormatException e) {
            
            for (String cat : categories) {
                if (cat.equalsIgnoreCase(input.trim())) return cat;
            }
            if (input.trim().equalsIgnoreCase("mixed")) return "mixed";
        }
        player.sendMessage("[Error] Invalid category choice.");
        return null;
    }

    private String chooseDifficulty() throws IOException {
        player.sendMessage("\nDifficulty levels:");
        player.sendMessage("  1. Easy");
        player.sendMessage("  2. Medium");
        player.sendMessage("  3. Hard");
        player.sendMessage("  4. Mixed (all difficulties)");
        player.sendMessage("Choose difficulty (or '-' to go back): ");

        String input = player.readMessage();
        if (input == null || input.trim().equals("-")) return null;

        switch (input.trim()) {
            case "1": case "easy": return "easy";
            case "2": case "medium": return "medium";
            case "3": case "hard": return "hard";
            case "4": case "mixed": return "mixed";
            default:
                player.sendMessage("[Error] Invalid difficulty choice.");
                return null;
        }
    }

    public static Map<String, TeamLobby> getTeamLobbies() {
        return teamLobbies;
    }
}
