import java.sql.*;

final class DatabaseConnection {
    static Connection open() throws SQLException {
        return DriverManager.getConnection("jdbc:h2:./ReservationDB", "sa", "");
    }

    static void initialize() throws Exception {
        if (java.nio.file.Files.exists(java.nio.file.Path.of("ReservationDB.mv.db"))) {
            return;
        }
        try (Connection connection = open();
             var schema = DatabaseConnection.class.getResourceAsStream("/schema.sql");
             var reader = new java.io.InputStreamReader(schema, java.nio.charset.StandardCharsets.UTF_8);
             var rooms = DatabaseConnection.class.getResourceAsStream("/salles.sql");
             var seed = new java.io.InputStreamReader(rooms, java.nio.charset.StandardCharsets.UTF_8)) {
            org.h2.tools.RunScript.execute(connection, reader);
            org.h2.tools.RunScript.execute(connection, seed);
        }
    }

    static void export() throws Exception {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("SCRIPT TO 'ReservationDB.sql' CHARSET 'UTF-8'");
        }
    }

    static void restore() throws Exception {
        if (java.nio.file.Files.exists(java.nio.file.Path.of("ReservationDB.mv.db"))) {
            throw new IllegalStateException("Une base existe déjà dans ce dossier.");
        }
        if (!java.nio.file.Files.isRegularFile(java.nio.file.Path.of("ReservationDB.sql"))) {
            throw new IllegalStateException("Fichier ReservationDB.sql introuvable.");
        }
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("RUNSCRIPT FROM 'ReservationDB.sql' CHARSET 'UTF-8'");
        }
    }

    static PreparedStatement prepare(Connection connection, String sql, Object... values) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
        return statement;
    }

    static String[][] query(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = prepare(connection, sql, values); var result = statement.executeQuery()) {
            var rows = new java.util.ArrayList<String[]>();
            while (result.next()) {
                String[] row = new String[result.getMetaData().getColumnCount()];
                for (int i = 0; i < row.length; i++) {
                    row[i] = result.getString(i + 1);
                }
                rows.add(row);
            }
            return rows.toArray(String[][]::new);
        }
    }

    static int update(Connection connection, String sql, Object... values) throws SQLException {
        try (var statement = prepare(connection, sql, values)) {
            return statement.executeUpdate();
        }
    }
}
