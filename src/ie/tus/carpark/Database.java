
package ie.tus.carpark;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Database {

    private static final String URL =
        "jdbc:mysql://localhost:3306/user_management";

    private static final String USER = "java_app";

    private static final String PASSWORD =
        System.getenv("MYSQL_APP_PASSWORD");

    public static Connection getConnection()
            throws SQLException {

        if (PASSWORD == null || PASSWORD.isBlank()) {
            throw new SQLException(
                "MYSQL_APP_PASSWORD is not configured");
        }

        return DriverManager.getConnection(
            URL, USER, PASSWORD
        );
    }
}
