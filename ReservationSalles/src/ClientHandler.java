import java.io.*;
import java.net.Socket;
import java.nio.file.*;
import java.sql.SQLException;
import java.time.LocalDateTime;

final class ClientHandler implements Runnable {
    private final Socket socket;

    ClientHandler(Socket socket) {
        this.socket = socket;
    }

    public void run() {
        var service = new ReservationService();
        try (socket; var output = new ObjectOutputStream(socket.getOutputStream())) {
            output.flush();
            try (var input = new ObjectInputStream(socket.getInputStream())) {
                input.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                        "maxdepth=5;maxarray=100;Request;java.lang.String;!*"));
                while (input.readObject() instanceof Request request) {
                    Response response;
                    try {
                        response = service.handle(request);
                    } catch (SQLException e) {
                        String message = switch (e.getSQLState()) {
                            case "45000" -> e.getMessage().split("\\R")[0];
                            case "23503", "23506" -> "Une réservation est liée à cette salle.";
                            case "40001", "HYT00", "50200" -> "Salle occupée par une opération en cours. Réessayez.";
                            default -> "La base a refusé l’opération.";
                        };
                        response = new Response(false, message, null);
                    } catch (RuntimeException e) {
                        response = new Response(false, "Vérifiez les valeurs saisies.", null);
                    }
                    log(service.user(), request.operation(), response);
                    output.writeObject(response);
                    output.flush();
                    output.reset();
                }
            }
        } catch (IOException | ClassNotFoundException ignored) {
        }
    }

    private static synchronized void log(String user, String operation, Response response) {
        try {
            String action = operation.replaceAll("[\\r\\n\\t]", " ");
            String line = LocalDateTime.now() + "\t" + user + "\t" + action + "\t"
                    + (response.success() ? "OK" : "ÉCHEC") + "\t" + response.message() + "\n";
            Files.writeString(Path.of("logs.txt"), line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("Écriture de logs.txt impossible.");
        }
    }
}
