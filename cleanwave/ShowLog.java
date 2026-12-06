package cleanwave;
 
// Shows what the adaptive planner did in ONE mission, for explaining decisions in the demo.
// How to use: change SEED below, then right-click this file -> Run As -> Java Application.
// The Console shows:
//   1. every decision with its score and reason (the event log)
//   2. waste the camera never saw, and how close the robot came to it (camera range = 15 m)
//   3. waste that was seen but not collected, and why
//   4. every monitoring location: measured or not, normal or abnormal
public class ShowLog {
 
    static final long SEED = 0;                         // 0 = operator demo layout; try 1000, 2013, ...
    static final boolean WEAKER_CAMERA = false;         // true = use the weaker mock camera
 
    public static void main(String[] args) {
        Camera camera = WEAKER_CAMERA ? Camera.weaker() : Camera.perfect();
        Mission m = new Mission(new World(SEED), new AdaptivePlanner(), camera);
        m.run();
 
        System.out.println("=== Adaptive planner, seed " + SEED + ", " + camera.name + " camera ===");
        System.out.printf("Result: waste %d/%d, locations %d/%d, U = %.3f, returned because: %s%n%n",
                m.wasteCollected, m.world.countEligibleWaste(), m.sitesMeasured, m.world.sites.size(),
                m.getUtility(), m.returnReason);
 
        System.out.println("--- 1. Event log (time, event, details) ---");
        for (EventLog.Event e : m.log.events) {
            System.out.println(e);
        }
 
        System.out.println();
        System.out.println("--- 2. Waste the camera never saw (closest distance the robot came) ---");
        for (WasteItem w : m.world.waste) {
            if (w.phantom || w.detected) continue;
            double closest = closestDistance(m, w.location);
            String note = closest <= Settings.CAMERA_RANGE + 1 ? "   <- just outside the 15 m camera range" : "";
            System.out.printf("%-17s at %s: closest %.1f m%s%s%n", w.category, w.location, closest,
                    w.eligible ? "" : " (excluded type, never collected anyway)", note);
        }
 
        System.out.println();
        System.out.println("--- 3. Waste seen but not collected ---");
        boolean any = false;
        for (WasteItem w : m.world.waste) {
            if (!w.detected || w.collected) continue;
            any = true;
            String why;
            if (w.phantom) why = "camera false alarm: nothing was really there";
            else if (!w.eligible) why = "excluded type (FR-04), not collected on purpose";
            else if (w.attempts >= 2) why = "2 collection attempts failed, the planner gave up on it";
            else why = "not reached before the mission ended (time, energy or storage)";
            System.out.printf("waste #%d %s at %s: %s%n", w.id, w.category, w.location, why);
        }
        if (!any) System.out.println("none");
 
        System.out.println();
        System.out.println("--- 4. Monitoring locations ---");
        for (MonitoringSite s : m.world.sites) {
            String state = !s.measured ? "NOT measured" : (s.abnormal ? "measured: ABNORMAL" : "measured: normal");
            System.out.printf("location %d at %s: %s%s%n", s.id, s.location, state,
                    s.measured ? " (" + s.readingText() + ")" : "");
        }
    }
 
    private static double closestDistance(Mission m, Location target) {
        double closest = Double.MAX_VALUE;
        for (Location p : m.path) closest = Math.min(closest, p.distanceTo(target));
        return closest;
    }
}
 