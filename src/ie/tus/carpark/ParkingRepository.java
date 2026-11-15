package ie.tus.carpark;

import java.sql.SQLException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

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
                if (!canUseBay(row.getString("role"), bayId)) {
                    return Access.NOT_ELIGIBLE;
                }
                return row.getBoolean("available") ? Access.AVAILABLE : Access.UNAVAILABLE;
            }
        }
    }

    static List<String> availableBays(String username, List<String> bayIds) throws SQLException {
        if (bayIds.isEmpty()) return List.of();

        String placeholders = String.join(", ", Collections.nCopies(bayIds.size(), "?"));
        String sql = """
                SELECT u.role, s.bay_id
                FROM users u
                LEFT JOIN parking_bay_status s
                    ON s.available = FALSE AND s.bay_id IN (%s)
                WHERE u.username = ?
                """.formatted(placeholders);
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < bayIds.size(); i++) {
                statement.setString(i + 1, bayIds.get(i));
            }
            statement.setString(bayIds.size() + 1, username);
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return List.of();
                String role = rows.getString("role");
                var unavailable = new HashSet<String>();
                do {
                    unavailable.add(rows.getString("bay_id"));
                } while (rows.next());
                return bayIds.stream()
                        .filter(id -> canUseBay(role, id) && !unavailable.contains(id))
                        .toList();
            }
        }
    }

    private static boolean canUseBay(String role, String bayId) {
        boolean student = "student".equalsIgnoreCase(role);
        boolean staff = "staff".equalsIgnoreCase(role);
        return "admin".equalsIgnoreCase(role)
                || (student && bayId.startsWith("STUDENT-"))
                || (staff && bayId.startsWith("STAFF-"))
                || ((student || staff) && bayId.startsWith("SHARED-"));
    }
}
