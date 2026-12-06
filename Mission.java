package cleanwave;
 
import java.util.ArrayList;
import java.util.Random;
 
// Runs one cleaning mission with one planner (MISSION in the class diagram).
// One loop = one second of simulated time.
// The safety check (isSafe) lives here, so ALL planners use the same rules:
// differences in results then come from planning, not from different rules.
public class Mission {
    public World world;
    public Robot robot;
    public Planner planner;
    public Camera camera;
    public EventLog log = new EventLog();
    public double time = 0;
    private Random random;         // collection success (same stream for every planner)
    private Random cameraRandom;   // mock camera draws
 
    // results
    public int wasteCollected = 0;
    public int sitesMeasured = 0;
    public int abnormalFound = 0;
    public int revisits = 0;
    public String returnReason = "";
    public double lowestReserveMargin = Double.MAX_VALUE;  // battery minus 128 Wh, should never go below 0
    public boolean storageWasFull = false;
    public boolean returnedRightAfterFull = false;
    public boolean collectedAfterFull = false;
    public int decisions = 0;
    public double slowestDecisionMs = 0;
    public double totalDecisionMs = 0;
    public int anomalies = 0;
 
    // AC1: shared safety check
    public int acceptedDestinations = 0;
    public int unsafeDestinations = 0;   // planner picked a destination that fails the shared check (must be 0)
    public int excludedSelected = 0;     // excluded items (FR-04) picked as a destination
    public int excludedCollected = 0;    // excluded items (FR-04) collected (must always be 0)
 
    // AC5: replan at the next planner step after new waste or an anomaly
    public int replanEvents = 0;
    public int fastReplans = 0;
 
    // AC6: warnings and alerts
    public int lowBatteryWarnings = 0;
    public int storageAlerts = 0;
 
    // mock camera
    public int cameraReportedEligible = 0;   // detections reported as collectable (including false alarms)
    public int cameraCorrectEligible = 0;    // of those, really collectable
    public int falseTrips = 0;               // trips to a false alarm or to an excluded item reported as collectable
 
    public ArrayList<Location> path = new ArrayList<>();   // for drawing the route
    public ArrayList<Target> decisionHistory = new ArrayList<>();// Stores the targets selected by the planner for decision tracking
    public ArrayList<Location> goals = new ArrayList<>();  // where the robot was heading at each step (viewer)
    public ArrayList<Target> lastCandidates = new ArrayList<>();   // scored candidates of the last adaptive decision (log)
    // search points, for the viewer: every point at the start, and the replay step at which each was crossed off
    public ArrayList<Location> allSearchPoints = new ArrayList<>();
    public ArrayList<Integer> searchPointExploredStep = new ArrayList<>();   // -1 = never explored
 
    private int rejectEnergy, rejectTime, rejectArea, rejectStorage;
    private boolean lowWarned = false;
    private boolean storageAlerted = false;
    private int nextPhantomId = 100000;
 
    public Mission(World world, Planner planner) {
        this(world, planner, Camera.perfect());
    }
 
    public Mission(World world, Planner planner, Camera camera) {
        this.world = world;
        this.planner = planner;
        this.camera = camera;
        this.robot = new Robot(world.base);
        this.random = new Random(world.seed);                  // same random numbers for every planner
        this.cameraRandom = new Random(world.seed * 7919 + 17);
        for (Location p : world.searchPoints) {
            allSearchPoints.add(p);
            searchPointExploredStep.add(-1);
        }
    }
 
    public void run() {
        Target target = null;
        boolean replan = true;
        boolean returning = false;
        double pendingEvent = -1;   // time of new waste / anomaly that needs a new decision
        path.add(robot.location);
        goals.add(null);
        log.add(time, "START", String.format("%s, camera %s, seed %d, battery %.1f Wh, storage %.0f%%",
                planner.getName(), camera.name, world.seed, robot.battery.getEnergy(), 100 * robot.storage.getOccupancy()));
        checkAlerts();
        
        
 
        while (time < Settings.MISSION_TIME + 3600) {   // the extra hour is just a safety stop
 
            // FR-12 / FR-06: check if the robot must go home
            if (!returning) {
                String reason = checkReturn();
                if (reason != null) {
                    returning = true;
                    returnReason = reason;
                    if (storageWasFull) returnedRightAfterFull = reason.equals("storage full");
                    log.add(time, "RETURN", returnText(reason));
                    if (pendingEvent >= 0) {           // the decision after the event is "go home"
                        if (time - pendingEvent <= 1) fastReplans++;
                        pendingEvent = -1;
                    }
                }
            }
 
            // FR-10 / FR-11: choose a new destination when needed
            if (!returning && (target == null || replan)) {
                rejectEnergy = rejectTime = rejectArea = rejectStorage = 0;
                long start = System.nanoTime();
                target = planner.chooseNextTarget(this);
                
          
                
                
                
                double ms = (System.nanoTime() - start) / 1_000_000.0;
                slowestDecisionMs = Math.max(slowestDecisionMs, ms);
                totalDecisionMs += ms;
                decisions++;
                replan = false;
                if (pendingEvent >= 0) {
                    if (time - pendingEvent <= 1) fastReplans++;
                    pendingEvent = -1;
                }
                if (target == null) {
                    returning = true;
                    returnReason = "nothing reachable";
                    log.add(time, "RETURN", "nothing reachable; " + rejectText());
                } else {
                    String why = safetyReason(target);   // the same check again, as a safety net
                    if (why != null) {
                        unsafeDestinations++;
                        log.add(time, "BLOCKED", target.describe() + ": " + why);
                        returning = true;
                        returnReason = "blocked: " + why;
                        target = null;
                    } else {
                        acceptedDestinations++;
                        if (target.type == Target.WASTE && !target.waste.eligible) excludedSelected++;
                        log.add(time, "ACCEPT", target.describe() + scoreText(target) + String.format(
                                " (energy after task and return %.1f Wh, reserve %.0f Wh); %s",
                                robot.battery.getEnergy() - energyNeeded(target), Settings.RESERVE, rejectText()));
                    }
                }
            }
 
            // move one second
            Location goal = returning ? world.base : target.location;
            robot.moveTowards(goal);
            time = time + 1;
            path.add(robot.location);
            goals.add(goal);
            // Save the target that was active at this simulation step
            decisionHistory.add(target);
            lowestReserveMargin = Math.min(lowestReserveMargin, robot.battery.getEnergy() - Settings.RESERVE);
            checkAlerts();
            removeExploredSearchPoints();
 
            // camera: new waste or a nearby site seen -> replan (FR-11)
            if (detectWaste()) {
                replan = true;
                if (!returning && pendingEvent < 0) {
                    replanEvents++;
                    pendingEvent = time;
                }
            }
            if (noticeSites()) replan = true;
 
            // arrived?
            if (robot.location.distanceTo(goal) < 1.5) {
                if (returning) {
                    log.add(time, "END", String.format("back at base: battery %.1f Wh, storage %.0f%%, U = %.3f",
                            robot.battery.getEnergy(), 100 * robot.storage.getOccupancy(), getUtility()));
                    break;   // back at base, mission over
                }
                boolean anomaly = doTask(target);
                checkAlerts();
                if (pendingEvent >= 0) pendingEvent = time;   // no new decision is possible during the task itself
                if (anomaly && pendingEvent < 0) {
                    replanEvents++;
                    pendingEvent = time;
                }
                target = null;
            }
        }
    }
 
    // Returns the reason to go home, or null if the mission can continue.
    String checkReturn() {
        double toBase = robot.location.distanceTo(world.base);
        if (robot.storage.isFull()) {
            return "storage full";
        }
        if (robot.battery.mustReturn(toBase)) {
            return "battery reserve";
        }
        if (time + toBase / Settings.SPEED * Settings.SAFETY_FACTOR + 1 >= Settings.MISSION_TIME) {
            return "time limit";
        }
        return null;
    }
 
    private String returnText(String reason) {
        double toBase = robot.location.distanceTo(world.base);
        if (reason.equals("storage full")) {
            return String.format("storage full: %.0f%% >= %.0f%% (FR-06)", 100 * robot.storage.getOccupancy(),
                    100 * Settings.STORAGE_LIMIT);
        }
        if (reason.equals("battery reserve")) {
            return String.format("battery reserve: %.1f Wh <= %.1f Wh to return + %.0f Wh reserve (FR-12)",
                    robot.battery.getEnergy(), Battery.energyForDistance(toBase), Settings.RESERVE);
        }
        return String.format("time limit: %.0f s used, %.0f s needed to return, limit %.0f s", time,
                toBase / Settings.SPEED * Settings.SAFETY_FACTOR, Settings.MISSION_TIME);
    }
 
    // FR-13 low-battery warning and FR-17 storage alert, logged once each when the limit is crossed.
    void checkAlerts() {
        if (!lowWarned && robot.battery.isLow()) {
            lowWarned = true;
            lowBatteryWarnings++;
            log.add(time, "WARNING", String.format("low battery: %.2f Wh < %.0f Wh (FR-13)",
                    robot.battery.getEnergy(), Settings.LOW_BATTERY));
        }
        if (!storageAlerted && robot.storage.isFull()) {
            storageAlerted = true;
            storageAlerts++;
            storageWasFull = true;
            log.add(time, "ALERT", String.format("storage %.1f%% >= %.0f%% (FR-17)",
                    100 * robot.storage.getOccupancy(), 100 * Settings.STORAGE_LIMIT));
        }
    }
 
    // ---- the shared safety check (used by ALL planners) ----
 
    // Can the robot go to this target, do the task and still get home with the reserve, in time?
    // Planners call this; rejected candidates are counted for the log.
    public boolean isSafe(Target t) {
        String why = safetyReason(t);
        if (why == null) return true;
        if (why.startsWith("outside")) rejectArea++;
        else if (why.startsWith("storage")) rejectStorage++;
        else if (why.startsWith("energy")) rejectEnergy++;
        else rejectTime++;
        return false;
    }
 
    // Same check without counting (kept for older code).
    public boolean canReach(Target t) {
        return safetyReason(t) == null;
    }
 
    // null = safe, otherwise the reason it is not.
    public String safetyReason(Target t) {
        if (!t.location.isInsideArea()) {
            return "outside the mission area";
        }
        if (t.type == Target.WASTE && robot.storage.isFull()) {
            return "storage full (FR-05)";
        }
        double energyLeft = robot.battery.getEnergy() - energyNeeded(t);
        if (!(energyLeft > Settings.RESERVE)) {
            return String.format("energy: needs %.1f Wh, only %.1f Wh above the reserve",
                    energyNeeded(t), robot.battery.getEnergy() - Settings.RESERVE);
        }
        double there = robot.location.distanceTo(t.location);
        double back = t.location.distanceTo(world.base);
        double timeNeeded = there / Settings.SPEED + t.taskTime() + back / Settings.SPEED * Settings.SAFETY_FACTOR;
        if (!(time + timeNeeded + 1 < Settings.MISSION_TIME)) {
            return String.format("time: needs %.0f s, only %.0f s left", timeNeeded, Settings.MISSION_TIME - time);
        }
        return null;
    }
 
    // trip + task + return energy, with the safety factor
    private double energyNeeded(Target t) {
        double there = robot.location.distanceTo(t.location);
        double back = t.location.distanceTo(world.base);
        return Battery.energyForDistance(there) + taskEnergy(t) + Battery.energyForDistance(back);
    }
 
    // Adaptive planner only: S = 0.4 W + 0.4 Q + 0.2 D of the chosen target, how much waste is known,
    // and the best waste candidate it did not choose (to explain why a site can beat waste).
    private String scoreText(Target chosen) {
        if (Double.isNaN(chosen.w)) return "";
        int known = 0;
        for (WasteItem w : world.waste) if (w.isTarget()) known++;
        String s = String.format("; S = 0.4 x W %.2f + 0.4 x Q %.2f + 0.2 x D %.2f = %.3f; known waste %d",
                chosen.w, chosen.q, chosen.d, chosen.score, known);
        Target bestWaste = null;
        for (Target t : lastCandidates) {
            if (t != chosen && t.type == Target.WASTE && (bestWaste == null || t.score > bestWaste.score)) bestWaste = t;
        }
        if (chosen.type != Target.WASTE && bestWaste != null) {
            s += String.format("; best waste %s had S = 0.4 x W %.2f + 0.4 x Q %.2f + 0.2 x D %.2f = %.3f",
                    bestWaste.describe(), bestWaste.w, bestWaste.q, bestWaste.d, bestWaste.score);
        }
        return s;
    }
 
    private String rejectText() {
        int total = rejectEnergy + rejectTime + rejectArea + rejectStorage;
        if (total == 0) return "no candidates rejected";
        return String.format("rejected %d candidates (energy %d, time %d, area %d, storage %d)",
                total, rejectEnergy, rejectTime, rejectArea, rejectStorage);
    }
 
    private double taskEnergy(Target t) {
        double watts = Settings.IDLE_POWER;
        if (t.type == Target.WASTE) watts += Settings.COLLECTOR_POWER;
        return watts * t.taskTime() / 3600.0 * Settings.SAFETY_FACTOR;
    }
 
    // ---- tasks ----
 
    // Do the work at the target. Returns true if a water-quality anomaly was found.
    private boolean doTask(Target t) {
        // make sure the task itself will not break the reserve or the time limit
        Target here = new Target(t.type, robot.location);
        String why = safetyReason(here);
        if (why != null && t.type != Target.WAYPOINT && t.type != Target.PARTIAL) {
            log.add(time, "REJECT", "task at " + t.describe() + ": " + why);
            return false;
        }
 
        if (t.type == Target.WASTE) {
            WasteItem w = t.waste;
            // close look before collecting (assumed reliable): false alarm or excluded type -> do not collect
            if (w.phantom) {
                w.dismissed = true;
                falseTrips++;
                log.add(time, "FALSE", "waste #" + w.id + ": nothing here (camera false alarm)");
                return false;
            }
            if (!w.eligible) {
                w.dismissed = true;
                falseTrips++;
                log.add(time, "REJECT", "waste #" + w.id + " is " + w.category + ": excluded type, not collected (FR-04)");
                return false;
            }
            if (!w.isTarget() || robot.storage.isFull()) return false;   // FR-05
            if (storageWasFull) collectedAfterFull = true;
            time += Settings.COLLECT_TIME;
            robot.battery.use(Settings.IDLE_POWER + Settings.COLLECTOR_POWER, Settings.COLLECT_TIME);
            w.attempts++;
            if (random.nextDouble() < Settings.COLLECT_SUCCESS) {
                w.collected = true;
                w.collectedTime = time;
                wasteCollected++;
                if (!w.eligible) excludedCollected++;
                robot.storage.add(w.volume);
                log.add(time, "COLLECT", String.format("waste #%d %s, storage %.0f%%", w.id, w.category,
                        100 * robot.storage.getOccupancy()));
            } else {
                log.add(time, "COLLECT", "waste #" + w.id + ": attempt " + w.attempts + " failed");
            }
        } else if (t.type == Target.SITE) {
            time += Settings.MEASURE_TIME;
            robot.battery.use(Settings.IDLE_POWER, Settings.MEASURE_TIME);
            t.site.measure(time);
            sitesMeasured++;
            log.add(time, "READING", "site " + t.site.id + " " + t.site.location + ": " + t.site.readingText()
                    + (t.site.abnormal ? " -> ABNORMAL (FR-08), queued for revisit" : " -> normal"));
            if (t.site.abnormal) {                                     // FR-08
                abnormalFound++;
                anomalies++;
                return true;
            }
        } else if (t.type == Target.REVISIT) {
            time += Settings.MEASURE_TIME;
            robot.battery.use(Settings.IDLE_POWER, Settings.MEASURE_TIME);
            t.site.remeasure(time);
            revisits++;
            log.add(time, "REVISIT", "site " + t.site.id + ": " + t.site.readingText()
                    + (t.site.abnormal ? " -> still abnormal" : " -> now normal"));
        } else if (t.type == Target.WAYPOINT) {
            planner.reachedWaypoint();
        }
        return false;
    }
 
    // ---- mock camera ----
 
    // Detections within camera range. Returns true if new waste reported as collectable was seen.
    private boolean detectWaste() {
        boolean newWaste = false;
        for (WasteItem w : world.waste) {
            if (w.detected || w.phantom) continue;
            double d = robot.location.distanceTo(w.location);
            if (d > Settings.CAMERA_RANGE) continue;
            w.cameWithinRange = true;
            if (cameraRandom.nextDouble() < camera.detectChance(d)) {
                w.detected = true;
                w.detectedStep = path.size() - 1;
                w.seenEligible = w.eligible;
                if (cameraRandom.nextDouble() < camera.wrongClass) w.seenEligible = !w.eligible;
                if (w.seenEligible) {
                    cameraReportedEligible++;
                    if (w.eligible) cameraCorrectEligible++;
                    newWaste = true;
                }
            }
        }
        // false alarm: the camera reports waste where there is none
        if (camera.falseAlarmsPerMin > 0 && cameraRandom.nextDouble() < camera.falseAlarmsPerMin / 60.0) {
            double angle = cameraRandom.nextDouble() * 2 * Math.PI;
            double dist = cameraRandom.nextDouble() * Settings.CAMERA_RANGE;
            double x = Math.max(0, Math.min(Settings.AREA_SIZE, robot.location.x + Math.cos(angle) * dist));
            double y = Math.max(0, Math.min(Settings.AREA_SIZE, robot.location.y + Math.sin(angle) * dist));
            WasteItem p = new WasteItem(nextPhantomId++, new Location(x, y), "false alarm", false, 0);
            p.phantom = true;
            p.detected = true;
            p.detectedStep = path.size() - 1;
            p.seenEligible = true;
            world.waste.add(p);
            cameraReportedEligible++;
            newWaste = true;
        }
        return newWaste;
    }
 
    // Returns true the first time an unmeasured site comes within camera range,
    // so every planner gets the chance to stop and measure it.
    private boolean noticeSites() {
        boolean newSite = false;
        for (MonitoringSite s : world.sites) {
            if (!s.noticed && !s.measured && robot.location.distanceTo(s.location) <= Settings.CAMERA_RANGE) {
                s.noticed = true;
                newSite = true;
            }
        }
        return newSite;
    }
 
    private void removeExploredSearchPoints() {
        for (int i = world.searchPoints.size() - 1; i >= 0; i--) {
            if (robot.location.distanceTo(world.searchPoints.get(i)) <= 25) {
                int k = allSearchPoints.indexOf(world.searchPoints.get(i));
                if (k >= 0) searchPointExploredStep.set(k, path.size() - 1);
                world.searchPoints.remove(i);
            }
        }
    }
 
    // ---- results ----
 
    // NFR-09: U = 0.5 (eligible waste collected / eligible waste) + 0.5 (priority monitoring locations visited / total)
    public double getUtility() {
        double wasteScore = (double) wasteCollected / world.countEligibleWaste();
        double siteScore = (double) sitesMeasured / world.sites.size();
        return 0.5 * wasteScore + 0.5 * siteScore;
    }
 
    // Camera recall: collectable items reported as collectable / collectable items that came within range.
    public int[] cameraRecallCounts() {
        int inRange = 0, found = 0;
        for (WasteItem w : world.waste) {
            if (w.phantom || !w.eligible || !w.cameWithinRange) continue;
            inRange++;
            if (w.detected && w.seenEligible) found++;
        }
        return new int[]{found, inRange};
    }
}
 