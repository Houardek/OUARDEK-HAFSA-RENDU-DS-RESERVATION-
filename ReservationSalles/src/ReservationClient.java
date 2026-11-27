import java.io.*;
import java.net.*;

final class ReservationClient implements AutoCloseable {
    private final Socket socket = new Socket();
    private final ObjectOutputStream output;
    private final ObjectInputStream input;

    ReservationClient() throws IOException {
        try {
            socket.connect(new InetSocketAddress("127.0.0.1", 5000), 4000);
            socket.setSoTimeout(8000);
            output = new ObjectOutputStream(socket.getOutputStream());
            output.flush();
            input = new ObjectInputStream(socket.getInputStream());
            input.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "maxdepth=6;maxarray=100000;Response;java.lang.String;!*"));
        } catch (IOException e) {
            socket.close();
            throw e;
        }
    }

    Response send(String operation, String... args) throws IOException, ClassNotFoundException {
        output.writeObject(new Request(operation, args));
        output.flush();
        output.reset();
        return (Response) input.readObject();
    }

    public void close() throws IOException {
        socket.close();
    }
}
