# Multiplayer Trivia Game

## Overview
A client-server multiplayer trivia game built with Java Socket programming and multithreading. Supports single-player mode and team-vs-team multiplayer mode with timed questions, score tracking, and user authentication.

## Requirements
- **Java JDK**: 8 or higher (tested with JDK 8+)
- **OS**: Windows / macOS / Linux

## Project Structure
```
DS/
├── GameServer.java      # Main server application
├── GameClient.java      # Client application
├── ClientHandler.java   # Per-client thread handler (menu, game flow)
├── AuthManager.java     # User authentication (login/register)
├── QuestionBank.java    # Questions bank management
├── Question.java        # Question data model
├── GameSession.java     # Single-player game session
├── TeamGameSession.java # Team vs team game session
├── ScoreManager.java    # Score history tracking
├── GameConfig.java      # Configuration loader
├── Player.java          # Player state model
├── config.txt           # Game configuration
├── users.txt            # User credentials database
├── questions.txt        # Questions bank (MCQ)
├── scores.txt           # Score history
└── README.md            # This file
```

## How to Compile
Open a terminal/command prompt in the project directory and run:
```
javac *.java
```

## How to Run

### Step 1: Start the Server
```
java GameServer
```
The server will load all data files and listen on port 5000 (configurable in `config.txt`).

Optionally, specify a data directory:
```
java GameServer /path/to/data
```

### Step 2: Start Client(s)
In separate terminal windows, run:
```
java GameClient
```
Or specify host and port:
```
java GameClient localhost 5000
```

You can start multiple clients simultaneously (at least 4 supported).

## Game Flow

### 1. Authentication
- **Login**: Enter username and password
  - Wrong password → `401 ERROR: Unauthorized`
  - Username not found → `404 ERROR: Not found`
- **Register**: Enter name, username, and password
  - Username taken → `409 ERROR: Username already taken`

### 2. Main Menu
```
1. Single Player
2. Multiplayer (Teams)
3. View Score History
4. Quit
```
Press **`-`** at any time to quit the current action.

### 3. Single Player Mode
1. Choose a category (Geography, Math, Science, or Mixed)
2. Choose difficulty (Easy, Medium, Hard, or Mixed)
3. Choose number of questions
4. Answer timed MCQ questions (A/B/C/D)
5. View game summary with scores

### 4. Multiplayer (Team vs Team) Mode
1. **Create a team**: Name your team, wait for members to join
2. **Join a team**: Browse and join an available team
3. **View teams**: See all active teams and their status

**Team Game Flow:**
1. Team creator sets up: category, difficulty, number of questions
2. Creator marks team as "ready"
3. Another ready team challenges via "View teams"
4. Both teams must have **equal number of players**
5. Questions are broadcast to all players simultaneously
6. Each player answers individually, team scores are accumulated
7. Final summary shows winner and per-player details

## Configuration (config.txt)
```
minPlayersPerTeam=2       # Minimum players per team
maxPlayersPerTeam=4       # Maximum players per team
questionTimeSeconds=30    # Fallback/default question time
easyQuestionTimeSeconds=30
mediumQuestionTimeSeconds=20
hardQuestionTimeSeconds=15
port=5000                 # Server port
```

## Questions Bank (questions.txt)
Format: `Question|Category|Difficulty|ChoiceA|ChoiceB|ChoiceC|ChoiceD|CorrectLetter`

Example:
```
What is the capital of France?|Geography|easy|Paris|London|Berlin|Rome|A
```

## Scoring System
| Difficulty | Points |
|------------|--------|
| Easy       | 10 pts |
| Medium     | 20 pts |
| Hard       | 30 pts |

- Correct answer: Full points based on difficulty
- Wrong answer: 0 points
- Timeout (no answer): 0 points

## Timer Updates
Timer duration is based on question difficulty (easy/medium/hard from config).
The server broadcasts remaining time warnings at checkpoint times (for example, 30s, 15s, 10s, 5s, 4s, 3s, 2s, 1s when duration is 30s).

## Error Handling
- Invalid/malformed inputs are rejected with appropriate messages
- Client disconnection mid-game is handled gracefully
- Duplicate login prevention (same user can't login twice)
- Team validation (equal size, unique names) before game starts

## Design Decisions & Assumptions
1. **Team formation**: Min 2, max 4 players per team (configurable). Equal team sizes required.
2. **Questions shuffle**: Answer choices are randomized on server startup to prevent memorization.
3. **Single attempt**: Each player gets one answer per question. First answer is final.
4. **Score persistence**: Scores are saved to file after each game.
5. **Concurrent support**: Server uses thread pool to handle multiple simultaneous clients.
6. **Quit mechanism**: Pressing '-' at any prompt returns to previous menu or exits.
7. **Case insensitive**: Answers 'a', 'A' are treated the same.

## Submission Note
For a complete write-up of implementation decisions, assumptions, trade-offs, and submission checklist, see `DECISIONS_AND_ASSUMPTIONS.md`.
