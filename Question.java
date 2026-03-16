/**
 * Represents a trivia question with category, difficulty, choices, and correct answer.
 */
public class Question {
    private String text;
    private String category;
    private String difficulty;
    private String[] choices;
    private String correctAnswer; // "A", "B", "C", or "D"

    public Question(String text, String category, String difficulty, String[] choices, String correctAnswer) {
        this.text = text;
        this.category = category;
        this.difficulty = difficulty;
        this.choices = choices;
        this.correctAnswer = correctAnswer.toUpperCase();
    }

    public String getText() { return text; }
    public String getCategory() { return category; }
    public String getDifficulty() { return difficulty; }
    public String[] getChoices() { return choices; }
    public String getCorrectAnswer() { return correctAnswer; }

    public int getPoints() {
        switch (difficulty.toLowerCase()) {
            case "easy": return 10;
            case "medium": return 20;
            case "hard": return 30;
            default: return 10;
        }
    }

    public String getFormattedQuestion(int questionNumber) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n========================================\n");
        sb.append("Question ").append(questionNumber).append(" [").append(category).append(" - ").append(difficulty).append("] (").append(getPoints()).append(" pts)\n");
        sb.append("========================================\n");
        sb.append(text).append("\n\n");
        String[] labels = {"A", "B", "C", "D"};
        for (int i = 0; i < choices.length && i < 4; i++) {
            sb.append("  ").append(labels[i]).append(") ").append(choices[i]).append("\n");
        }
        sb.append("========================================\n");
        return sb.toString();
    }

    public boolean isCorrect(String answer) {
        if (answer == null) return false;
        return correctAnswer.equalsIgnoreCase(answer.trim());
    }
}
