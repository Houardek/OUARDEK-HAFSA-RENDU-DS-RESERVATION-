import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;

final class ReservationService {
    private int userId;
    private boolean admin;
    private String user = "anonyme";

    String user() {
        return user;
    }

    Response handle(Request request) throws SQLException {
        String[] args = request.arguments();
        try (var connection = DatabaseConnection.open()) {
            if ("login".equals(request.operation())) {
                userId = 0;
                admin = false;
                user = "anonyme";
                String[][] rows = DatabaseConnection.query(connection, """
                        SELECT id, nom, role FROM Utilisateur
                        WHERE email=? AND motDePasse=RAWTOHEX(HASH('SHA-256', STRINGTOUTF8(?)))
                        """, args[0].trim(), args[1]);
                if (rows.length == 0) {
                    return new Response(false, "Email ou mot de passe incorrect.", null);
                }
                userId = Integer.parseInt(rows[0][0]);
                user = rows[0][1];
                admin = "ADMIN".equals(rows[0][2]);
                return new Response(true, "Connexion réussie.", rows);
            }
            if (userId == 0) {
                return new Response(false, "Connectez-vous d’abord.", null);
            }
            return switch (request.operation()) {
                case "salles" -> rows(DatabaseConnection.query(connection,
                        "SELECT id, nom, type, capacite, disponible FROM Salle ORDER BY id"));
                case "reservations" -> rows(DatabaseConnection.query(connection, """
                        SELECT r.id, s.id, s.nom, u.nom, r.jour, r.heureDebut, r.heureFin, r.motif, r.statut
                        FROM Reservation r JOIN Salle s ON r.idSalle=s.id
                        JOIN Utilisateur u ON r.idUtilisateur=u.id
                        WHERE (? OR r.idUtilisateur=?) ORDER BY r.jour, r.heureDebut, r.id
                        """, admin, userId));
                case "ajouter", "modifier" -> saveReservation(connection, request.operation(), args);
                case "annuler" -> changed(DatabaseConnection.update(connection, """
                        UPDATE Reservation SET statut='ANNULEE'
                        WHERE id=? AND statut='ACTIVE' AND (? OR idUtilisateur=?)
                        """, Integer.parseInt(args[0]), admin, userId));
                case "salleAjouter", "salleModifier", "salleSupprimer" -> saveRoom(connection, request.operation(), args);
                default -> new Response(false, "Opération inconnue.", null);
            };
        }
    }

    private Response saveReservation(Connection connection, String operation, String[] args) throws SQLException {
        int room = Integer.parseInt(args[1]);
        LocalDate date = LocalDate.parse(args[2]);
        LocalTime start = LocalTime.parse(args[3]).withNano(0);
        LocalTime end = LocalTime.parse(args[4]).withNano(0);
        String reason = args[5].strip();
        if (!start.isBefore(end) || reason.isEmpty()) {
            return new Response(false, "Vérifiez les heures et le motif.", null);
        }

        if ("ajouter".equals(operation)) {
            return changed(DatabaseConnection.update(connection, """
                    INSERT INTO Reservation(idUtilisateur,idSalle,jour,heureDebut,heureFin,motif,statut)
                    VALUES (?,?,?,?,?,?,'ACTIVE')
                    """, userId, room, date, start, end, reason));
        }
        return changed(DatabaseConnection.update(connection, """
                UPDATE Reservation SET idSalle=?, jour=?, heureDebut=?, heureFin=?, motif=?
                WHERE id=? AND statut='ACTIVE' AND (? OR idUtilisateur=?)
                """, room, date, start, end, reason, Integer.parseInt(args[0]), admin, userId));
    }

    private Response saveRoom(Connection connection, String operation, String[] args) throws SQLException {
        if (!admin) {
            return new Response(false, "Accès administrateur requis.", null);
        }
        if ("salleSupprimer".equals(operation)) {
            return changed(DatabaseConnection.update(connection, "DELETE FROM Salle WHERE id=?", Integer.parseInt(args[0])));
        }
        String name = args[1].strip();
        String type = args[2].strip();
        int capacity = Integer.parseInt(args[3]);
        boolean available = Boolean.parseBoolean(args[4]);
        if (name.isEmpty() || type.isEmpty() || capacity < 1) {
            return new Response(false, "Renseignez le nom, le type et une capacité positive.", null);
        }
        if ("salleAjouter".equals(operation)) {
            return changed(DatabaseConnection.update(connection,
                    "INSERT INTO Salle(nom,type,capacite,disponible) VALUES (?,?,?,?)", name, type, capacity, available));
        }
        return changed(DatabaseConnection.update(connection,
                "UPDATE Salle SET nom=?, type=?, capacite=?, disponible=? WHERE id=?",
                name, type, capacity, available, Integer.parseInt(args[0])));
    }

    private Response rows(String[][] rows) {
        return new Response(true, "OK", rows);
    }

    private Response changed(int count) {
        return count == 1 ? new Response(true, "Opération enregistrée.", null)
                : new Response(false, "Élément introuvable ou opération interdite.", null);
    }
}
