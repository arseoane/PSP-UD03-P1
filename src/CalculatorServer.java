import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class CalculatorServer {
    private static final int DEFAULT_PORT = 5000;
    private static final int HISTORY_LIMIT = 100;
    private static final int MAX_HISTORY_REQUEST = 100;
    private static final MathContext DIVISION_CONTEXT = MathContext.DECIMAL128;
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Deque<String> history = new ArrayDeque<>();
    private final ExecutorService clientPool = Executors.newCachedThreadPool();

    public static void main(String[] args) {
        int port;
        try {
            port = parsePort(args);
        } catch (IllegalArgumentException exception) {
            System.err.println(exception.getMessage());
            System.err.println("Uso: java CalculatorServer [puerto]");
            return;
        }

        new CalculatorServer().start(port);
    }

    private static int parsePort(String[] args) {
        if (args.length > 1) {
            throw new IllegalArgumentException("Indica como máximo un puerto.");
        }
        if (args.length == 0) {
            return DEFAULT_PORT;
        }

        try {
            int port = Integer.parseInt(args[0]);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("El puerto debe estar entre 1 y 65535.");
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("El puerto debe ser un número entero.");
        }
    }

    private void start(int port) {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Servidor de calculadora escuchando en el puerto " + port);
            while (true) {
                Socket client = serverSocket.accept();
                clientPool.execute(() -> serveClient(client));
            }
        } catch (IOException exception) {
            System.err.println("No se pudo mantener activo el servidor: " + exception.getMessage());
        } finally {
            clientPool.shutdown();
        }
    }

    private void serveClient(Socket socket) {
        String workstation = null;
        String remoteAddress = socket.getInetAddress().getHostAddress();
        BigDecimal lastResult = null;

        try (Socket client = socket;
             BufferedReader input = new BufferedReader(
                     new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(
                     new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8), true)) {
            String line;
            while ((line = input.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    output.println("ERR EMPTY_COMMAND Escribe un comando o HELP.");
                    continue;
                }

                String[] parts = trimmed.split("\\s+");
                String command = parts[0].toUpperCase(Locale.ROOT);

                if ("HELLO".equals(command)) {
                    String requestedName = trimmed.substring(parts[0].length()).trim();
                    if (requestedName.isEmpty() || requestedName.length() > 40
                            || !requestedName.matches("[\\p{L}\\p{N}._-]+")) {
                        output.println("ERR INVALID_WORKSTATION Usa un nombre de 1 a 40 letras, números, punto, guion o guion bajo.");
                    } else {
                        workstation = requestedName;
                        output.println("OK CONNECTED " + workstation);
                    }
                    continue;
                }

                if (workstation == null) {
                    output.println("ERR NOT_REGISTERED Envía HELLO <puesto> antes de usar la calculadora.");
                    continue;
                }

                if ("HELP".equals(command)) {
                    if (parts.length != 1) {
                        output.println("ERR INVALID_ARGUMENTS HELP no admite argumentos.");
                    } else {
                        output.println("OK COMMANDS ADD|SUB|MUL|DIV <numero|LAST> <numero|LAST>; LAST; HISTORY [cantidad]; HELP; QUIT");
                    }
                } else if ("LAST".equals(command)) {
                    if (parts.length != 1) {
                        output.println("ERR INVALID_ARGUMENTS LAST no admite argumentos.");
                    } else if (lastResult == null) {
                        output.println("ERR NO_RESULT Esta sesión aún no tiene ningún resultado.");
                    } else {
                        output.println("OK RESULT " + format(lastResult));
                    }
                } else if ("HISTORY".equals(command)) {
                    sendHistory(parts, output);
                } else if (isOperation(command)) {
                    BigDecimal result = performOperation(command, parts, lastResult, output);
                    if (result != null) {
                        BigDecimal left = parseOperand(parts[1], lastResult);
                        BigDecimal right = parseOperand(parts[2], lastResult);
                        lastResult = result;
                        String entry = TIMESTAMP_FORMAT.format(LocalDateTime.now())
                                + " " + workstation + "@" + remoteAddress
                                + " " + command + " " + format(left) + " " + format(right)
                                + " = " + format(result);
                        addHistory(entry);
                        output.println("OK RESULT " + format(result));
                    }
                } else if ("QUIT".equals(command)) {
                    if (parts.length != 1) {
                        output.println("ERR INVALID_ARGUMENTS QUIT no admite argumentos.");
                    } else {
                        output.println("OK BYE");
                        return;
                    }
                } else {
                    output.println("ERR UNKNOWN_COMMAND Comando desconocido. Usa HELP.");
                }
            }
        } catch (IOException exception) {
            System.err.println("Conexión con " + remoteAddress + " interrumpida: "
                    + exception.getMessage());
        }
    }

    private static boolean isOperation(String command) {
        return "ADD".equals(command) || "SUB".equals(command)
                || "MUL".equals(command) || "DIV".equals(command);
    }

    private static BigDecimal performOperation(
            String command, String[] parts, BigDecimal lastResult, PrintWriter output) {
        if (parts.length != 3) {
            output.println("ERR INVALID_ARGUMENTS " + command + " requiere dos operandos.");
            return null;
        }

        try {
            BigDecimal left = parseOperand(parts[1], lastResult);
            BigDecimal right = parseOperand(parts[2], lastResult);
            if ("DIV".equals(command) && right.compareTo(BigDecimal.ZERO) == 0) {
                output.println("ERR DIVISION_BY_ZERO No se puede dividir entre cero.");
                return null;
            }

            BigDecimal result;
            switch (command) {
                case "ADD":
                    result = left.add(right);
                    break;
                case "SUB":
                    result = left.subtract(right);
                    break;
                case "MUL":
                    result = left.multiply(right);
                    break;
                default:
                    result = left.divide(right, DIVISION_CONTEXT);
                    break;
            }
            if (result.precision() > 200 || result.scale() > 200 || result.scale() < -200) {
                output.println("ERR RESULT_TOO_LARGE El resultado excede el límite de precisión.");
                return null;
            }
            return result;
        } catch (IllegalArgumentException exception) {
            output.println("ERR INVALID_NUMBER " + exception.getMessage());
            return null;
        } catch (ArithmeticException exception) {
            output.println("ERR ARITHMETIC_ERROR No se pudo representar el resultado.");
            return null;
        }
    }

    private static BigDecimal parseOperand(String value, BigDecimal lastResult) {
        if ("LAST".equalsIgnoreCase(value)) {
            if (lastResult == null) {
                throw new IllegalArgumentException("LAST no está disponible en esta sesión.");
            }
            return lastResult;
        }
        if (value.length() > 128) {
            throw new IllegalArgumentException("El operando supera los 128 caracteres permitidos.");
        }

        try {
            BigDecimal number = new BigDecimal(value);
            if (number.precision() > 100 || number.scale() > 100 || number.scale() < -100) {
                throw new IllegalArgumentException("El operando supera el límite de precisión.");
            }
            return number;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Usa un número decimal válido o LAST.");
        }
    }

    private void sendHistory(String[] parts, PrintWriter output) {
        if (parts.length > 2) {
            output.println("ERR INVALID_ARGUMENTS HISTORY admite como máximo una cantidad.");
            return;
        }

        int count = 10;
        if (parts.length == 2) {
            try {
                count = Integer.parseInt(parts[1]);
            } catch (NumberFormatException exception) {
                output.println("ERR INVALID_ARGUMENTS La cantidad debe ser un entero entre 1 y 100.");
                return;
            }
            if (count < 1 || count > MAX_HISTORY_REQUEST) {
                output.println("ERR INVALID_ARGUMENTS La cantidad debe ser un entero entre 1 y 100.");
                return;
            }
        }

        List<String> snapshot = new ArrayList<>();
        synchronized (history) {
            int skipped = Math.max(0, history.size() - count);
            int index = 0;
            for (String entry : history) {
                if (index++ >= skipped) {
                    snapshot.add(entry);
                }
            }
        }

        output.println("OK HISTORY " + snapshot.size());
        for (String entry : snapshot) {
            output.println("HIST " + entry);
        }
        output.println("END");
    }

    private void addHistory(String entry) {
        synchronized (history) {
            if (history.size() == HISTORY_LIMIT) {
                history.removeFirst();
            }
            history.addLast(entry);
        }
    }

    private static String format(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        return value.stripTrailingZeros().toPlainString();
    }
}
