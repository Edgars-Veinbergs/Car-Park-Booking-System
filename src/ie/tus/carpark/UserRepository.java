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
	
    public static void register(
            String username, String passwordHash, String role)
            throws SQLException {

        String sql =
            "INSERT INTO users " +
            "(username, password_hash, role) VALUES (?, ?, ?)";

        try (Connection conn =
                Database.getConnection();
             PreparedStatement stmt =
                conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            stmt.setString(2, passwordHash);
            stmt.setString(3, role);
            stmt.executeUpdate();
        }
    }
}
