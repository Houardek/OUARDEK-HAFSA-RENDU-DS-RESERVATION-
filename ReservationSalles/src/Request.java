import java.io.Serializable;

record Request(String operation, String... arguments) implements Serializable {
    private static final long serialVersionUID = 1L;
}
