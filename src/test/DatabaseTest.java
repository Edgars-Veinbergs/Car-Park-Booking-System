package test;

import ie.tus.carpark.Database;
import java.sql.SQLException;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;

public class DatabaseTest {
    @Test
    public void missingPasswordReportsConfigurationError() {
        assumeFalse("MySQL password is configured", hasPassword());

        SQLException error = assertThrows(SQLException.class, Database::getConnection);

        assertEquals("MYSQL_APP_PASSWORD is not configured", error.getMessage());
    }

    @Test
    public void configuredConnectionCanRunQuery() throws SQLException {
        assumeTrue("MYSQL_APP_PASSWORD is required for the MySQL test", hasPassword());

        try (var connection = Database.getConnection();
             var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT 1")) {
            assertTrue(result.next());
            assertEquals(1, result.getInt(1));
        }
    }

    private static boolean hasPassword() {
        String password = System.getenv("MYSQL_APP_PASSWORD");
        return password != null && !password.isBlank();
    }
}
