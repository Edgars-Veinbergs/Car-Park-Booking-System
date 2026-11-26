package ie.tus.carpark;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.ResultSet; 
import java.util.Arrays;

public class UserRepository {

	public static boolean login(
	        String username, char[] password)
	        throws Exception {

	    String sql =
	        "SELECT password_hash FROM users " +
	        "WHERE username = ?";

	    try (Connection conn =
	            Database.getConnection();
	         PreparedStatement stmt =
	            conn.prepareStatement(sql)) {

	        stmt.setString(1, username);

	        try (ResultSet rs = stmt.executeQuery()) {

	            if (rs.next()) {
	                String storedHash =
	                    rs.getString("password_hash");

	                return PasswordUtil.verifyPassword(
	                    password, storedHash
	                );
	            }
	        }
	    }

	    return false;
	}
	
    public static void register(String username, String passwordHash, String role)
            throws SQLException {
        insertUser(username, passwordHash, role, null);
    }

    public static void register(
            String username, String passwordHash, String role, String email)
            throws SQLException {
        insertUser(username, passwordHash, role, normalizeRegistrationEmail(email));
    }

    static String normalizeRegistrationEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Enter your email address.");
        }
        String normalized = email.trim();
        if (normalized.length() > 254 || normalized.chars().anyMatch(Character::isWhitespace)
                || !normalized.matches("[^@]+@[^@]+[.][^@]+")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        return normalized;
    }

    private static void insertUser(
            String username, String passwordHash, String role, String email)
            throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, role, email) VALUES (?, ?, ?, ?)";

        try (Connection connection = Database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, passwordHash);
            statement.setString(3, role);
            statement.setString(4, email);
            statement.executeUpdate();
        }
    }
}