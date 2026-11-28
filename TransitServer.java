import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.*;

public class TransitServer {

    static String[] stops = {
        "University", "Main Market", "City Center",
        "Bus Terminal", "Railway Station", "Hospital", "Airport"
    };

    static int[][] graph = {
        {0,10,0,0,0,18,0},
        {10,0,12,0,0,17,0},
        {0,12,0,15,10,0,0},
        {0,0,15,0,12,0,20},
        {0,0,10,12,0,14,16},
        {18,17,0,0,14,0,0},
        {0,0,0,20,16,0,0}
    };

    static int[][] chGraph = new int[7][7];
    static int[] rank = new int[7];
    static int shortcutCount = 0;

    public static void main(String[] args) {
        try {
            buildContractionHierarchy();

            int port = Integer.parseInt(
                System.getenv().getOrDefault("PORT", "8090")
            );

            HttpServer server = HttpServer.create(
                new InetSocketAddress("0.0.0.0", port), 0
            );

            server.createContext("/", exchange -> {
                try {
                    if (exchange.getRequestURI().getPath().equals("/route")) {
                        handleRoute(exchange);
                    } else {
                        byte[] page = Files.readAllBytes(Path.of("index.html"));
                        exchange.getResponseHeaders().set(
                            "Content-Type", "text/html; charset=UTF-8"
                        );
                        exchange.sendResponseHeaders(200, page.length);
                        exchange.getResponseBody().write(page);
                        exchange.close();
                    }
                } catch (Exception e) {
                    try {
                        send(exchange, 500,
                            "Server error".getBytes(StandardCharsets.UTF_8),
                            "text/plain");
                    } catch (Exception ignored) {
                    }
                }
            });

            server.start();
            System.out.println("SmartTransit server running on port " + port);

        } catch (Exception e) {
            System.out.println("Server startup error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    static void handleRoute(HttpExchange exchange) throws Exception {
        Map<String, String> params = new HashMap<>();
        String query = exchange.getRequestURI().getRawQuery();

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

        String start = params.get("start");
        String destination = params.get("destination");
        String time = params.get("time");

        int source = Arrays.asList(stops).indexOf(start);
        int target = Arrays.asList(stops).indexOf(destination);

        if (source < 0 || target < 0 || time == null) {
            sendJson(exchange, 400, "Invalid route details");
            return;
        }

        String result = calculateRoute(source, target, time);
        sendJson(exchange, 200, result);
    }

    static String calculateRoute(int source, int target, String time) {
        LocalTime departureTime = LocalTime.parse(time);
        int departure = departureTime.getHour() * 60
                      + departureTime.getMinute();

        int n = stops.length;
        int[] dist = new int[n];
        int[] previous = new int[n];
        int[] waiting = new int[n];
        boolean[] visited = new boolean[n];

        Arrays.fill(dist, Integer.MAX_VALUE);
        Arrays.fill(previous, -1);
        dist[source] = departure;

        for (int count = 0; count < n; count++) {
            int u = -1;
            int best = Integer.MAX_VALUE;

            for (int i = 0; i < n; i++) {
                if (!visited[i] && dist[i] < best) {
                    best = dist[i];
                    u = i;
                }
            }

            if (u == -1 || u == target) break;
            visited[u] = true;

            for (int v = 0; v < n; v++) {
                if (graph[u][v] == 0 || visited[v]) continue;

                int busTime = nextBusTime(dist[u]);
                int wait = busTime - dist[u];
                int arrival = busTime + graph[u][v];

                if (arrival < dist[v]) {
                    dist[v] = arrival;
                    previous[v] = u;
                    waiting[v] = wait;
                }
            }
        }

        if (dist[target] == Integer.MAX_VALUE) {
            return "No route available.";
        }

        List<Integer> path = new ArrayList<>();
        for (int at = target; at != -1; at = previous[at]) {
            path.add(at);
        }
        Collections.reverse(path);

        StringBuilder route = new StringBuilder();
        for (int i = 0; i < path.size(); i++) {
            route.append(stops[path.get(i)]);
            if (i < path.size() - 1) route.append(" → ");
        }

        int totalWaiting = 0;
        int totalTravel = 0;

        for (int i = 1; i < path.size(); i++) {
            int from = path.get(i - 1);
            int to = path.get(i);
            totalWaiting += waiting[to];
            totalTravel += graph[from][to];
        }

        int staticDistance = chQuery(source, target);

        return "Best Route: " + route
            + "\nDeparture Time: " + formatTime(departure)
            + "\nArrival Time: " + formatTime(dist[target])
            + "\nTotal Travel Time: " + (dist[target] - departure) + " minutes"
            + "\nWaiting Time: " + totalWaiting + " minutes"
            + "\nTravel Time: " + totalTravel + " minutes"
            + "\n\nContraction Hierarchy Result:"
            + "\nShortest Static Distance: " + staticDistance + " minutes"
            + "\nShortcuts Created: " + shortcutCount
            + "\nAlgorithm: Time-Dependent Dijkstra + Contraction Hierarchy";
    }

    static int nextBusTime(int current) {
        int firstBus = 360;
        int lastBus = 1320;
        int interval = 15;

        if (current <= firstBus) return firstBus;
        if (current > lastBus) {
            return current - (current % 1440) + 1440 + firstBus;
        }

        int remainder = (current - firstBus) % interval;
        return remainder == 0 ? current : current + interval - remainder;
    }

    static String formatTime(int minutes) {
        int dayMinutes = minutes % 1440;
        return String.format("%02d:%02d",
            dayMinutes / 60, dayMinutes % 60);
    }

    static void buildContractionHierarchy() {
        int n = stops.length;
        boolean[] contracted = new boolean[n];

        for (int i = 0; i < n; i++) {
            chGraph[i] = graph[i].clone();
            rank[i] = -1;
        }

        shortcutCount = 0;

        for (int v = 0; v < n; v++) {
            List<Integer> neighbors = new ArrayList<>();

            for (int u = 0; u < n; u++) {
                if (!contracted[u] && chGraph[v][u] > 0) {
                    neighbors.add(u);
                }
            }

            for (int i = 0; i < neighbors.size(); i++) {
                for (int j = i + 1; j < neighbors.size(); j++) {
                    int a = neighbors.get(i);
                    int b = neighbors.get(j);
                    int candidate = chGraph[v][a] + chGraph[v][b];

                    int witness = witnessDistance(a, b, v, contracted);

                    if (witness > candidate &&
                        (chGraph[a][b] == 0 || candidate < chGraph[a][b])) {
                        chGraph[a][b] = candidate;
                        chGraph[b][a] = candidate;
                        shortcutCount++;
                    }
                }
            }

            contracted[v] = true;
            rank[v] = v;
        }
    }

    static int witnessDistance(int source, int target,
                               int forbidden, boolean[] contracted) {
        int n = stops.length;
        int[] dist = new int[n];
        boolean[] used = new boolean[n];

        Arrays.fill(dist, Integer.MAX_VALUE);
        dist[source] = 0;

        for (int count = 0; count < n; count++) {
            int u = -1;
            int best = Integer.MAX_VALUE;

            for (int i = 0; i < n; i++) {
                if (!used[i] && !contracted[i] &&
                    i != forbidden && dist[i] < best) {
                    best = dist[i];
                    u = i;
                }
            }

            if (u == -1) break;
            if (u == target) return dist[u];
            used[u] = true;

            for (int v = 0; v < n; v++) {
                if (chGraph[u][v] > 0 && !contracted[v] &&
                    v != forbidden && !used[v]) {
                    int next = dist[u] + chGraph[u][v];
                    if (next < dist[v]) dist[v] = next;
                }
            }
        }

        return dist[target];
    }

    static int chQuery(int source, int target) {
        int n = stops.length;
        int[] forward = new int[n];
        int[] backward = new int[n];
        boolean[] usedF = new boolean[n];
        boolean[] usedB = new boolean[n];

        Arrays.fill(forward, Integer.MAX_VALUE);
        Arrays.fill(backward, Integer.MAX_VALUE);
        forward[source] = 0;
        backward[target] = 0;

        for (int step = 0; step < n; step++) {
            int u = minimum(forward, usedF);

            if (u != -1) {
                usedF[u] = true;
                for (int v = 0; v < n; v++) {
                    if (chGraph[u][v] > 0 && rank[v] > rank[u] &&
                        forward[u] + chGraph[u][v] < forward[v]) {
                        forward[v] = forward[u] + chGraph[u][v];
                    }
                }
            }

            int w = minimum(backward, usedB);

            if (w != -1) {
                usedB[w] = true;
                for (int v = 0; v < n; v++) {
                    if (chGraph[w][v] > 0 && rank[v] > rank[w] &&
                        backward[w] + chGraph[w][v] < backward[v]) {
                        backward[v] = backward[w] + chGraph[w][v];
                    }
                }
            }
        }

        int answer = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            if (forward[i] != Integer.MAX_VALUE &&
                backward[i] != Integer.MAX_VALUE) {
                answer = Math.min(answer, forward[i] + backward[i]);
            }
        }

        return answer == Integer.MAX_VALUE ? -1 : answer;
    }

    static int minimum(int[] dist, boolean[] used) {
        int index = -1;
        int best = Integer.MAX_VALUE;

        for (int i = 0; i < dist.length; i++) {
            if (!used[i] && dist[i] < best) {
                best = dist[i];
                index = i;
            }
        }
        return index;
    }

    static void sendJson(HttpExchange exchange, int status,
                         String result) throws Exception {
        String safe = result.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "");

        String json = "{\"result\":\"" + safe + "\"}";
        send(exchange, status, json.getBytes(StandardCharsets.UTF_8),
             "application/json; charset=UTF-8");
    }

    static void send(HttpExchange exchange, int status,
                     byte[] data, String contentType) throws Exception {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, data.length);
        exchange.getResponseBody().write(data);
        exchange.close();
    }
}
