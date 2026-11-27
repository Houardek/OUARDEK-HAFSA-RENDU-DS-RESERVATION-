import javax.swing.SwingUtilities;

public final class Main {
    public static void main(String[] args) throws Exception {
        String mode = args.length == 0 ? "client" : args[0];
        switch (mode) {
            case "serveur" -> ReservationServer.main(args);
            case "export-base" -> {
                DatabaseConnection.initialize();
                DatabaseConnection.export();
                System.out.println("Export créé : ReservationDB.sql");
            }
            case "restaurer-base" -> {
                DatabaseConnection.restore();
                System.out.println("Base restaurée.");
            }
            case "client" -> SwingUtilities.invokeLater(() -> new ReservationWindow().setVisible(true));
            default -> System.out.println("Modes : serveur, client, export-base, restaurer-base");
        }
    }
}
