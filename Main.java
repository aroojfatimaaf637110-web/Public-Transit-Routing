import javax.swing.*;
import java.awt.*;
import java.util.*;

public class Main extends JFrame {

    String[] stops = {
        "University", "Main Market", "City Center",
        "Bus Terminal", "Railway Station",
        "Hospital", "Airport"
    };

    int[][] graph = {
        {0,10,0,0,0,18,0},
        {10,0,12,0,0,17,0},
        {0,12,0,15,10,0,0},
        {0,0,15,0,12,0,20},
        {0,0,10,12,0,14,16},
        {18,17,0,0,14,0,0},
        {0,0,0,20,16,0,0}
    };

    int[] x = {90,230,390,560,490,260,680};
    int[] y = {100,70,160,90,300,330,330};

    JComboBox<String> startBox, endBox;
    JTextField timeField;
    JTextArea result;
    MapPanel map;

    int[] dist, parent, busDeparture;
    ArrayList<Integer> route = new ArrayList<>();

    ArrayList<Arc> chEdges = new ArrayList<>();
    ArrayList<Arc>[] forward, backward;
    int[] rank;
    int shortcutCount;

    static class Arc {
        int from, to, weight;

        Arc(int f, int t, int w) {
            from=f;
            to=t;
            weight=w;
        }
    }

    static class Node implements Comparable<Node> {
        int id, distance;

        Node(int i, int d) {
            id=i;
            distance=d;
        }

        public int compareTo(Node n) {
            return Integer.compare(distance,n.distance);
        }
    }

    public Main() {
        setTitle("Public Transit Routing System");
        setSize(1150,750);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        startBox=new JComboBox<>(stops);
        endBox=new JComboBox<>(stops);
        endBox.setSelectedIndex(3);
        timeField=new JTextField("09:00");

        JButton find=new JButton("Find Best Route");

        JPanel controls=new JPanel(new GridLayout(4,2,8,8));
        controls.setBorder(BorderFactory.createTitledBorder(
            "Journey Details"));

        controls.add(new JLabel("Starting Location"));
        controls.add(startBox);
        controls.add(new JLabel("Destination"));
        controls.add(endBox);
        controls.add(new JLabel("Departure Time"));
        controls.add(timeField);
        controls.add(new JLabel("Search"));
        controls.add(find);

        map=new MapPanel();

        result=new JTextArea(16,28);
        result.setEditable(false);
        result.setFont(new Font("Monospaced",Font.PLAIN,13));

        JPanel right=new JPanel(new BorderLayout(5,5));
        right.add(controls,BorderLayout.NORTH);
        right.add(new JScrollPane(result),BorderLayout.CENTER);

        add(new JLabel("PUBLIC TRANSIT ROUTING SYSTEM",
            SwingConstants.CENTER),BorderLayout.NORTH);

        add(map,BorderLayout.CENTER);
        add(right,BorderLayout.EAST);

        find.addActionListener(e -> findRoute());

        // Build Contraction Hierarchy
        buildCH();

        setVisible(true);
    }

    // Create directed edges from undirected graph
    void buildCH() {

        int n=stops.length;

        ArrayList<Arc>[] adj=new ArrayList[n];

        for(int i=0;i<n;i++)
            adj[i]=new ArrayList<>();

        for(int i=0;i<n;i++) {
            for(int j=0;j<n;j++) {
                if(graph[i][j]>0)
                    adj[i].add(new Arc(i,j,graph[i][j]));
            }
        }

        boolean[] contracted=new boolean[n];
        rank=new int[n];
        shortcutCount=0;

        // Contract nodes in increasing degree order
        Integer[] order=new Integer[n];

        for(int i=0;i<n;i++)
            order[i]=i;

        Arrays.sort(order,Comparator.comparingInt(
            i -> adj[i].size()
        ));

        chEdges.clear();

        for(int v : order) {

            ArrayList<Arc> incoming=new ArrayList<>();
            ArrayList<Arc> outgoing=new ArrayList<>();

            for(Arc e:chEdges) {
                if(e.to==v && !contracted[e.from])
                    incoming.add(e);

                if(e.from==v && !contracted[e.to])
                    outgoing.add(e);
            }

            for(Arc in:incoming) {
                for(Arc out:outgoing) {

                    int u=in.from;
                    int w=out.to;

                    if(u==w) continue;

                    int candidate=in.weight+out.weight;

                    int witness=witnessSearch(
                        u,w,v,candidate,contracted,n
                    );

                    if(witness>candidate) {
                        chEdges.add(
                            new Arc(u,w,candidate)
                        );
                        shortcutCount++;
                    }
                }
            }

            contracted[v]=true;
            rank[v]=Arrays.asList(order).indexOf(v);
        }

        forward=new ArrayList[n];
        backward=new ArrayList[n];

        for(int i=0;i<n;i++) {
            forward[i]=new ArrayList<>();
            backward[i]=new ArrayList<>();
        }

        for(Arc e:chEdges) {
            forward[e.from].add(e);
            backward[e.to].add(e);
        }
    }

    // Witness search excludes the node being contracted
    int witnessSearch(int source,int target,int excluded,
                      int limit,boolean[] contracted,int n) {

        int[] d=new int[n];
        Arrays.fill(d,Integer.MAX_VALUE);

        PriorityQueue<Node> pq=new PriorityQueue<>();

        d[source]=0;
        pq.add(new Node(source,0));

        while(!pq.isEmpty()) {

            Node current=pq.poll();

            if(current.distance!=d[current.id])
                continue;

            if(current.id==target)
                return current.distance;

            for(Arc e:chEdges) {

                if(e.from!=current.id) continue;
                if(e.to==excluded || contracted[e.to]) continue;

                int nd=current.distance+e.weight;

                if(nd<d[e.to] && nd<=limit) {
                    d[e.to]=nd;
                    pq.add(new Node(e.to,nd));
                }
            }
        }

        return Integer.MAX_VALUE;
    }

    // Bidirectional Contraction Hierarchy query
    int chQuery(int source,int target) {

        int n=stops.length;

        int[] df=new int[n];
        int[] db=new int[n];

        Arrays.fill(df,Integer.MAX_VALUE);
        Arrays.fill(db,Integer.MAX_VALUE);

        PriorityQueue<Node> pqF=new PriorityQueue<>();
        PriorityQueue<Node> pqB=new PriorityQueue<>();

        df[source]=0;
        db[target]=0;

        pqF.add(new Node(source,0));
        pqB.add(new Node(target,0));

        int best=Integer.MAX_VALUE;

        while(!pqF.isEmpty() || !pqB.isEmpty()) {

            if(!pqF.isEmpty()) {

                Node a=pqF.poll();

                if(a.distance==df[a.id]) {

                    if(db[a.id]!=Integer.MAX_VALUE)
                        best=Math.min(best,a.distance+db[a.id]);

                    for(Arc e:forward[a.id]) {

                        if(rank[e.from]>=rank[e.to])
                            continue;

                        int nd=a.distance+e.weight;

                        if(nd<df[e.to]) {
                            df[e.to]=nd;
                            pqF.add(new Node(e.to,nd));
                        }
                    }
                }
            }

            if(!pqB.isEmpty()) {

                Node b=pqB.poll();

                if(b.distance==db[b.id]) {

                    if(df[b.id]!=Integer.MAX_VALUE)
                        best=Math.min(best,b.distance+df[b.id]);

                    for(Arc e:backward[b.id]) {

                        if(rank[e.from]>=rank[e.to])
                            continue;

                        int nd=b.distance+e.weight;

                        if(nd<db[e.from]) {
                            db[e.from]=nd;
                            pqB.add(new Node(e.from,nd));
                        }
                    }
                }
            }
        }

        return best;
    }

    int toMinutes(String value) {

        String[] p=value.trim().split(":");

        if(p.length!=2)
            throw new IllegalArgumentException();

        int h=Integer.parseInt(p[0]);
        int m=Integer.parseInt(p[1]);

        if(h<0 || h>23 || m<0 || m>59)
            throw new IllegalArgumentException();

        return h*60+m;
    }

    String formatTime(int t) {
        return String.format("%02d:%02d",t/60,t%60);
    }

    // Bus every 15 minutes
    int nextBus(int time) {

        int first=360;
        int last=1320;

        if(time<first)
            return first;

        int next=first+((time-first+14)/15)*15;

        return next<=last ? next : -1;
    }

    // Time dependent Dijkstra
    void findRoute() {

        try {

            int source=startBox.getSelectedIndex();
            int destination=endBox.getSelectedIndex();

            int startTime=toMinutes(timeField.getText());

            if(source==destination) {
                JOptionPane.showMessageDialog(
                    this,"Select different locations.");
                return;
            }

            int n=stops.length;

            dist=new int[n];
            parent=new int[n];
            busDeparture=new int[n];

            Arrays.fill(dist,Integer.MAX_VALUE);
            Arrays.fill(parent,-1);

            PriorityQueue<Node> pq=new PriorityQueue<>();

            dist[source]=startTime;
            pq.add(new Node(source,startTime));

            while(!pq.isEmpty()) {

                Node current=pq.poll();

                int u=current.id;

                if(current.distance!=dist[u])
                    continue;

                if(u==destination)
                    break;

                for(int v=0;v<n;v++) {

                    if(graph[u][v]==0)
                        continue;

                    int departure=nextBus(dist[u]);

                    if(departure==-1)
                        continue;

                    int arrival=departure+graph[u][v];

                    if(arrival<dist[v]) {

                        dist[v]=arrival;
                        parent[v]=u;
                        busDeparture[v]=departure;

                        pq.add(new Node(v,arrival));
                    }
                }
            }

            if(dist[destination]==Integer.MAX_VALUE) {
                result.setText("No route available.");
                route.clear();
                map.repaint();
                return;
            }

            route.clear();

            int node=destination;

            while(node!=-1) {
                route.add(node);

                if(node==source)
                    break;

                node=parent[node];
            }

            Collections.reverse(route);

            showResult(startTime,destination);

            map.repaint();

        } catch(Exception e) {
            JOptionPane.showMessageDialog(
                this,"Enter valid time. Example: 09:30");
        }
    }

    void showResult(int startTime,int destination) {

        StringBuilder out=new StringBuilder();

        out.append("BEST ROUTE FOUND!\n");
        out.append("============================\n");

        out.append("Departure: ")
            .append(formatTime(startTime)).append("\n");

        out.append("Arrival: ")
            .append(formatTime(dist[destination])).append("\n");

        out.append("Scheduled Total Time: ")
            .append(dist[destination]-startTime)
            .append(" minutes\n\n");

        out.append("TEMPORAL DIJKSTRA ROUTE:\n");

        int current=startTime;
        int waiting=0;
        int travel=0;

        for(int i=0;i<route.size()-1;i++) {

            int a=route.get(i);
            int b=route.get(i+1);

            int wait=busDeparture[b]-current;
            int ride=graph[a][b];

            waiting+=wait;
            travel+=ride;

            out.append(stops[a]).append(" -> ")
                .append(stops[b]).append("\n");

            out.append("Bus: ")
                .append(formatTime(busDeparture[b]))
                .append("\n");

            out.append("Waiting: ")
                .append(wait).append(" min\n");

            current=dist[b];
        }

        out.append("\nTotal Waiting: ")
            .append(waiting).append(" minutes\n");

        out.append("Total Bus Travel: ")
            .append(travel).append(" minutes\n");

        // CH result is a static travel-time estimate
        int chDistance=chQuery(
            startBox.getSelectedIndex(),destination
        );

        out.append("\nCONTRACTION HIERARCHY:\n");
        out.append("Static CH Distance: ")
            .append(chDistance).append(" minutes\n");

        out.append("Shortcuts Created: ")
            .append(shortcutCount).append("\n");

        out.append("CH Query: Bidirectional Search\n");

        result.setText(out.toString());
    }

    // Graphical map
    class MapPanel extends JPanel {

        MapPanel() {
            setBackground(Color.WHITE);
            setBorder(BorderFactory.createTitledBorder(
                "Graphical Bus Network Map"));
        }

        protected void paintComponent(Graphics g) {

            super.paintComponent(g);

            Graphics2D g2=(Graphics2D)g;

            g2.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON
            );

            g2.setStroke(new BasicStroke(3));
            g2.setColor(Color.LIGHT_GRAY);

            for(int i=0;i<stops.length;i++) {
                for(int j=i+1;j<stops.length;j++) {
                    if(graph[i][j]>0)
                        g2.drawLine(x[i],y[i],x[j],y[j]);
                }
            }

            for(int i=0;i<route.size()-1;i++) {

                int a=route.get(i);
                int b=route.get(i+1);

                g2.setColor(new Color(20,150,70));
                g2.setStroke(new BasicStroke(5));

                g2.drawLine(x[a],y[a],x[b],y[b]);
            }

            for(int i=0;i<stops.length;i++) {

                g2.setColor(route.contains(i)
                    ? new Color(20,150,70)
                    : new Color(40,100,190));

                g2.fillOval(x[i]-13,y[i]-13,26,26);

                g2.setColor(Color.BLACK);
                g2.drawString(stops[i],x[i]-35,y[i]+30);
            }

            g2.drawString(
                "Blue = Bus Stop | Green = Selected Route",
                20,410
            );
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Main());
    }
}