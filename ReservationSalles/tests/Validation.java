import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.Arrays;
import java.util.concurrent.*;

class Validation {
    public static void main(String[] args) throws Exception {
        Process server = new ProcessBuilder("java", "-jar", "ReservationSalles.jar", "serveur")
                .redirectErrorStream(true).start();
        var workers = Executors.newFixedThreadPool(2);
        try {
            try (var reader = server.inputReader()) {
                require(reader.readLine().contains("5000"), "Démarrage du serveur");
                try (var admin = new ReservationClient(); var sara = new ReservationClient();
                     var yassine = new ReservationClient()) {
                    require(!sara.send("login", "sara@demo.ma", "incorrect").success(), "Rejet du mot de passe");
                    ok(admin, "login", "admin@demo.ma", "admin123");
                    ok(sara, "login", "sara@demo.ma", "sara123");
                    ok(yassine, "login", "yassine@demo.ma", "yassine123");
                    require(!sara.send("salleAjouter", "", "Test", "Cours", "10", "true").success(), "Droits");
                    ok(admin, "salleAjouter", "", "Test", "Cours", "10", "true");
                    String id = Arrays.stream(ok(admin, "salles").rows()).filter(row -> row[1].equals("Test"))
                            .findFirst().orElseThrow()[0];
                    ok(admin, "salleModifier", id, "Test", "Cours", "20", "false");
                    ok(admin, "salleSupprimer", id);

                    var start = new CountDownLatch(1);
                    var first = workers.submit(() -> reserve(sara, start, "09:00", "10:00"));
                    var second = workers.submit(() -> reserve(yassine, start, "09:30", "10:30"));
                    start.countDown();
                    var a = first.get(15, TimeUnit.SECONDS);
                    var b = second.get(15, TimeUnit.SECONDS);
                    require(a.success() != b.success(), "Deux créneaux concurrents : " + a + " / " + b);
                    require((a.success() ? b : a).message().contains("indisponible"), "Message de conflit");
                    var winner = a.success() ? sara : yassine;
                    var loser = a.success() ? yassine : sara;
                    String reservation = ok(winner, "reservations").rows()[0][0];
                    require(ok(loser, "reservations").rows().length == 0, "Visibilité des réservations");
                    require(!loser.send("annuler", reservation).success(), "Protection de la réservation");
                    ok(winner, "modifier", reservation, "1", "2030-01-10", "10:30", "11:00", "Modifié");
                    ok(loser, "ajouter", "", "1", "2030-01-10", "10:00", "10:30", "Créneau adjacent");
                    ok(winner, "annuler", reservation);
                    ok(loser, "ajouter", "", "1", "2030-01-10", "10:30", "11:00", "Créneau libéré");
                    String[][] rows = ok(admin, "reservations").rows();
                    require(rows.length == 3, "Historique");
                    Path csv = Path.of("test.csv");
                    Path binary = Path.of("test.bin");
                    ReservationFiles.csv(csv, rows);
                    ReservationFiles.save(binary, rows);
                    require(Files.readString(csv).contains("Créneau libéré"), "CSV");
                    require(Arrays.deepEquals(rows, ReservationFiles.read(binary)), "Sauvegarde binaire");
                    require(Files.readString(Path.of("logs.txt")).contains("annuler"), "Journal");

                    server.destroy();
                    require(server.waitFor(8, TimeUnit.SECONDS), "Arrêt serveur");
                    try {
                        admin.send("salles");
                        throw new AssertionError("La connexion aurait dû être perdue");
                    } catch (IOException expected) {
                        System.out.println("Perte de connexion détectée");
                    }
                }
            }
            verifyDatabase();
            System.out.println("Validation réussie");
        } finally {
            server.destroyForcibly();
            workers.shutdownNow();
        }
    }

    private static void verifyDatabase() throws Exception {
        String insert = """
                INSERT INTO Reservation(idUtilisateur,idSalle,jour,heureDebut,heureFin,motif,statut)
                VALUES (2,1,DATE '2030-02-01',TIME '09:00:00',TIME '10:00:00','Test JDBC','ACTIVE')
                """;
        try (var first = DatabaseConnection.open(); var second = DatabaseConnection.open();
             var a = first.createStatement(); var b = second.createStatement()) {
            first.setAutoCommit(false);
            a.executeUpdate(insert);
            var executor = Executors.newSingleThreadExecutor();
            try {
                Future<String> conflict = executor.submit(() -> {
                    try {
                        b.executeUpdate(insert);
                        return "accepté";
                    } catch (SQLException e) {
                        return e.getSQLState();
                    }
                });
                Thread.sleep(250);
                require(!conflict.isDone(), "Verrou de base de données");
                first.commit();
                require("45000".equals(conflict.get(8, TimeUnit.SECONDS)), "Contrôle SQL de concurrence");
            } finally {
                executor.shutdownNow();
            }
        }
    }

    private static Response reserve(ReservationClient client, CountDownLatch start, String from, String to)
            throws Exception {
        start.await();
        return client.send("ajouter", "", "1", "2030-01-10", from, to, "Test concurrent");
    }

    private static Response ok(ReservationClient client, String operation, String... parameters) throws Exception {
        Response response = client.send(operation, parameters);
        require(response.success(), operation + " : " + response.message());
        return response;
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        System.out.println(label.split(" : ")[0] + " OK");
    }
}
