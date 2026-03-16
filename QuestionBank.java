import java.io.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages the questions bank - loads from file and provides filtered queries.
 */
public class QuestionBank {
    private List<Question> questions = new ArrayList<>();

    public QuestionBank(String filePath) {
        loadQuestions(filePath);
    }

    private void loadQuestions(String filePath) {
        try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
            String line;
            int lineNum = 0;
            while ((line = br.readLine()) != null) {
                lineNum++;
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\|");
                if (parts.length == 7) {
                    String text = parts[0].trim();
                    String category = parts[1].trim();
                    String difficulty = parts[2].trim();
                    String[] choices = { parts[3].trim(), parts[4].trim(), parts[5].trim(), parts[6].trim().split("\\|")[0] };

                    // The correct answer is always "A" in our file format (first choice is correct)
                    // but we'll parse the last field properly
                    // Format: question|category|difficulty|choiceA|choiceB|choiceC|choiceD|correctLetter
                    // We have 7 parts split by |, but actually we need 8
                    // Let's re-check - we have 7 fields after split which means 8 parts expected
                    questions.add(new Question(text, category, difficulty, choices, "A"));
                } else if (parts.length >= 8) {
                    String text = parts[0].trim();
                    String category = parts[1].trim();
                    String difficulty = parts[2].trim();
                    String[] choices = { parts[3].trim(), parts[4].trim(), parts[5].trim(), parts[6].trim() };
                    String correct = parts[7].trim();
                    questions.add(new Question(text, category, difficulty, choices, correct));
                } else {
                    System.out.println("[QuestionBank] Skipping malformed line " + lineNum + ": " + line);
                }
            }
            // Shuffle choices for each question so the answer isn't always A
            shuffleChoices();
            System.out.println("[QuestionBank] Loaded " + questions.size() + " questions.");
        } catch (IOException e) {
            System.out.println("[QuestionBank] Error loading questions: " + e.getMessage());
        }
    }

    private void shuffleChoices() {
        Random rand = new Random();
        for (int q = 0; q < questions.size(); q++) {
            Question orig = questions.get(q);
            String[] origChoices = orig.getChoices();
            String correctText = origChoices[letterToIndex(orig.getCorrectAnswer())];

            // Create indexed list and shuffle
            List<String> choiceList = new ArrayList<>(Arrays.asList(origChoices));
            Collections.shuffle(choiceList, rand);

            // Find new position of correct answer
            int newIndex = choiceList.indexOf(correctText);
            String newCorrectLetter = indexToLetter(newIndex);

            questions.set(q, new Question(orig.getText(), orig.getCategory(), orig.getDifficulty(),
                    choiceList.toArray(new String[0]), newCorrectLetter));
        }
    }

    private int letterToIndex(String letter) {
        switch (letter.toUpperCase()) {
            case "A": return 0;
            case "B": return 1;
            case "C": return 2;
            case "D": return 3;
            default: return 0;
        }
    }

    private String indexToLetter(int index) {
        switch (index) {
            case 0: return "A";
            case 1: return "B";
            case 2: return "C";
            case 3: return "D";
            default: return "A";
        }
    }

    public List<String> getCategories() {
        return questions.stream()
                .map(Question::getCategory)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public List<Question> getQuestions(String category, String difficulty, int count) {
        List<Question> filtered = questions.stream()
                .filter(q -> category == null || category.equalsIgnoreCase("mixed") || q.getCategory().equalsIgnoreCase(category))
                .filter(q -> difficulty == null || difficulty.equalsIgnoreCase("mixed") || q.getDifficulty().equalsIgnoreCase(difficulty))
                .collect(Collectors.toList());

        Collections.shuffle(filtered);
        return filtered.subList(0, Math.min(count, filtered.size()));
    }

    public int getAvailableCount(String category, String difficulty) {
        return (int) questions.stream()
                .filter(q -> category == null || category.equalsIgnoreCase("mixed") || q.getCategory().equalsIgnoreCase(category))
                .filter(q -> difficulty == null || difficulty.equalsIgnoreCase("mixed") || q.getDifficulty().equalsIgnoreCase(difficulty))
                .count();
    }
}
