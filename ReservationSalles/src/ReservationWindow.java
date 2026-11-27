import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;

final class ReservationWindow extends JFrame {
    private static final String[] ROOM_COLUMNS = {"ID", "Nom", "Type", "Capacité", "Disponible"};
    private final JTable reservations = new JTable();
    private final JTable rooms = new JTable();
    private final JLabel status = new JLabel(" ");
    private final JLabel statistics = new JLabel(" ");
    private final JTextField search = new JTextField(18);
    private ReservationClient client;
    private boolean busy;
    private boolean admin;
    private String[][] roomRows = new String[0][];
    private String[][] reservationRows = new String[0][];

    ReservationWindow() {
        super("Réservation de salles");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(920, 520);
        setLocationRelativeTo(null);
        showLogin();
    }

    private void showLogin() {
        setTitle("Réservation de salles");
        search.setText("");
        var email = new JTextField(22);
        var password = new JPasswordField(22);
        var form = form(new String[]{"Email", "Mot de passe"}, email, password);
        var login = button("Se connecter", () -> {
            String address = email.getText();
            String secret = new String(password.getPassword());
            work(() -> connect(address, secret), this::showDashboard);
        });
        var panel = new JPanel(new GridBagLayout());
        var box = new JPanel(new BorderLayout(8, 10));
        box.add(form);
        box.add(login, BorderLayout.SOUTH);
        panel.add(box);
        display(panel);
        getRootPane().setDefaultButton(login);
    }

    private String[] connect(String email, String password) throws Exception {
        ReservationClient connection = new ReservationClient();
        try {
            var response = check(connection.send("login", email, password));
            client = connection;
            return response.rows()[0];
        } catch (Exception e) {
            connection.close();
            throw e;
        }
    }

    private void showDashboard(String[] user) {
        admin = "ADMIN".equals(user[2]);
        setTitle("Réservation de salles - " + user[1]);
        getRootPane().setDefaultButton(null);
        var reservationPanel = new JPanel(new BorderLayout());
        var roomPanel = new JPanel(new BorderLayout());
        var tabs = new JTabbedPane();
        var actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(button("Ajouter", () -> editReservation(null)));
        actions.add(button("Modifier", () -> selected(reservations, reservationRows, this::editReservation)));
        actions.add(button("Annuler", () -> selected(reservations, reservationRows,
                row -> confirm("Annuler cette réservation ?", () -> change("annuler", row[0])))));
        actions.add(new JLabel("Rechercher"));
        actions.add(search);
        reservationPanel.add(actions, BorderLayout.NORTH);
        reservationPanel.add(new JScrollPane(reservations));
        var files = new JPanel(new FlowLayout(FlowLayout.LEFT));
        files.add(button("Exporter CSV", () -> file("reservations.csv", true)));
        files.add(button("Sauvegarder", () -> file("reservations.bin", true)));
        files.add(button("Lire une sauvegarde", () -> file("reservations.bin", false)));
        reservationPanel.add(files, BorderLayout.SOUTH);

        roomPanel.add(new JScrollPane(rooms));
        if (admin) {
            var roomActions = new JPanel(new FlowLayout(FlowLayout.LEFT));
            roomActions.add(button("Ajouter", () -> editRoom(null)));
            roomActions.add(button("Modifier", () -> selected(rooms, roomRows, this::editRoom)));
            roomActions.add(button("Supprimer", () -> selected(rooms, roomRows,
                    row -> confirm("Supprimer cette salle ?", () -> change("salleSupprimer", row[0])))));
            roomPanel.add(roomActions, BorderLayout.NORTH);
        }

        tabs.addTab("Réservations", reservationPanel);
        tabs.addTab("Salles", roomPanel);
        var panel = new JPanel(new BorderLayout());
        var top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(statistics);
        top.add(button("Actualiser", this::refresh));
        top.add(button("Déconnexion", () -> work(() -> {
            client.close();
            client = null;
            return null;
        }, unused -> showLogin())));
        panel.add(top, BorderLayout.NORTH);
        panel.add(tabs);
        display(panel);
        refresh();
    }

    private void refresh() {
        work(() -> new String[][][]{check(client.send("reservations")).rows(), check(client.send("salles")).rows()},
                data -> {
                    reservationRows = data[0];
                    roomRows = data[1];
                    setRows(reservations, reservationRows, ReservationFiles.COLUMNS);
                    setRows(rooms, roomRows, ROOM_COLUMNS);
                    filter();
                    long active = Arrays.stream(reservationRows).filter(row -> row[8].equals("ACTIVE")).count();
                    long available = Arrays.stream(roomRows).filter(row -> Boolean.parseBoolean(row[4])).count();
                    statistics.setText("Réservations actives " + active + "/" + reservationRows.length
                            + "    |    Salles disponibles " + available + "/" + roomRows.length + "    ");
                });
    }

    private void editReservation(String[] row) {
        if (row != null && !row[8].equals("ACTIVE")) {
            message("Cette réservation est annulée.");
            return;
        }
        var room = new JComboBox<String>();
        for (String[] item : roomRows) {
            if (Boolean.parseBoolean(item[4])) {
                room.addItem(item[0] + " - " + item[1]);
                if (row != null && item[0].equals(row[1])) {
                    room.setSelectedIndex(room.getItemCount() - 1);
                }
            }
        }
        if (room.getItemCount() == 0) {
            message("Aucune salle disponible.");
            return;
        }
        if (row != null && !((String) room.getSelectedItem()).startsWith(row[1] + " - ")) {
            room.setSelectedIndex(-1);
        }
        var date = new JTextField(row == null ? LocalDate.now().toString() : row[4]);
        var start = new JTextField(row == null ? "09:00" : row[5]);
        var end = new JTextField(row == null ? "10:00" : row[6]);
        var reason = new JTextField(row == null ? "" : row[7], 20);
        var form = form(new String[]{"Salle", "Date (AAAA-MM-JJ)", "Début (HH:MM)", "Fin (HH:MM)", "Motif"},
                room, date, start, end, reason);
        if (JOptionPane.showConfirmDialog(this, form, "Réservation", JOptionPane.OK_CANCEL_OPTION)
                == JOptionPane.OK_OPTION) {
            if (room.getSelectedItem() == null) {
                message("Choisissez une salle disponible.");
                return;
            }
            String roomId = ((String) room.getSelectedItem()).split(" - ", 2)[0];
            change(row == null ? "ajouter" : "modifier", row == null ? "" : row[0], roomId,
                    date.getText().strip(), start.getText().strip(), end.getText().strip(), reason.getText());
        }
    }

    private void editRoom(String[] row) {
        var name = new JTextField(row == null ? "" : row[1], 18);
        var type = new JTextField(row == null ? "" : row[2]);
        var capacity = new JTextField(row == null ? "10" : row[3]);
        var available = new JCheckBox("", row == null || Boolean.parseBoolean(row[4]));
        var form = form(new String[]{"Nom", "Type", "Capacité", "Disponible"}, name, type, capacity, available);
        if (JOptionPane.showConfirmDialog(this, form, "Salle", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            change(row == null ? "salleAjouter" : "salleModifier", row == null ? "" : row[0],
                    name.getText(), type.getText(), capacity.getText().strip(), Boolean.toString(available.isSelected()));
        }
    }

    private void file(String filename, boolean save) {
        var chooser = new JFileChooser(".");
        if (save) {
            chooser.setSelectedFile(new java.io.File(filename));
        }
        int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath();
        if (!save) {
            work(() -> ReservationFiles.read(path), rows -> {
                var preview = new JTable();
                setRows(preview, rows, ReservationFiles.COLUMNS);
                var scroll = new JScrollPane(preview);
                scroll.setPreferredSize(new Dimension(840, 280));
                JOptionPane.showMessageDialog(this, scroll, "Sauvegarde", JOptionPane.PLAIN_MESSAGE);
            });
        } else {
            if (path.toFile().exists() && JOptionPane.showConfirmDialog(this, "Remplacer ce fichier ?",
                    "Confirmation", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            work(() -> {
                String[][] current = check(client.send("reservations")).rows();
                if (filename.endsWith(".csv")) {
                    ReservationFiles.csv(path, current);
                } else {
                    ReservationFiles.save(path, current);
                }
                return path.getFileName();
            }, name -> status.setText("Fichier créé : " + name));
        }
    }

    private void change(String operation, String... args) {
        work(() -> check(client.send(operation, args)), response -> refresh());
    }

    private void selected(JTable table, String[][] rows, Consumer<String[]> action) {
        int index = table.getSelectedRow();
        if (index < 0) {
            message("Sélectionnez une ligne.");
        } else {
            action.accept(rows[table.convertRowIndexToModel(index)]);
        }
    }

    private void confirm(String question, Runnable action) {
        if (JOptionPane.showConfirmDialog(this, question, "Confirmation", JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION) {
            action.run();
        }
    }

    private void setRows(JTable table, String[][] rows, String[] columns) {
        table.setModel(new DefaultTableModel(rows, columns) {
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setAutoCreateRowSorter(true);
        if (table == reservations) {
            table.removeColumn(table.getColumnModel().getColumn(1));
        }
    }

    @SuppressWarnings("unchecked")
    private void filter() {
        if (reservations.getRowSorter() instanceof TableRowSorter<?> sorter) {
            ((TableRowSorter<TableModel>) sorter).setRowFilter(
                    RowFilter.regexFilter("(?iu)" + Pattern.quote(search.getText())));
        }
    }

    {
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter(); }
            public void removeUpdate(DocumentEvent e) { filter(); }
            public void changedUpdate(DocumentEvent e) { filter(); }
        });
    }

    private Response check(Response response) throws UserError {
        if (!response.success()) {
            throw new UserError(response.message());
        }
        return response;
    }

    private <T> void work(Callable<T> task, Consumer<T> done) {
        if (busy) {
            return;
        }
        busy = true;
        status.setText("Patientez…");
        new SwingWorker<T, Void>() {
            protected T doInBackground() throws Exception {
                return task.call();
            }

            protected void done() {
                busy = false;
                status.setText(" ");
                try {
                    done.accept(get());
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof UserError) {
                        message(cause.getMessage());
                    } else if (cause instanceof IOException && client != null
                            && (cause instanceof java.net.SocketException || cause instanceof java.net.SocketTimeoutException
                                || cause instanceof java.io.EOFException)) {
                        try {
                            client.close();
                        } catch (IOException ignored) {
                        }
                        client = null;
                        showLogin();
                        message("Connexion au serveur perdue. Redémarrez le serveur puis reconnectez-vous.");
                    } else if (client == null && cause instanceof IOException) {
                        message("Serveur inaccessible. Démarrez le serveur puis réessayez.");
                    } else {
                        message("Opération impossible : " + cause.getMessage());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void message(String text) {
        JOptionPane.showMessageDialog(this, text);
    }

    private JPanel form(String[] labels, JComponent... fields) {
        var panel = new JPanel(new GridLayout(labels.length, 2, 8, 8));
        for (int i = 0; i < labels.length; i++) {
            panel.add(new JLabel(labels[i]));
            panel.add(fields[i]);
        }
        return panel;
    }

    private JButton button(String label, Runnable action) {
        var button = new JButton(label);
        button.addActionListener(event -> {
            if (!busy) {
                action.run();
            }
        });
        return button;
    }

    private void display(JPanel panel) {
        var content = new JPanel(new BorderLayout(8, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(panel);
        content.add(status, BorderLayout.SOUTH);
        setContentPane(content);
        revalidate();
        repaint();
    }

    private static final class UserError extends Exception {
        UserError(String message) {
            super(message);
        }
    }
}
