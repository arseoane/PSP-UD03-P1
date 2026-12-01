import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class CalculatorClient {
    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 5000;

    public static void main(String[] args) {
        String host;
        int port;
        try {
            if (args.length > 2) {
                throw new IllegalArgumentException("Indica como máximo el host y el puerto.");
            }
            host = args.length >= 1 ? args[0] : DEFAULT_HOST;
            port = args.length == 2 ? Integer.parseInt(args[1]) : DEFAULT_PORT;
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("El puerto debe estar entre 1 y 65535.");
            }
        } catch (IllegalArgumentException exception) {
            System.err.println(exception.getMessage());
            System.err.println("Uso: java CalculatorClient [host] [puerto]");
            return;
        }

        try (Socket socket = new Socket(host, port);
             BufferedReader serverInput = new BufferedReader(
                     new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter serverOutput = new PrintWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
             BufferedReader console = new BufferedReader(
                     new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            while (true) {
                System.out.print("Nombre del puesto (letras, números, . _ -): ");
                System.out.flush();
                String workstation = console.readLine();
                if (workstation == null) {
                    return;
                }
                send(serverOutput, "HELLO " + workstation.trim());
                String response = readResponse(serverInput);
                if (response.startsWith("OK CONNECTED ")) {
                    break;
                }
            }

            System.out.println("Escribe HELP para ver los comandos.");
            while (true) {
                System.out.print("> ");
                System.out.flush();
                String command = console.readLine();
                if (command == null) {
                    break;
                }
                send(serverOutput, command);
                String response = readResponse(serverInput);
                if ("QUIT".equals(firstWord(command)) && "OK BYE".equals(response)) {
                    break;
                }
                if (response == null) {
                    break;
                }
            }
        } catch (IOException exception) {
            System.err.println("Conexión con el servidor perdida o no disponible: "
                    + exception.getMessage());
        }
    }

    private static void send(PrintWriter output, String message) throws IOException {
        output.println(message);
        if (output.checkError()) {
            throw new IOException("No se pudo enviar el mensaje al servidor.");
        }
    }

    private static String readResponse(BufferedReader input) throws IOException {
        String response = input.readLine();
        if (response == null) {
            throw new IOException("El servidor cerró la conexión inesperadamente.");
        }
        System.out.println(response);

        if (response.startsWith("OK HISTORY ")) {
            String line;
            while (true) {
                line = input.readLine();
                if (line == null) {
                    throw new IOException("El servidor cerró la conexión durante el historial.");
                }
                if ("END".equals(line)) {
                    break;
                }
                System.out.println(line);
            }
            System.out.println("END");
        }
        return response;
    }

    private static String firstWord(String line) {
        String trimmed = line.trim();
        int separator = trimmed.indexOf(' ');
        String word = separator < 0 ? trimmed : trimmed.substring(0, separator);
        return word.toUpperCase(Locale.ROOT);
    }
}
