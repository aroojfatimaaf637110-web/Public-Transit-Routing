import javax.swing.*;
import java.awt.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Main {

    static String[] stops = {
        "PIMS",
        "Zero Point",
        "G-9 Markaz",
        "F-10 Markaz",
        "E-11 Markaz"
    };

    static class BusEdge {
        int from;
        int to;
        int travelTime;
        ArrayList<Integer> departures = new ArrayList<>();

        BusEdge(int from, int to, int travelTime) {
            this.from = from;
            this.to = to;
            this.travelTime = travelTime;

            // Sample bus service: every 15 minutes
            for (int t = 360; t <= 1320; t += 15) {
                departures.add(t);
            }
        }

        int nextDeparture(int currentTime) {
            for (int time : departures) {
                if (time >= currentTime) {
                    return time;
                }
            }
            return -1;
        }
    }

    static class State {
        int node;
        int time;

        State(int node, int time) {
            this.node = node;
            this.time = time;
        }
    }

    static class JourneyLeg {
        int from;
        int to;
        int departure;
        int arrival;

        JourneyLeg(int from, int to, int departure, int arrival) {
            this.from = from;
            this.to = to;
            this.departure = departure;
            this.arrival = arrival;
        }
    }

    static ArrayList<BusEdge> edges = new ArrayList<>();

    static JComboBox<String> startBox;
    static JComboBox<String> endBox;
    static JTextField timeField;
    static JTextArea resultArea;

    static void addRoute(int from, int to, int minutes) {
        edges.add(new BusEdge(from, to, minutes));
        edges.add(new BusEdge(to, from, minutes));
    }

    static void buildNetwork() {
        edges.clear();

        addRoute(0, 1, 8);
        addRoute(1, 2, 10);
        addRoute(2, 3, 8);
        addRoute(3, 4, 7);
        addRoute(1, 3, 12);
        addRoute(2, 4, 18);
    }

    public static void main(String[] args) {
        buildNetwork();

        SwingUtilities.invokeLater(() -> createGUI());
    }

    static void createGUI() {

        JFrame frame = new JFrame("SmartTransit - Islamabad");
        frame.setSize(720, 620);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLocationRelativeTo(null);
        frame.setLayout(new BorderLayout());

        JLabel heading = new JLabel(
            "SMARTTRANSIT - ISLAMABAD",
            JLabel.CENTER
        );

        heading.setFont(new Font("Arial", Font.BOLD, 25));
        heading.setForeground(Color.WHITE);
        heading.setOpaque(true);
        heading.setBackground(new Color(18, 60, 105));
        heading.setPreferredSize(new Dimension(720, 75));

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(
            BorderFactory.createEmptyBorder(25, 40, 25, 40)
        );
        panel.setBackground(new Color(240, 244, 248));

        JLabel title = new JLabel("Plan Your Journey");
        title.setFont(new Font("Arial", Font.BOLD, 23));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel inputPanel = new JPanel(new GridLayout(3, 2, 12, 15));
        inputPanel.setBackground(new Color(240, 244, 248));

        inputPanel.add(new JLabel("Starting Point"));
        startBox = new JComboBox<>(stops);
        inputPanel.add(startBox);

        inputPanel.add(new JLabel("Destination"));
        endBox = new JComboBox<>(stops);
        endBox.setSelectedIndex(4);
        inputPanel.add(endBox);

        inputPanel.add(new JLabel("Departure Time (HH:mm)"));
        timeField = new JTextField("09:00");
        inputPanel.add(timeField);

        JButton findButton = new JButton("Find Best Route");
        findButton.setFont(new Font("Arial", Font.BOLD, 16));
        findButton.setBackground(new Color(8, 126, 139));
        findButton.setForeground(Color.WHITE);
        findButton.setAlignmentX(Component.CENTER_ALIGNMENT);

        resultArea = new JTextArea(
            "Your journey details will appear here."
        );

        resultArea.setFont(new Font("Arial", Font.PLAIN, 15));
        resultArea.setEditable(false);
        resultArea.setLineWrap(true);
        resultArea.setWrapStyleWord(true);
        resultArea.setBackground(Color.WHITE);
        resultArea.setBorder(
            BorderFactory.createEmptyBorder(12, 12, 12, 12)
        );

        JScrollPane scrollPane = new JScrollPane(resultArea);
        scrollPane.setPreferredSize(new Dimension(600, 220));

        JLabel resultTitle = new JLabel("Journey Results");
        resultTitle.setFont(new Font("Arial", Font.BOLD, 20));

        findButton.addActionListener(e -> findBestRoute());

        panel.add(title);
        panel.add(Box.createVerticalStrut(20));
        panel.add(inputPanel);
        panel.add(Box.createVerticalStrut(20));
        panel.add(findButton);
        panel.add(Box.createVerticalStrut(25));
        panel.add(resultTitle);
        panel.add(Box.createVerticalStrut(10));
        panel.add(scrollPane);

        frame.add(heading, BorderLayout.NORTH);
        frame.add(panel, BorderLayout.CENTER);

        frame.setVisible(true);
    }

    static void findBestRoute() {

        int start = startBox.getSelectedIndex();
        int end = endBox.getSelectedIndex();

        if (start == end) {
            JOptionPane.showMessageDialog(
                null,
                "Starting point and destination cannot be same!"
            );
            return;
        }

        LocalTime departure;

        try {
            departure = LocalTime.parse(timeField.getText().trim());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(
                null,
                "Enter time in HH:mm format, for example 09:00"
            );
            return;
        }

        int startTime = departure.getHour() * 60
                      + departure.getMinute();

        int n = stops.length;

        int[] arrivalTime = new int[n];
        int[] previousNode = new int[n];
        BusEdge[] previousEdge = new BusEdge[n];
        int[] selectedDeparture = new int[n];

        Arrays.fill(arrivalTime, Integer.MAX_VALUE);
        Arrays.fill(previousNode, -1);
        Arrays.fill(selectedDeparture, -1);

        PriorityQueue<State> queue =
            new PriorityQueue<>(
                Comparator.comparingInt(s -> s.time)
            );

        arrivalTime[start] = startTime;
        queue.add(new State(start, startTime));

        // Time-dependent Dijkstra algorithm
        while (!queue.isEmpty()) {

            State current = queue.poll();

            int node = current.node;

            if (current.time != arrivalTime[node]) {
                continue;
            }

            if (node == end) {
                break;
            }

            for (BusEdge edge : edges) {

                if (edge.from != node) {
                    continue;
                }

                int busDeparture =
                    edge.nextDeparture(current.time);

                if (busDeparture == -1) {
                    continue;
                }

                int newArrival =
                    busDeparture + edge.travelTime;

                if (newArrival < arrivalTime[edge.to]) {

                    arrivalTime[edge.to] = newArrival;
                    previousNode[edge.to] = node;
                    previousEdge[edge.to] = edge;
                    selectedDeparture[edge.to] = busDeparture;

                    queue.add(
                        new State(edge.to, newArrival)
                    );
                }
            }
        }

        if (arrivalTime[end] == Integer.MAX_VALUE) {
            resultArea.setText(
                "No bus route available for this departure time."
            );
            return;
        }

        // Reconstruct journey
        ArrayList<JourneyLeg> journey = new ArrayList<>();

        int current = end;

        while (current != start) {

            int previous = previousNode[current];
            BusEdge edge = previousEdge[current];

            if (previous == -1 || edge == null) {
                resultArea.setText("Route reconstruction failed.");
                return;
            }

            journey.add(
                new JourneyLeg(
                    previous,
                    current,
                    selectedDeparture[current],
                    arrivalTime[current]
                )
            );

            current = previous;
        }

        Collections.reverse(journey);

        StringBuilder result = new StringBuilder();

        result.append("BEST AVAILABLE ROUTE\n\n");

        result.append("Starting Point: ")
              .append(stops[start]).append("\n");

        result.append("Destination: ")
              .append(stops[end]).append("\n\n");

        result.append("JOURNEY DETAILS\n");

        int previousArrival = startTime;

        for (JourneyLeg leg : journey) {

            int waitingTime = leg.departure - previousArrival;

            result.append("\n")
                  .append(stops[leg.from])
                  .append(" -> ")
                  .append(stops[leg.to])
                  .append("\n");

            result.append("Bus Departure: ")
                  .append(formatTime(leg.departure))
                  .append("\n");

            result.append("Waiting Time: ")
                  .append(waitingTime)
                  .append(" minutes\n");

            result.append("Travel Time: ")
                  .append(leg.arrival - leg.departure)
                  .append(" minutes\n");

            previousArrival = leg.arrival;
        }

        result.append("\nDeparture Requested: ")
              .append(formatTime(startTime));

        result.append("\nFinal Arrival: ")
              .append(formatTime(arrivalTime[end]));

        result.append("\nTotal Journey Time: ")
              .append(arrivalTime[end] - startTime)
              .append(" minutes");

        resultArea.setText(result.toString());
        resultArea.setCaretPosition(0);
    }

    static String formatTime(int minutes) {

        int hour = (minutes / 60) % 24;
        int minute = minutes % 60;

        LocalTime time = LocalTime.of(hour, minute);

        String formatted = time.format(
            DateTimeFormatter.ofPattern("hh:mm a")
        );

        if (minutes >= 1440) {
            formatted += " (Next day)";
        }

        return formatted;
    }
}