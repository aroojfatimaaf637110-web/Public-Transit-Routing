import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import javax.swing.SwingUtilities;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

public class TransitServer {

    static Main app;

    public static void main(String[] args) throws Exception {

        SwingUtilities.invokeAndWait(() -> app = new Main());

        HttpServer server = HttpServer.create(
            new InetSocketAddress("127.0.0.1", 8080), 0
        );

        Path folder = Path.of(
            TransitServer.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI()
        ).getParent();

        Path htmlFile = folder.resolve("index.html");

        server.createContext("/route", exchange -> {
            addCors(exchange);

            if (exchange.getRequestMethod().equals("OPTIONS")) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }

            try {
                Map<String, String> params =
                    getParameters(exchange.getRequestURI().getRawQuery());

                String start = params.get("start");
                String destination = params.get("destination");
                String time = params.get("time");

                if (start == null || destination == null || time == null) {
                    sendJson(exchange, 400, "Missing journey details");
                    return;
                }

                final String[] answer = {""};
                final int[] status = {200};

                SwingUtilities.invokeAndWait(() -> {
                    int s = Arrays.asList(app.stops).indexOf(start);
                    int d = Arrays.asList(app.stops).indexOf(destination);

                    if (s < 0 || d < 0 || s == d) {
                        status[0] = 400;
                        answer[0] = "Please select different locations.";
                        return;
                    }

                    try {
                        app.toMinutes(time);
                        app.startBox.setSelectedIndex(s);
                        app.endBox.setSelectedIndex(d);
                        app.timeField.setText(time);
                        app.findRoute();
                        answer[0] = app.result.getText();

                    } catch (Exception e) {
                        status[0] = 500;
                        answer[0] = "Route calculation failed: " + e.getMessage();
                    }
                });

                sendJson(exchange, status[0], answer[0]);

            } catch (Exception e) {
                sendJson(exchange, 500, "Server error: " + e.getMessage());
            }
        });

        server.createContext("/", exchange -> {
            try {
                if (!Files.exists(htmlFile)) {
                    send(exchange, 404, "index.html file not found");
                    return;
                }

                byte[] page = Files.readAllBytes(htmlFile);

                exchange.getResponseHeaders().set(
                    "Content-Type", "text/html; charset=UTF-8"
                );

                exchange.sendResponseHeaders(200, page.length);
                exchange.getResponseBody().write(page);
                exchange.close();

            } catch (Exception e) {
                send(exchange, 500, "Could not open index.html");
            }
        });

        server.start();

        System.out.println("Backend connected and running!");
        System.out.println("Website: http://127.0.0.1:8080");
        System.out.println("Server is active. Keep this terminal open.");

        new CountDownLatch(1).await();
    }

    static Map<String, String> getParameters(String query)
            throws Exception {

        Map<String, String> params = new HashMap<>();

        if (query != null) {
            for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);

                if (pair.length == 2) {
                    params.put(
                        URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        URLDecoder.decode(pair[1], StandardCharsets.UTF_8)
                    );
                }
            }
        }

        return params;
    }

    static void addCors(HttpExchange exchange) {
        exchange.getResponseHeaders().set(
            "Access-Control-Allow-Origin", "*"
        );
        exchange.getResponseHeaders().set(
            "Access-Control-Allow-Methods", "GET, OPTIONS"
        );
        exchange.getResponseHeaders().set(
            "Access-Control-Allow-Headers", "Content-Type"
        );
    }

    static void sendJson(
        HttpExchange exchange, int status, String message
    ) throws IOException {

        String safe = message == null ? "" :
            message.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "");

        byte[] data = ("{\"result\":\"" + safe + "\"}")
            .getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
            "Content-Type", "application/json; charset=UTF-8"
        );

        exchange.sendResponseHeaders(status, data.length);
        exchange.getResponseBody().write(data);
        exchange.close();
    }

    static void send(
        HttpExchange exchange, int status, String message
    ) throws IOException {

        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, data.length);
        exchange.getResponseBody().write(data);
        exchange.close();
    }
}
