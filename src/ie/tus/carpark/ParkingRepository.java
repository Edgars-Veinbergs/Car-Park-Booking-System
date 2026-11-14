package ie.tus.carpark;

import java.sql.SQLException;

final class ParkingRepository {
    enum Access { AVAILABLE, UNAVAILABLE, NOT_ELIGIBLE }

    private ParkingRepository() {}

    static Access checkAccess(String username, String bayId) throws SQLException {
        String sql = """
                SELECT u.role, COALESCE(s.available, TRUE) AS available
                FROM users u
                LEFT JOIN parking_bay_status s ON s.bay_id = ?
                WHERE u.username = ?
                """;

        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, bayId);
            statement.setString(2, username);
            statement.setQueryTimeout(5);

            try (var row = statement.executeQuery()) {
                if (!row.next()) {
                    return Access.NOT_ELIGIBLE;
                }
                String role = row.getString("role");
                boolean student = "student".equalsIgnoreCase(role);
                boolean staff = "staff".equalsIgnoreCase(role);
                boolean admin = "admin".equalsIgnoreCase(role);

                boolean eligible = admin
                        || (student && bayId.startsWith("STUDENT-"))
                        || (staff && bayId.startsWith("STAFF-"))
                        || ((student || staff) && bayId.startsWith("SHARED-"));
                
                if (!eligible) {
                    return Access.NOT_ELIGIBLE;
                }
                return row.getBoolean("available") ? Access.AVAILABLE : Access.UNAVAILABLE;
            }
        }
    }
}
