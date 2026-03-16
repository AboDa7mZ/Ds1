import java.io.*;
import java.util.*;

/**
 * Manages user authentication - login and registration.
 * Stores user data in users.txt with format: username,password,name
 */
public class AuthManager {
    private final String filePath;
    // Map of username -> [password, name]
    private final Map<String, String[]> users = new HashMap<>();

    public AuthManager(String filePath) {
        this.filePath = filePath;
        loadUsers();
    }

    private synchronized void loadUsers() {
        users.clear();
        try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split(",", 3);
                if (parts.length == 3) {
                    users.put(parts[0].trim(), new String[]{parts[1].trim(), parts[2].trim()});
                }
            }
            System.out.println("[Auth] Loaded " + users.size() + " users.");
        } catch (IOException e) {
            System.out.println("[Auth] Warning: Could not load users file. " + e.getMessage());
        }
    }

    /**
     * Attempts to login a user.
     * @return null on success, or error message string
     */
    public synchronized String login(String username, String password) {
        if (!users.containsKey(username)) {
            return "404 ERROR: Username '" + username + "' not found. Please register first.";
        }
        String[] data = users.get(username);
        if (!data[0].equals(password)) {
            return "401 ERROR: Unauthorized - incorrect password.";
        }
        return null; // success
    }

    /**
     * Gets the display name for a user.
     */
    public synchronized String getName(String username) {
        String[] data = users.get(username);
        return data != null ? data[1] : username;
    }

    /**
     * Attempts to register a new user.
     * @return null on success, or error message string
     */
    public synchronized String register(String name, String username, String password) {
        if (username == null || username.trim().isEmpty()) {
            return "ERROR: Username cannot be empty.";
        }
        if (password == null || password.trim().isEmpty()) {
            return "ERROR: Password cannot be empty.";
        }
        if (name == null || name.trim().isEmpty()) {
            return "ERROR: Name cannot be empty.";
        }
        if (users.containsKey(username)) {
            return "409 ERROR: Username '" + username + "' is already taken. Please choose a different username.";
        }
        users.put(username, new String[]{password, name});
        saveUsers();
        return null; // success
    }

    private synchronized void saveUsers() {
        try (PrintWriter pw = new PrintWriter(new FileWriter(filePath))) {
            for (Map.Entry<String, String[]> entry : users.entrySet()) {
                pw.println(entry.getKey() + "," + entry.getValue()[0] + "," + entry.getValue()[1]);
            }
        } catch (IOException e) {
            System.out.println("[Auth] Error saving users: " + e.getMessage());
        }
    }

    public synchronized boolean userExists(String username) {
        return users.containsKey(username);
    }
}
