import java.io.Serializable;

record Response(boolean success, String message, String[][] rows) implements Serializable {
    private static final long serialVersionUID = 1L;
}
