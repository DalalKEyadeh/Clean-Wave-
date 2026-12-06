package cleanwave;
 
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
 
// Demo window: shows the three planners side by side on the same scenario.
// Press "Play" to watch the robots move. Change the seed or the mock camera to try another scenario.
// Camera vision: the circle around each robot is the camera range (15 m); the shaded band is the area
// the camera has already swept. Waste is drawn hollow until the camera reports it, then filled.
public class SimulationViewer extends JPanel {
 
    private Mission[] missions = new Mission[3];
    private int step = 0;              // current second of the replay
    private Timer timer;
    private Camera camera = Camera.perfect();
 
    private static final Color SWEPT = new Color(255, 200, 0, 45);       // area the camera has seen
    private static final Color VIEW_FILL = new Color(255, 215, 0, 90);   // camera range now
    private static final Color VIEW_EDGE = new Color(200, 140, 0);
    private static final Color SEARCH = new Color(0, 130, 140);           // search points not explored yet
 
    public SimulationViewer(long seed) {
        setPreferredSize(new Dimension(1360, 575));
        setBackground(Color.WHITE);
        loadScenario(seed);
        // every 30 ms move the replay forward by 1 seconds
        timer = new Timer(30, e -> {
            step += 1;
            if (step >= longestMission()) {
                step = longestMission();
                timer.stop();
            }
            repaint();
        });
    }
 
    public void loadScenario(long seed) {
        missions[0] = new Mission(new World(seed), new FixedRoutePlanner(), camera);
        missions[1] = new Mission(new World(seed), new NearestWastePlanner(), camera);
        missions[2] = new Mission(new World(seed), new AdaptivePlanner(), camera);
        for (Mission m : missions) {
            m.run();
        }
        step = 0;
        repaint();
    }
 
    public void setCamera(Camera c) {
        camera = c;
    }
 
    // jump the replay to a given step (used for screenshots)
    public void showStep(int s) {
        step = Math.max(0, Math.min(s, longestMission()));
        repaint();
    }
 
    private int longestMission() {
        int longest = 0;
        for (Mission m : missions) {
            longest = Math.max(longest, m.path.size() - 1);
        }
        return longest;
    }
 
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int i = 0; i < 3; i++) {
            drawMission(g2, missions[i], 20 + i * 445, 20);
        }
        drawLegend(g2, 20, 545);
    }
 
    private void drawLegend(Graphics2D g, int left, int top) {
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        int x = left;
        g.setColor(VIEW_FILL);
        g.fillOval(x, top, 14, 14);
        g.setColor(VIEW_EDGE);
        g.drawOval(x, top, 14, 14);
        g.setColor(Color.BLACK);
        g.drawString(String.format("camera range now (%.0f m)", Settings.CAMERA_RANGE), x + 20, top + 12);
        x += 190;
        g.setColor(SWEPT);
        g.fillRect(x, top, 14, 14);
        g.setColor(Color.BLACK);
        g.drawString("area the camera has swept", x + 20, top + 12);
        x += 185;
        g.setColor(new Color(240, 150, 40));
        g.drawOval(x, top + 3, 8, 8);
        g.setColor(Color.BLACK);
        g.drawString("waste not seen yet", x + 14, top + 12);
        x += 130;
        g.setColor(new Color(240, 150, 40));
        g.fillOval(x, top + 3, 8, 8);
        g.setColor(Color.BLACK);
        g.drawString("waste seen", x + 14, top + 12);
        x += 90;
        g.setColor(new Color(40, 160, 80));
        g.fillOval(x, top + 3, 8, 8);
        g.setColor(Color.BLACK);
        g.drawString("collected", x + 14, top + 12);
        x += 80;
        g.setColor(Color.GRAY);
        g.drawLine(x, top + 3, x + 7, top + 10);
        g.drawLine(x, top + 10, x + 7, top + 3);
        g.setColor(Color.BLACK);
        g.drawString("excluded type (FR-04)", x + 14, top + 12);
        x += 150;
        g.setColor(new Color(170, 60, 200));
        g.drawString("?", x, top + 12);
        g.setColor(Color.BLACK);
        g.drawString("camera false alarm", x + 12, top + 12);
        x += 135;
        g.setColor(SEARCH);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(x, top + 7, x + 8, top + 7);
        g.drawLine(x + 4, top + 3, x + 4, top + 11);
        g.setStroke(new BasicStroke(1));
        g.setColor(Color.BLACK);
        g.drawString("search point (grey = explored)", x + 14, top + 12);
        x += 200;
        g.drawString("Camera: " + camera.name, x, top + 12);
    }
 
    // Draws one mission inside a 420 x 420 pixel square.
    private void drawMission(Graphics2D g, Mission m, int left, int top) {
        int size = 420;
        double scale = size / Settings.AREA_SIZE;
        int mapTop = top + 100;
        int index = Math.min(step, m.path.size() - 1);
 
        // title and numbers
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.drawString(m.planner.getName(), left, top + 10);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        if (index >= m.path.size() - 1) {
            g.drawString(String.format("Finished: waste %d/%d, sites %d/%d, U = %.3f",
                    m.wasteCollected, m.world.countEligibleWaste(), m.sitesMeasured, m.world.sites.size(),
                    m.getUtility()), left, top + 30);
        } else {
            g.drawString("Running... step " + index, left, top + 30);
        }
        Location here = m.path.get(index);
        Location goal = index < m.goals.size() ? m.goals.get(index) : null;
        g.drawString("Heading to: " + describeGoal(m, goal), left, top + 48);
        g.drawString("Camera sees: " + cameraText(m, here, index), left, top + 66);
        // Show the decision that matches the current replay step
        if (m.planner.getName().contains("Adaptive")) {
            g.drawString("Decision: " + decisionText(m, index), left, top + 82);
        }
        
 
        // water
        g.setColor(new Color(225, 238, 248));
        g.fillRect(left, mapTop, size, size);
        g.setColor(Color.GRAY);
        g.drawRect(left, mapTop, size, size);
 
        // hidden polluted zone (light red circle)
        int r = (int) (m.world.pollutedRadius * scale);
        int cx = left + (int) (m.world.pollutedCentre.x * scale);
        int cy = mapTop + size - (int) (m.world.pollutedCentre.y * scale);
        g.setColor(new Color(255, 0, 0, 30));
        g.setClip(left, mapTop, size, size);        // do not draw outside the map
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        g.setClip(null);
 
        // camera vision: area swept so far (a thick band along the path, 2 x camera range wide)
        double viewR = Settings.CAMERA_RANGE * scale;
        g.setClip(left, mapTop, size, size);
        Path2D.Double swept = new Path2D.Double();
        for (int i = 0; i <= index; i++) {
            Location p = m.path.get(i);
            double px = left + p.x * scale, py = mapTop + size - p.y * scale;
            if (i == 0) swept.moveTo(px, py);
            else swept.lineTo(px, py);
        }
        g.setColor(SWEPT);
        g.setStroke(new BasicStroke((float) (2 * viewR), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(swept);
        g.setClip(null);
 
        // robot path so far
        g.setColor(new Color(30, 90, 170));
        g.setStroke(new BasicStroke(2));
        for (int i = 1; i <= index; i++) {
            Location a = m.path.get(i - 1);
            Location b = m.path.get(i);
            g.drawLine(left + (int) (a.x * scale), mapTop + size - (int) (a.y * scale),
                       left + (int) (b.x * scale), mapTop + size - (int) (b.y * scale));
        }
        g.setStroke(new BasicStroke(1));
 
        // waste: hollow = camera has not seen it yet, filled orange = seen, green = collected,
        // grey x = must not collect (FR-04), purple ? = camera false alarm (weaker camera only)
        boolean finished = index >= m.path.size() - 1;
        for (WasteItem w : m.world.waste) {
            int x = left + (int) (w.location.x * scale);
            int y = mapTop + size - (int) (w.location.y * scale);
            boolean seen = w.detected && w.detectedStep <= index;
            if (w.phantom) {
                if (seen) {
                    g.setColor(new Color(170, 60, 200));
                    g.setFont(new Font("SansSerif", Font.BOLD, 11));
                    g.drawString("?", x - 3, y + 4);
                }
            } else if (!w.eligible) {
                g.setColor(Color.GRAY);
                g.drawLine(x - 3, y - 3, x + 3, y + 3);
                g.drawLine(x - 3, y + 3, x + 3, y - 3);
            } else if (w.collected && (finished || robotPassed(m, w.location, index))) {
                g.setColor(new Color(40, 160, 80));
                g.fillOval(x - 4, y - 4, 8, 8);
            } else if (seen) {
                g.setColor(new Color(240, 150, 40));
                g.fillOval(x - 3, y - 3, 6, 6);
            } else {
                g.setColor(new Color(240, 150, 40));
                g.drawOval(x - 3, y - 3, 6, 6);
            }
        }
 
        // search points (Nearest Neighbour and Adaptive): where a planner goes to look for waste when it knows none.
        // Teal + = not explored yet; faint grey + = crossed off (the robot came within 25 m). The boustrophedon
        // planner does not use them: it follows its own fixed lawn-mower route.
        if (!(m.planner instanceof FixedRoutePlanner)) {
            for (int k = 0; k < m.allSearchPoints.size(); k++) {
                Location p = m.allSearchPoints.get(k);
                int sx = left + (int) (p.x * scale), sy = mapTop + size - (int) (p.y * scale);
                int explored = m.searchPointExploredStep.get(k);
                boolean done = explored >= 0 && explored <= index;
                g.setColor(done ? new Color(170, 170, 170) : SEARCH);
                g.setStroke(new BasicStroke(done ? 1f : 2f));
                g.drawLine(sx - 4, sy, sx + 4, sy);
                g.drawLine(sx, sy - 4, sx, sy + 4);
            }
            g.setStroke(new BasicStroke(1));
            // the search point the robot is heading to now: a ring
            if (goal != null && index < m.path.size() - 1 && m.allSearchPoints.contains(goal)) {
                int gx = left + (int) (goal.x * scale), gy = mapTop + size - (int) (goal.y * scale);
                g.setColor(SEARCH);
                g.setStroke(new BasicStroke(2f));
                g.drawOval(gx - 8, gy - 8, 16, 16);
                g.setStroke(new BasicStroke(1));
            }
        }
 
        // monitoring sites: white = not measured, green = normal, red = abnormal
        for (MonitoringSite s : m.world.sites) {
            int x = left + (int) (s.location.x * scale);
            int y = mapTop + size - (int) (s.location.y * scale);
            if (s.measured && (finished || robotPassed(m, s.location, index))) {
                g.setColor(s.abnormal ? Color.RED : new Color(40, 160, 80));
            } else {
                g.setColor(Color.WHITE);
            }
            g.fillRect(x - 6, y - 6, 12, 12);
            g.setColor(Color.DARK_GRAY);
            g.drawRect(x - 6, y - 6, 12, 12);
        }
 
        // base and robot
        int bx = left + (int) (m.world.base.x * scale);
        int by = mapTop + size - (int) (m.world.base.y * scale);
        g.setColor(Color.BLACK);
        g.fillRect(bx - 6, by - 6, 12, 12);
        Location robot = m.path.get(index);
        double rx = left + robot.x * scale, ry = mapTop + size - robot.y * scale;
 
        // where the planner is sending the robot now (dashed)
        if (goal != null && index < m.path.size() - 1) {
            g.setColor(new Color(10, 40, 90));
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{5, 4}, 0));
            g.drawLine((int) rx, (int) ry, left + (int) (goal.x * scale), mapTop + size - (int) (goal.y * scale));
            g.setStroke(new BasicStroke(1));
        }
 
        // what the camera sees now: a ring around every reported item and site inside the circle, with a sight line
        g.setColor(new Color(200, 120, 0));
        for (WasteItem w : m.world.waste) {
            if (!seenNow(m, w, robot, index)) continue;
            int x = left + (int) (w.location.x * scale), y = mapTop + size - (int) (w.location.y * scale);
            g.drawOval(x - 6, y - 6, 12, 12);
            g.drawLine((int) rx, (int) ry, x, y);
        }
        for (MonitoringSite s : m.world.sites) {
            if (robot.distanceTo(s.location) > Settings.CAMERA_RANGE) continue;
            int x = left + (int) (s.location.x * scale), y = mapTop + size - (int) (s.location.y * scale);
            g.drawRect(x - 9, y - 9, 18, 18);
        }
        g.setClip(left, mapTop, size, size);
        Ellipse2D.Double view = new Ellipse2D.Double(rx - viewR, ry - viewR, 2 * viewR, 2 * viewR);
        g.setColor(VIEW_FILL);
        g.fill(view);
        g.setColor(VIEW_EDGE);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(view);
        g.setStroke(new BasicStroke(1));
        g.setClip(null);
        g.setColor(new Color(10, 40, 90));
        g.fillOval(left + (int) (robot.x * scale) - 7, mapTop + size - (int) (robot.y * scale) - 7, 14, 14);
    }
 
    // Reported by the camera, inside the circle now, and not already collected.
    private boolean seenNow(Mission m, WasteItem w, Location robot, int index) {
        if (!w.detected || w.detectedStep > index) return false;
        if (robot.distanceTo(w.location) > Settings.CAMERA_RANGE) return false;
        if (w.collected && robotPassed(m, w.location, index)) return false;
        return true;
    }
 
    private String cameraText(Mission m, Location robot, int index) {
        int waste = 0, excluded = 0, alarms = 0, sites = 0;
        StringBuilder kinds = new StringBuilder();
        for (WasteItem w : m.world.waste) {
            if (!seenNow(m, w, robot, index)) continue;
            if (w.phantom) alarms++;
            else if (!w.seenEligible) excluded++;
            else {
                waste++;
                if (waste <= 3) kinds.append(kinds.length() == 0 ? "" : ", ").append(w.category);
            }
        }
        for (MonitoringSite s : m.world.sites) if (robot.distanceTo(s.location) <= Settings.CAMERA_RANGE) sites++;
        if (waste + excluded + alarms + sites == 0) return "nothing";
        StringBuilder t = new StringBuilder();
        if (waste > 0) t.append(waste).append(" waste (").append(kinds).append(waste > 3 ? ", ..." : "").append(")");
        if (excluded > 0) t.append(t.length() == 0 ? "" : "; ").append(excluded).append(" excluded type");
        if (alarms > 0) t.append(t.length() == 0 ? "" : "; ").append(alarms).append(" false alarm");
        if (sites > 0) t.append(t.length() == 0 ? "" : "; ").append(sites).append(" monitoring site");
        return t.toString();
    }
 
    private String describeGoal(Mission m, Location goal) {
        if (goal == null) return "-";
        if (goal.distanceTo(m.world.base) < 0.01) return "base (return)";
        for (MonitoringSite s : m.world.sites) {
            if (goal.distanceTo(s.location) < 0.01) return (s.measured && s.abnormal ? "revisit site " : "monitoring site ") + s.id;
        }
        for (WasteItem w : m.world.waste) {
            if (goal.distanceTo(w.location) < 0.01) return "waste #" + w.id + " (" + w.category + ")";
        }
        for (Location p : m.allSearchPoints) {
            if (goal.distanceTo(p) < 0.01) return "search point " + p + " (nothing seen, exploring)";
        }
        return "route point " + goal;
    }
    
 // Show the Adaptive planner decision for the current replay step
    private String decisionText(Mission m, int index) {
        if (index < 0 || index >= m.decisionHistory.size()) {
            return "-";
        }
 
        Target t = m.decisionHistory.get(index);
 
        if (t == null) {
            return "-";
        }
 
        if (t.type == Target.WASTE) {
            return String.format("Waste selected | Score: %.2f | Action: Collect", t.score);
        }
 
        if (t.type == Target.SITE) {
            return String.format("Monitoring site selected | Score: %.2f | Action: Monitor", t.score);
        }
 
        if (t.type == Target.WAYPOINT) {
            return "Search point | Action: Explore";
        }
 
        return "-";
    }
 
    // Has the robot already been at this location during the replay?
    private boolean robotPassed(Mission m, Location place, int index) {
        for (int i = 0; i <= index; i++) {
            if (m.path.get(i).distanceTo(place) < 2) return true;
        }
        return false;
    }
    
 // Explain why the Adaptive planner selected this target
    private String decisionReason(Mission m, Location goal) {
        if (goal == null) return "-";
 
        if (m.decisionHistory.isEmpty()) return "-";
 
        Target last = m.decisionHistory.get(m.decisionHistory.size() - 1);
 
        if (last.type == Target.WASTE) {
            return String.format("Waste selected | Score: %.2f | Action: Collect", last.score);
        }
 
        if (last.type == Target.SITE) {
            return String.format("Monitoring site selected | Score: %.2f | Action: Monitor", last.score);
        }
 
        return "Search point";
    }
 
    public static void main(String[] args) {
        JFrame frame = new JFrame("Clean Wave - planner simulation");
        SimulationViewer viewer = new SimulationViewer(1000);
 
        JButton play = new JButton("Play");
        play.addActionListener(e -> {
            if (viewer.step >= viewer.longestMission()) viewer.step = 0;
            viewer.timer.start();
        });
        JButton pause = new JButton("Pause");
        pause.addActionListener(e -> viewer.timer.stop());
 
        JTextField seedField = new JTextField("1000", 6);
        JComboBox<String> cameraBox = new JComboBox<>(new String[]{"perfect", "weaker"});
        JButton load = new JButton("Load scenario");
        load.addActionListener(e -> {
            viewer.timer.stop();
            viewer.setCamera("weaker".equals(cameraBox.getSelectedItem()) ? Camera.weaker() : Camera.perfect());
            viewer.loadScenario(Long.parseLong(seedField.getText().trim()));
        });
 
        JPanel buttons = new JPanel();
        buttons.add(play);
        buttons.add(pause);
        buttons.add(new JLabel("Seed (0 = operator demo layout):"));
        buttons.add(seedField);
        buttons.add(new JLabel("Camera:"));
        buttons.add(cameraBox);
        buttons.add(load);
 
        frame.add(buttons, BorderLayout.NORTH);
        frame.add(viewer, BorderLayout.CENTER);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}