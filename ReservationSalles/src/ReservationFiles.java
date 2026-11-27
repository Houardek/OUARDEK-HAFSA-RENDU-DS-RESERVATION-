import java.io.*;
import java.nio.file.*;

final class ReservationFiles {
    static final String[] COLUMNS = {"ID", "ID salle", "Salle", "Utilisateur", "Date", "Début", "Fin", "Motif", "Statut"};

    static void csv(Path file, String[][] rows) throws IOException {
        try (var writer = Files.newBufferedWriter(file)) {
            writer.write('\uFEFF');
            writeRow(writer, COLUMNS);
            for (String[] row : rows) {
                writeRow(writer, row);
            }
        }
    }

    private static void writeRow(BufferedWriter writer, String[] row) throws IOException {
        String[] values = new String[row.length];
        for (int i = 0; i < row.length; i++) {
            String value = row[i];
            if (!value.isEmpty() && "=+-@\t\r\n".indexOf(value.charAt(0)) >= 0) {
                value = "'" + value;
            }
            values[i] = "\"" + value.replace("\"", "\"\"") + "\"";
        }
        writer.write(String.join(";", values));
        writer.newLine();
    }

    static void save(Path file, String[][] rows) throws IOException {
        try (var output = new ObjectOutputStream(Files.newOutputStream(file))) {
            output.writeObject(rows);
        }
    }

    static String[][] read(Path file) throws Exception {
        try (var input = new ObjectInputStream(Files.newInputStream(file))) {
            input.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "maxdepth=4;maxarray=100000;maxbytes=30000000;java.lang.String;!*"));
            if (!(input.readObject() instanceof String[][] rows)) {
                throw new IOException("Sauvegarde invalide.");
            }
            for (String[] row : rows) {
                if (row == null || row.length != COLUMNS.length) {
                    throw new IOException("Sauvegarde invalide.");
                }
            }
            return rows;
        }
    }
}
