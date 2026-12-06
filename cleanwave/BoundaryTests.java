package cleanwave;
 
// Boundary tests for AC2, AC4 and AC6: just above and just below each limit.
// Each test checks the decision AND the logged reason.
public class BoundaryTests {
    public int batteryPass = 0, batteryTotal = 0;   // AC2 battery reserve (FR-12)
    public int storagePass = 0, storageTotal = 0;   // AC2 storage limit (FR-06, FR-05)
    public int readingPass = 0, readingTotal = 0;   // AC4 FR-08 thresholds
    public int warningPass = 0, warningTotal = 0;   // AC6 low battery (FR-13) and storage alert (FR-17)
    private boolean print;
 
    public static BoundaryTests runAll(boolean print) {
        BoundaryTests b = new BoundaryTests();
        b.print = print;
        if (print) System.out.println("Boundary tests (AC2, AC4, AC6)");
        b.batteryReserve();
        b.storageLimit();
        b.waterThresholds();
        b.warningsAndAlerts();
        if (print) System.out.println();
        return b;
    }
 
    private Mission newMission() {
        return new Mission(new World(1000), new AdaptivePlanner());
    }
 
    private boolean check(String name, boolean ok) {
        if (print) System.out.println("  " + (ok ? "[ok]   " : "[FAIL] ") + name);
        return ok;
    }
 
    // AC2: return when energy <= energy to return + 128 Wh
    private void batteryReserve() {
        double[] distances = {20, 60, 120, 200, 280};
        for (double d : distances) {
            double limit = Battery.energyForDistance(d) + Settings.RESERVE;
            for (int above = 1; above >= 0; above--) {
                double energy = above == 1 ? limit + 0.01 : limit - 0.01;
                Mission m = newMission();
                m.robot.location = new Location(Settings.BASE_X + d, Settings.BASE_Y);
                m.robot.battery = new Battery(energy);
                String reason = m.checkReturn();
                boolean ok = above == 1 ? reason == null : "battery reserve".equals(reason);
                batteryTotal++;
                if (check(String.format("AC2 battery %.0f m from base, %.2f Wh (limit %.2f): %s", d, energy, limit,
                        reason == null ? "continue" : "return: " + reason), ok)) batteryPass++;
            }
        }
    }
 
    // AC2: return and stop collecting when storage >= 90 %
    private void storageLimit() {
        double limitLitres = Settings.STORAGE_LIMIT * Settings.STORAGE_CAPACITY;   // 10.8 L
        double[] litres = {limitLitres - 0.5, limitLitres - 0.1, limitLitres - 0.01, limitLitres - 0.001, 6.0,
                           limitLitres, limitLitres + 0.01, limitLitres + 0.5, 11.9, 12.0};
        for (double l : litres) {
            Mission m = newMission();
            m.robot.battery = new Battery(Settings.BATTERY_CAPACITY);
            m.robot.location = new Location(50, 50);
            m.robot.storage.add(l);
            boolean full = l >= limitLitres;
            String reason = m.checkReturn();
            WasteItem w = new WasteItem(1, new Location(55, 50), "plastic bottle", true, 0.5);
            w.detected = true;
            w.seenEligible = true;
            String collectCheck = m.safetyReason(Target.forWaste(w));
            boolean ok = full ? "storage full".equals(reason) && collectCheck != null && collectCheck.startsWith("storage")
                              : reason == null && collectCheck == null;
            storageTotal++;
            if (check(String.format("AC2 storage %.3f L (%.2f%%): %s, new collection %s", l, 100 * l / Settings.STORAGE_CAPACITY,
                    reason == null ? "continue" : "return: " + reason,
                    collectCheck == null ? "allowed" : "rejected (" + collectCheck + ")"), ok)) storagePass++;
        }
    }
 
    // AC4: FR-08 thresholds, injected readings
    private void waterThresholds() {
        double ref = Settings.REFERENCE_TEMPERATURE;
        // {DO, turbidity, temperature, expected abnormal (1/0)}
        double[][] cases = {
                {4.00, 5, ref + 1, 1},       // DO at the limit -> abnormal (<= 4)
                {4.01, 5, ref + 1, 0},       // DO just above -> normal
                {3.99, 5, ref + 1, 1},       // DO just below -> abnormal
                {6.0, 20.00, ref + 1, 0},    // turbidity at the limit -> normal (> 20 needed)
                {6.0, 20.01, ref + 1, 1},    // turbidity just above -> abnormal
                {6.0, 5, ref + 5.00, 0},     // temperature change at the limit -> normal
                {6.0, 5, ref + 5.01, 1},     // just above -> abnormal
                {6.0, 5, ref - 5.00, 0},     // colder, at the limit -> normal
                {6.0, 5, ref - 5.01, 1},     // colder, just above -> abnormal
                {6.0, 5, ref + 1, 0},        // all normal
        };
        for (int i = 0; i < cases.length; i++) {
            double[] c = cases[i];
            Location loc = new Location(100 + i, 100);
            MonitoringSite s = new MonitoringSite(i, loc, c[0], c[2], c[1], ref);
            double t = 60.0 * (i + 1);
            s.measure(t);
            boolean ok = s.abnormal == (c[3] == 1) && s.measuredTime == t && s.location == loc;
            readingTotal++;
            if (check(String.format("AC4 reading DO %.2f, turbidity %.2f, temp change %+.2f at %.0f s %s: %s",
                    c[0], c[1], c[2] - ref, t, loc, s.abnormal ? "abnormal" : "normal"), ok)) readingPass++;
        }
    }
 
    // AC6: low-battery warning below 192 Wh and storage alert at >= 90 %, with the cause in the event log
    private void warningsAndAlerts() {
        double[] energies = {192.01, 192.00, 191.99, 150.0, 300.0};
        for (double e : energies) {
            Mission m = newMission();
            m.robot.battery = new Battery(e);
            m.checkAlerts();
            boolean expected = e < Settings.LOW_BATTERY;
            boolean logged = m.log.contains("WARNING", "FR-13");
            warningTotal++;
            if (check(String.format("AC6 battery %.2f Wh: warning %s", e, logged ? "logged" : "not logged"),
                    logged == expected && m.lowBatteryWarnings == (expected ? 1 : 0))) warningPass++;
        }
        double limitLitres = Settings.STORAGE_LIMIT * Settings.STORAGE_CAPACITY;
        double[] litres = {limitLitres - 0.01, limitLitres, limitLitres + 0.6, 6.0, limitLitres - 0.001};
        for (double l : litres) {
            Mission m = newMission();
            m.robot.battery = new Battery(Settings.BATTERY_CAPACITY);
            m.robot.storage.add(l);
            m.checkAlerts();
            boolean expected = l >= limitLitres;
            boolean logged = m.log.contains("ALERT", "FR-17");
            warningTotal++;
            if (check(String.format("AC6 storage %.3f L (%.2f%%): alert %s", l, 100 * l / Settings.STORAGE_CAPACITY,
                    logged ? "logged" : "not logged"), logged == expected)) warningPass++;
        }
    }
 
    public static void main(String[] args) {
        BoundaryTests b = runAll(true);
        System.out.printf("battery %d/%d, storage %d/%d, readings %d/%d, warnings %d/%d%n",
                b.batteryPass, b.batteryTotal, b.storagePass, b.storageTotal,
                b.readingPass, b.readingTotal, b.warningPass, b.warningTotal);
    }
}
 