package cleanwave;
 
import java.util.ArrayList;
import java.util.Random;
 
// One test scenario: where the waste and the monitoring sites are.
// The same seed always makes the same world, so every planner is tested on identical conditions (NFR-09).
public class World {
    public long seed;
    public Location base = new Location(Settings.BASE_X, Settings.BASE_Y);
    public Location pollutedCentre;
    public double pollutedRadius = 90;
    public ArrayList<WasteItem> waste = new ArrayList<>();
    public ArrayList<MonitoringSite> sites = new ArrayList<>();
    public ArrayList<Location> searchPoints = new ArrayList<>();   // grid points to explore
 
    private static final String[] GOOD_TYPES = {"plastic bottle", "plastic bag", "food container",
            "plastic packaging", "metal bottle", "wooden piece"};
    private static final double[] GOOD_VOLUMES = {0.5, 0.2, 0.4, 0.3, 0.4, 0.8};
    private static final String[] EXCLUDED_TYPES = {"glass", "net or rope", "plastic wrapping"};
 
    public World(long seed) {
        this.seed = seed;
        Random random = new Random(seed);
        double size = Settings.AREA_SIZE;
 
        // 1. Monitoring sites, spread out on a rough grid (4 columns x 3 rows)
        ArrayList<Location> cells = new ArrayList<>();
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 3; row++) {
                double x = (col + 0.5) * size / 4 + (random.nextDouble() - 0.5) * 40;
                double y = (row + 0.5) * size / 3 + (random.nextDouble() - 0.5) * 40;
                cells.add(new Location(x, y));
            }
        }
        // remove random cells until we have the right number of sites
        while (cells.size() > Settings.NUMBER_OF_SITES) {
            cells.remove(random.nextInt(cells.size()));
        }
 
        // operator demo layout: replace the random sites with the operator's chosen monitoring locations
        if (seed == Settings.DEMO_SEED) {
            cells.clear();
            for (double[] s : Settings.DEMO_SITES) cells.add(new Location(s[0], s[1]));
        }
 
        // 2. Choose a polluted zone centred on a site that is far from the base
        do {
            pollutedCentre = cells.get(random.nextInt(cells.size()));
        } while (pollutedCentre.distanceTo(base) < 100);
 
        // 3. Give every site its hidden water quality
        for (int i = 0; i < cells.size(); i++) {
            Location loc = cells.get(i);
            double refTemp = Settings.REFERENCE_TEMPERATURE;
            double dO, temp, turb;
            if (loc.distanceTo(pollutedCentre) <= pollutedRadius) {
                dO = 2.8 + random.nextDouble();                 // low oxygen
                turb = 22 + random.nextDouble() * 15;           // high turbidity
                temp = refTemp + random.nextDouble() * 2;
            } else {
                dO = 5.5 + random.nextDouble() * 1.5;           // normal
                turb = 3 + random.nextDouble() * 7;
                temp = refTemp + random.nextDouble() * 2;
            }
            sites.add(new MonitoringSite(i, loc, dO, temp, turb, refTemp));
        }
 
        // 4. Waste clusters (the first two are near the polluted zone)
        int id = 0;
        for (int c = 0; c < Settings.NUMBER_OF_CLUSTERS; c++) {
            Location centre;
            if (c < 2) {
                centre = new Location(pollutedCentre.x + (random.nextDouble() - 0.5) * 120,
                                      pollutedCentre.y + (random.nextDouble() - 0.5) * 120);
            } else {
                centre = new Location(30 + random.nextDouble() * (size - 45), 30 + random.nextDouble() * (size - 45));
            }
            int items = 4 + random.nextInt(5);   // 4 to 8 items
            for (int i = 0; i < items; i++) {
                double x = centre.x + random.nextGaussian() * 8;
                double y = centre.y + random.nextGaussian() * 8;
                waste.add(makeWaste(id, inside(x), inside(y), random));
                id++;
            }
        }
        // 5. Some scattered single items
        for (int i = 0; i < Settings.SCATTERED_WASTE; i++) {
            waste.add(makeWaste(id, random.nextDouble() * size, random.nextDouble() * size, random));
            id++;
        }
 
        // 6. Search points every 50 m (used when the robot has nothing else to do)
        for (double x = 25; x < size; x += 50) {
            for (double y = 25; y < size; y += 50) {
                searchPoints.add(new Location(x, y));
            }
        }
    }
 
    // About 15 % of the waste is a type we must not collect (FR-04).
    private WasteItem makeWaste(int id, double x, double y, Random random) {
        Location loc = new Location(x, y);
        if (random.nextDouble() < 0.15) {
            String type = EXCLUDED_TYPES[random.nextInt(EXCLUDED_TYPES.length)];
            return new WasteItem(id, loc, type, false, 0);
        }
        int t = random.nextInt(GOOD_TYPES.length);
        return new WasteItem(id, loc, GOOD_TYPES[t], true, GOOD_VOLUMES[t]);
    }
 
    // keep a coordinate inside the area
    private double inside(double v) {
        return Math.max(5, Math.min(Settings.AREA_SIZE - 5, v));
    }
 
    public int countEligibleWaste() {
        int count = 0;
        for (WasteItem w : waste) {
            if (w.eligible && !w.phantom) count++;
        }
        return count;
    }
}