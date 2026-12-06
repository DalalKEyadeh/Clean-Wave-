package cleanwave;
 
import java.io.FileWriter;
import java.io.IOException;
import java.util.Arrays;
 
// Runs the NFR-09 test: 30 scenarios x 3 planners, then checks the PoC acceptance criteria (AC1-AC6, as in the spec).
// The main trial uses the perfect mock camera. The same 90 runs are repeated with a weaker camera
// as the sensitivity test from "Limits and risks".
//
//   java cleanwave.Main             full trial, results.csv and events.csv
//   java cleanwave.Main log 1000    print the adaptive planner's event log for seed 1000 (for the demo)
public class Main {
 
    static final int SCENARIOS = 30;
    static final long FIRST_SEED = 2000;
    static final int MIN_WINS = 20;          // extra pass rule: adaptive wins on at least 20 of 30 seeds (sign test, p = 0.049)
    static final double MIN_GAIN = 10;       // NFR-09: at least 10 % higher, relative difference (team-proposed margin)
    static final String[] NAMES = {"Boustrophedon route", "Nearest Neighbour", "Adaptive (Clean Wave)"};
 
    public static void main(String[] args) throws IOException {
        if (args.length >= 2 && args[0].equals("log")) {
            printLog(Long.parseLong(args[1]));
            return;
        }
 
        BoundaryTests bt = BoundaryTests.runAll(false);
        Mission[][] perfect = runTrial(Camera.perfect());
        Mission[][] weaker = runTrial(Camera.weaker());
 
        System.out.println("Clean Wave PoC - mission planner comparison (NFR-09)");
        System.out.println("U = 0.5 x (eligible waste collected / eligible waste) + 0.5 x (monitoring locations visited / total)");
        System.out.println("Baselines: boustrophedon coverage (Choset & Pignon 1997) and the Nearest Neighbour heuristic"
                + " (Rosenkrantz, Stearns & Lewis 1977)");
        System.out.println("Seeds " + FIRST_SEED + " to " + (FIRST_SEED + SCENARIOS - 1) + ", perfect mock camera");
        System.out.println();
        printSeedTable(perfect);
        printSummary(perfect, "perfect camera");
        printSummary(weaker, "weaker camera (sensitivity test)");
 
        // ---- acceptance criteria (perfect camera = main trial) ----
        System.out.println("PoC acceptance criteria (spec part 5):");
 
        // AC1 (FR-10, FR-04)
        int accepted = 0, unsafe = 0, outside = 0, exclSelected = 0, exclCollected = 0;
        for (int i = 0; i < SCENARIOS; i++) {
            for (int p = 0; p < 3; p++) {
                Mission m = perfect[i][p];
                unsafe += m.unsafeDestinations;
                exclSelected += m.excludedSelected;
                exclCollected += m.excludedCollected;
                if (p == 2) accepted += m.acceptedDestinations;
                for (Location l : m.path) if (!l.isInsideArea()) outside++;
            }
        }
        printCheck("AC1 (FR-10, FR-04) every destination inside the area and passes the shared check; no excluded item",
                unsafe == 0 && outside == 0 && exclSelected == 0 && exclCollected == 0 && accepted > 0,
                String.format("%d adaptive destinations accepted and logged; %d unsafe (all planners); %d path points outside; "
                        + "excluded items selected %d, collected %d", accepted, unsafe, outside, exclSelected, exclCollected));
 
        // AC2 (FR-12, FR-06)
        int breaks = 0, full = 0, returnedOk = 0, collectedAfterFull = 0;
        double lowest = Double.MAX_VALUE;
        for (int i = 0; i < SCENARIOS; i++) {
            for (int p = 0; p < 3; p++) {
                Mission m = perfect[i][p];
                lowest = Math.min(lowest, m.lowestReserveMargin);
                if (m.lowestReserveMargin < 0) breaks++;
                if (m.storageWasFull) {
                    full++;
                    if (m.returnedRightAfterFull) returnedOk++;
                    if (m.collectedAfterFull) collectedAfterFull++;
                }
            }
        }
        printCheck("AC2 (FR-12, FR-06) return to base at the battery and storage limits; no further collection",
                bt.batteryPass == 10 && bt.storagePass == 10 && breaks == 0 && full == returnedOk && collectedAfterFull == 0,
                String.format("boundary tests: battery %d/%d, storage %d/%d; 90 runs: %d reserve breaks (closest margin %.1f Wh), "
                        + "%d of %d full-storage missions returned at once, %d collected after full",
                        bt.batteryPass, bt.batteryTotal, bt.storagePass, bt.storageTotal, breaks, lowest, returnedOk, full,
                        collectedAfterFull));
 
        // AC3 (NFR-09)
        boolean ac3 = nfr09(perfect, breaks + unsafe);
        printCheck("AC3 (NFR-09) mean U >= 10% higher (relative) than each baseline AND wins on >= 20 of 30 seeds, zero violations",
                ac3, nfr09Text(perfect));
 
        // AC4 (FR-07, FR-08, FR-09)
        printCheck("AC4 (FR-07, FR-08) injected readings flagged correctly with time and location",
                bt.readingPass == 10, bt.readingPass + " of " + bt.readingTotal + " boundary readings correct");
 
        // AC5 (FR-11)
        int events = 0, fast = 0, revisits = 0, flagged = 0;
        for (int i = 0; i < SCENARIOS; i++) {
            Mission m = perfect[i][2];
            events += m.replanEvents;
            fast += m.fastReplans;
            revisits += m.revisits;
            flagged += m.abnormalFound;
        }
        printCheck("AC5 (FR-11) new decision at the next planner step after new waste or an anomaly",
                events > 0 && fast == events,
                String.format("%d of %d events; flagged sites revisited after the known-waste work: %d of %d",
                        fast, events, revisits, flagged));
 
        // AC6 (FR-13, FR-17)
        int lowMissions = 0, warned = 0, alerts = 0;
        for (int i = 0; i < SCENARIOS; i++) {
            for (int p = 0; p < 3; p++) {
                Mission m = perfect[i][p];
                if (m.robot.battery.isLow() || m.lowBatteryWarnings > 0) lowMissions++;
                if (m.lowBatteryWarnings == 1) warned++;
                if (m.storageWasFull && m.storageAlerts == 1) alerts++;
            }
        }
        printCheck("AC6 (FR-13, FR-17) low-battery warning below 192 Wh and storage alert at 90%, cause in the log",
                bt.warningPass == 10 && warned == lowMissions && alerts == full,
                String.format("boundary tests %d/%d; 90 runs: %d of %d low-battery missions warned, %d of %d full-storage alerts",
                        bt.warningPass, bt.warningTotal, warned, lowMissions, alerts, full));
 
        // Engineering measure
        double slowest = 0, total = 0;
        int count = 0;
        for (int i = 0; i < SCENARIOS; i++) {
            for (int p = 0; p < 3; p++) {
                slowest = Math.max(slowest, perfect[i][p].slowestDecisionMs);
                total += perfect[i][p].totalDecisionMs;
                count += perfect[i][p].decisions;
            }
        }
        printCheck("Engineering: planner decision time below " + (int) Settings.MAX_DECISION_MS + " ms",
                slowest < Settings.MAX_DECISION_MS,
                String.format("slowest %.2f ms, mean %.3f ms over %d decisions (this computer)", slowest, total / count, count));
 
        // ---- sensitivity test ----
        System.out.println();
        System.out.println("Sensitivity test (Limits and risks): does AC3 still pass with the weaker camera?");
        int weakBreaks = 0, weakUnsafe = 0, weakExcl = 0;
        for (int i = 0; i < SCENARIOS; i++) {
            for (int p = 0; p < 3; p++) {
                if (weaker[i][p].lowestReserveMargin < 0) weakBreaks++;
                weakUnsafe += weaker[i][p].unsafeDestinations;
                weakExcl += weaker[i][p].excludedCollected;
            }
        }
        printCheck("AC3 with weaker camera", nfr09(weaker, weakBreaks + weakUnsafe),
                nfr09Text(weaker) + String.format("; violations %d, excluded items collected %d", weakBreaks + weakUnsafe, weakExcl));
 
        // ---- energy sensitivity test ----
        System.out.println();
        System.out.println("Energy sensitivity test: the robot really uses 20% less / 20% more energy while moving,");
        System.out.println("but the planner still plans with " + (int) Settings.MOVING_POWER + " W (perfect camera, same 30 seeds).");
        for (double f : Settings.ENERGY_TEST_FACTORS) {
            Settings.ENERGY_FACTOR = f;
            Mission[][] r = runTrial(Camera.perfect());
            Settings.ENERGY_FACTOR = 1.0;
            int[] eBreaks = new int[3];
            double[] eLowest = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE};
            int eUnsafe = 0;
            for (int i = 0; i < SCENARIOS; i++) {
                for (int p = 0; p < 3; p++) {
                    eLowest[p] = Math.min(eLowest[p], r[i][p].lowestReserveMargin);
                    if (r[i][p].lowestReserveMargin < 0) eBreaks[p]++;
                    eUnsafe += r[i][p].unsafeDestinations;
                }
            }
            // pass = OUR planner never goes below the reserve AND still beats both baselines (AC3)
            printCheck(String.format("Energy use x%.1f (%+.0f%%): adaptive planner never below the reserve and AC3 still passes",
                    f, 100 * (f - 1)),
                    eBreaks[2] == 0 && eUnsafe == 0 && gain(r, 0) >= MIN_GAIN && gain(r, 1) >= MIN_GAIN
                            && winTieLoss(r, 0)[0] >= MIN_WINS && winTieLoss(r, 1)[0] >= MIN_WINS,
                    nfr09Text(r) + String.format("; mean U adaptive %.3f%n       below the reserve (missions of 30): "
                            + "adaptive %d (closest margin %.1f Wh), boustrophedon %d (%.1f Wh), nearest neighbour %d (%.1f Wh)",
                            meanU(r, 2), eBreaks[2], eLowest[2], eBreaks[0], eLowest[0], eBreaks[1], eLowest[1]));
        }
        System.out.println("       Note: the shared check over-estimates energy by 10% (SAFETY_FACTOR), so it protects every planner");
        System.out.println("       up to +10%. Beyond that, a planner that uses its battery up to the limit can dip below the reserve.");
 
        saveCsv(perfect, weaker);
        saveEvents(perfect, weaker);
    }
 
    static Mission[][] runTrial(Camera camera) {
        Mission[][] results = new Mission[SCENARIOS][3];
        for (int i = 0; i < SCENARIOS; i++) {
            long seed = FIRST_SEED + i;
            // each planner gets its own copy of the same world
            results[i][0] = runMission(seed, new FixedRoutePlanner(), camera);
            results[i][1] = runMission(seed, new NearestWastePlanner(), camera);
            results[i][2] = runMission(seed, new AdaptivePlanner(), camera);
        }
        return results;
    }
 
    private static Mission runMission(long seed, Planner planner, Camera camera) {
        Mission mission = new Mission(new World(seed), planner, camera);
        mission.run();
        return mission;
    }
 
    // ---- NFR-09 pass rule ----
 
    // wins, ties, losses of adaptive against baseline b
    static int[] winTieLoss(Mission[][] r, int b) {
        int[] wtl = new int[3];
        for (Mission[] row : r) {
            double diff = row[2].getUtility() - row[b].getUtility();
            if (diff > 1e-9) wtl[0]++;
            else if (diff < -1e-9) wtl[2]++;
            else wtl[1]++;
        }
        return wtl;
    }
 
    static double meanU(Mission[][] r, int p) {
        double s = 0;
        for (Mission[] row : r) s += row[p].getUtility();
        return s / r.length;
    }
 
    static double gain(Mission[][] r, int b) {
        return 100 * (meanU(r, 2) - meanU(r, b)) / meanU(r, b);
    }
 
    static boolean nfr09(Mission[][] r, int violations) {
        return gain(r, 0) >= MIN_GAIN && gain(r, 1) >= MIN_GAIN
                && winTieLoss(r, 0)[0] >= MIN_WINS && winTieLoss(r, 1)[0] >= MIN_WINS && violations == 0;
    }
 
    static String nfr09Text(Mission[][] r) {
        int[] a = winTieLoss(r, 0), b = winTieLoss(r, 1);
        return String.format("%+.1f%% vs boustrophedon (W/T/L %d/%d/%d), %+.1f%% vs nearest neighbour (W/T/L %d/%d/%d)",
                gain(r, 0), a[0], a[1], a[2], gain(r, 1), b[0], b[1], b[2]);
    }
 
    // ---- printing ----
 
    private static void printSeedTable(Mission[][] r) {
        System.out.printf("%-6s %-22s %-22s %-22s%n", "Seed", NAMES[0], NAMES[1], NAMES[2]);
        for (int i = 0; i < r.length; i++) {
            System.out.printf("%-6d", FIRST_SEED + i);
            for (int p = 0; p < 3; p++) {
                Mission m = r[i][p];
                System.out.printf(" %-22s", String.format("%.3f (W%d M%d)", m.getUtility(), m.wasteCollected, m.sitesMeasured));
            }
            System.out.println();
        }
        System.out.println("W = waste items collected, M = monitoring locations visited");
        System.out.println();
    }
 
    private static void printSummary(Mission[][] r, String title) {
        System.out.println("Summary, " + title + " (30 seeds):");
        System.out.printf("%-22s %7s %6s %13s %8s %8s %8s %9s %9s %8s %8s %9s %7s%n", "Planner", "Mean U", "SD", "Min-Max",
                "Waste %", "Sites %", "Waste n", "Abnorm %", "Revisits", "End Wh", "Recall", "Precision", "FalseT");
        for (int p = 0; p < 3; p++) {
            double[] u = new double[r.length];
            double waste = 0, sites = 0, wasteN = 0, endWh = 0, found = 0, abnormal = 0, rev = 0, falseT = 0;
            double recFound = 0, recAll = 0, precOk = 0, precAll = 0;
            for (int i = 0; i < r.length; i++) {
                Mission m = r[i][p];
                u[i] = m.getUtility();
                waste += (double) m.wasteCollected / m.world.countEligibleWaste();
                sites += (double) m.sitesMeasured / m.world.sites.size();
                wasteN += m.wasteCollected;
                endWh += m.robot.battery.getEnergy();
                found += m.abnormalFound;
                rev += m.revisits;
                falseT += m.falseTrips;
                for (MonitoringSite s : m.world.sites) if (s.isReallyAbnormal()) abnormal++;
                int[] rc = m.cameraRecallCounts();
                recFound += rc[0];
                recAll += rc[1];
                precOk += m.cameraCorrectEligible;
                precAll += m.cameraReportedEligible;
            }
            double mean = Arrays.stream(u).average().orElse(0);
            double sd = Math.sqrt(Arrays.stream(u).map(x -> (x - mean) * (x - mean)).sum() / (u.length - 1));
            double min = Arrays.stream(u).min().orElse(0), max = Arrays.stream(u).max().orElse(0);
            int n = r.length;
            System.out.printf("%-22s %7.3f %6.3f %13s %7.1f%% %7.1f%% %8.1f %8.1f%% %9.0f %8.1f %7.1f%% %8.1f%% %7.0f%n",
                    NAMES[p], mean, sd, String.format("%.3f-%.3f", min, max), 100 * waste / n, 100 * sites / n,
                    wasteN / n, 100 * found / abnormal, rev, endWh / n,
                    100 * recFound / Math.max(1, recAll), 100 * precOk / Math.max(1, precAll), falseT);
        }
        System.out.println("Waste n = mean items collected per mission; Revisits and FalseT (trips to false alarms or excluded");
        System.out.println("items) are totals over 30 missions; Recall and Precision are for the mock camera, not NFR-06.");
        System.out.println();
    }
 
    private static void printCheck(String name, boolean pass, String detail) {
        System.out.println((pass ? "[PASS] " : "[FAIL] ") + name);
        System.out.println("       " + detail);
    }
 
    private static void printLog(long seed) {
        Mission m = runMission(seed, new AdaptivePlanner(), Camera.perfect());
        for (EventLog.Event e : m.log.events) System.out.println(e);
    }
 
    // ---- files ----
 
    // Save all results so we can make charts in Excel.
    private static void saveCsv(Mission[][] perfect, Mission[][] weaker) throws IOException {
        FileWriter file = new FileWriter("results.csv");
        file.write("camera,seed,planner,U,waste_collected,waste_total,sites_measured,sites_total,abnormal_found,revisits,"
                + "distance_m,end_energy_Wh,lowest_reserve_margin_Wh,false_trips,decisions,slowest_decision_ms,return_reason\n");
        for (Mission[][] r : new Mission[][][]{perfect, weaker}) {
            for (int i = 0; i < r.length; i++) {
                for (int p = 0; p < 3; p++) {
                    Mission m = r[i][p];
                    file.write(String.format("%s,%d,%s,%.4f,%d,%d,%d,%d,%d,%d,%.0f,%.1f,%.1f,%d,%d,%.3f,%s%n", m.camera.name,
                            FIRST_SEED + i, NAMES[p], m.getUtility(), m.wasteCollected, m.world.countEligibleWaste(),
                            m.sitesMeasured, m.world.sites.size(), m.abnormalFound, m.revisits, m.robot.distanceTravelled,
                            m.robot.battery.getEnergy(), m.lowestReserveMargin, m.falseTrips, m.decisions,
                            m.slowestDecisionMs, m.returnReason));
                }
            }
        }
        file.close();
        System.out.println();
        System.out.println("Results saved to results.csv");
    }
 
    // Every logged event of every run (accept, reject, return, warning, alert ... with the reason).
    private static void saveEvents(Mission[][] perfect, Mission[][] weaker) throws IOException {
        FileWriter file = new FileWriter("events.csv");
        file.write("camera,seed,planner,time_s,event,detail\n");
        for (Mission[][] r : new Mission[][][]{perfect, weaker}) {
            for (int i = 0; i < r.length; i++) {
                for (int p = 0; p < 3; p++) {
                    Mission m = r[i][p];
                    for (EventLog.Event e : m.log.events) {
                        file.write(String.format("%s,%d,%s,%.0f,%s,\"%s\"%n", m.camera.name, FIRST_SEED + i, NAMES[p],
                                e.time, e.type, e.detail.replace("\"", "'")));
                    }
                }
            }
        }
        file.close();
        System.out.println("Event log saved to events.csv");
    }
}
 