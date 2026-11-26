package test;

import ie.tus.carpark.Database;
import ie.tus.carpark.PasswordUtil;
import ie.tus.carpark.UserRepository;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;
import static org.junit.Assume.assumeTrue;

public class UserRepositoryTest {
    @Test
    public void registrationSavesRoleAndAllowsLogin() throws Exception {
        requireMySql();
        String username = newTestUsername();
        char[] password = "repository-test-password".toCharArray();
        String hash = PasswordUtil.hashPassword(password);

        UserRepository.register(username, hash, "student");
        try {
            try (var connection = Database.getConnection();
                 var statement = connection.prepareStatement(
                         "SELECT role FROM users WHERE username = ?")) {
                statement.setString(1, username);
                try (var result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals("student", result.getString("role"));
                }
            }

            assertTrue(UserRepository.login(username, password));
            assertFalse(UserRepository.login(username, "wrong-password".toCharArray()));
        } finally {
            try (var connection = Database.getConnection();
                 var statement = connection.prepareStatement(
                         "DELETE FROM users WHERE username = ?")) {
                statement.setString(1, username);
                statement.executeUpdate();
            }
        }
    }

    @Test
    public void loginRejectsUnknownUsername() throws Exception {
        requireMySql();

        assertFalse(UserRepository.login(newTestUsername(), "test-password".toCharArray()));
    }

    @Test
    public void registrationSavesTrimmedEmailAndStillAllowsLogin() throws Exception {
        requireMySql();
        String username = newTestUsername();
        char[] password = "repository-test-password".toCharArray();
        String hash = PasswordUtil.hashPassword(password);
        try {
            UserRepository.register(username, hash, "student", " student@example.com ");
            try (var connection = Database.getConnection();
                 var statement = connection.prepareStatement(
                         "SELECT email FROM users WHERE username = ?")) {
                statement.setString(1, username);
                try (var result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals("student@example.com", result.getString("email"));
                }
            }
            assertTrue(UserRepository.login(username, password));
        } finally {
            deleteTestUser(username);
        }
    }

    @Test
    public void registrationRejectsMissingOrInvalidEmail() throws Exception {
        requireMySql();
        String username = newTestUsername();
        String hash = PasswordUtil.hashPassword("repository-test-password".toCharArray());
        try {
            for (String email : new String[] {null, "", " ", "invalid-email"}) {
                assertThrows(IllegalArgumentException.class, () ->
                        UserRepository.register(username, hash, "student", email));
            }
            try (var connection = Database.getConnection();
                 var statement = connection.prepareStatement(
                         "SELECT COUNT(*) FROM users WHERE username = ?")) {
                statement.setString(1, username);
                try (var result = statement.executeQuery()) {
                    assertTrue(result.next());
                    assertEquals(0, result.getInt(1));
                }
            }
        } finally {
            deleteTestUser(username);
        }
    }

    private static void deleteTestUser(String username) throws Exception {
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement("DELETE FROM users WHERE username = ?")) {
            statement.setString(1, username);
            statement.executeUpdate();
        }
    }

    private static void requireMySql() {
        String password = System.getenv("MYSQL_APP_PASSWORD");
        assumeTrue("MYSQL_APP_PASSWORD is required", password != null && !password.isBlank());
    }

    private static String newTestUsername() {
        return "test_" + UUID.randomUUID().toString().substring(0, 8);
    }
}
