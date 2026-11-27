import java.sql.*;
import org.h2.api.Trigger;

public final class ReservationConflict implements Trigger {
    public void fire(Connection connection, Object[] oldRow, Object[] row) throws SQLException {
        if (!"ACTIVE".equals(row[7])) {
            return;
        }

        String[][] room = DatabaseConnection.query(connection,
                "SELECT id FROM Salle WHERE id=? AND disponible=TRUE FOR UPDATE", row[2]);
        if (room.length == 0) {
            throw new SQLException("Salle indisponible.", "45000");
        }

        String[][] conflicts = DatabaseConnection.query(connection, """
                SELECT id FROM Reservation
                WHERE idSalle=? AND jour=? AND heureDebut<? AND heureFin>?
                AND statut='ACTIVE' AND id<>?
                """, row[2], row[3], row[5], row[4], row[0]);
        if (conflicts.length > 0) {
            throw new SQLException("Salle indisponible sur ce créneau.", "45000");
        }
    }
}
