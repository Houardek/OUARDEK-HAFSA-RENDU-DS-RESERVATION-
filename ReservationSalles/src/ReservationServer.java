import java.net.*;

public final class ReservationServer {
    public static void main(String[] args) throws Exception {
        try (var server = new ServerSocket(5000, 50, InetAddress.getByName("127.0.0.1"))) {
            DatabaseConnection.initialize();
            System.out.println("Serveur prêt sur 127.0.0.1:5000");
            while (!server.isClosed()) {
                new Thread(new ClientHandler(server.accept())).start();
            }
        }
    }
}
