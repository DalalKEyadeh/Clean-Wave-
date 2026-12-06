package cleanwave;
 
public class Settings {
 
	    // Mission area
	    public static final double AREA_SIZE = 300;          // metres (ASSUMED)
	    public static final double BASE_X = 10;              // base position (ASSUMED)
	    public static final double BASE_Y = 10;
	    public static final int NUMBER_OF_SITES = 10;        // monitoring locations (ASSUMED)
	    public static final int NUMBER_OF_CLUSTERS = 6;      // groups of floating waste (ASSUMED)
	    public static final int SCATTERED_WASTE = 8;         // single waste items (ASSUMED)
 
	    // Robot
	    public static final double SPEED = 1.0;              // m/s (ASSUMED)
	    public static final double MOVING_POWER = 100;       // W: thrusters + electronics (ASSUMED)
	    public static final double IDLE_POWER = 20;          // W: electronics only (ASSUMED)
	    public static final double COLLECTOR_POWER = 40;     // W: collection mechanism (ASSUMED)
	    public static final double SAFETY_FACTOR = 1.1;      // we over-estimate energy by 10 % (ASSUMED)
	    public static final double BATTERY_CAPACITY = 640;   // Wh (REPORT, FR-12)
	    public static final double RESERVE = 128;            // Wh = 20 % of 640 (REPORT, FR-12)
	    public static final double LOW_BATTERY = 192;        // Wh = 30 % of 640 (REPORT, FR-13): warning when energy is below this
	    public static final double START_BATTERY = 180;      // Wh at mission start (team-proposed): 52 Wh above the reserve.
	    // With a full battery every planner finishes the whole map, so a limited budget forces real choices;
	    // starting below 192 Wh also tests the FR-13 low-battery warning in every run.
	    public static final double STORAGE_CAPACITY = 12;    // litres (REPORT, FR-06)
	    public static final double STORAGE_LIMIT = 0.90;     // 90 % (REPORT, FR-05/06/12)
 
	    // Sensing and tasks
	    public static final double CAMERA_RANGE = 15;        // metres (ASSUMED)
	    public static final double COLLECT_TIME = 10;        // seconds per attempt (ASSUMED)
	    public static final double COLLECT_SUCCESS = 0.85;   // chance an attempt works (ASSUMED, NFR-12 needs >= 0.70)
	    public static final double MEASURE_TIME = 30;        // seconds per water reading (ASSUMED)
	    public static final double MISSION_TIME = 1800;      // 30 minutes, same for every planner (ASSUMED)
 
	    // Adaptive planner weights (REPORT, FR-10)
	    public static final double WEIGHT_WASTE = 0.4;
	    public static final double WEIGHT_QUALITY = 0.4;
	    public static final double WEIGHT_DISTANCE = 0.2;
	    public static final double UNKNOWN_QUALITY = 0.5;    // Q for locations with no reading (REPORT, FR-10)
	    public static final double NEARBY_RADIUS = 75;       // metres, for using a nearby reading (ASSUMED)
 
	    // Water-quality thresholds (REPORT, FR-08)
	    public static final double DO_LIMIT = 4.0;           // mg/L
	    public static final double TURBIDITY_LIMIT = 20;     // NTU
	    public static final double TEMPERATURE_CHANGE = 5;   // degrees C from the reference
	    public static final double REFERENCE_TEMPERATURE = 27.8; // degrees C, same for every site (team-proposed: typical value within the Kuwait Bay range of
	    // about 15-37 C, Al-Rashidi 2009). Does not affect results: simulated temperatures stay within 2 C of it.
	    public static final double SENSOR_RESOLUTION = 0.01; // readings are rounded to 0.01 before the FR-08 check (ASSUMED)
 
	    // Operator demo layout (demo step 1): seed DEMO_SEED uses these monitoring locations, chosen by the operator,
    // instead of random ones. The 30 test seeds keep random layouts, so the planner is tested on many areas.
    public static final long DEMO_SEED = 0;
    public static final double[][] DEMO_SITES = {          // x, y in metres (team to choose)
            {40, 60}, {120, 40}, {220, 50}, {270, 120}, {200, 150},
            {110, 140}, {50, 180}, {90, 260}, {180, 250}, {260, 260}};
 
    // Revisit phase (spec AC5, demo step 3): flagged sites are revisited after the known-waste and coverage work
	    public static final boolean REVISIT_FLAGGED_SITES = true;
 
	    // Mock camera (all ASSUMED). One frame per second.
	    // Perfect camera: sees every item in range, no false alarms, never wrong class.
	    public static final double PERFECT_DETECT_NEAR = 1.0;       // chance per frame to see an item at 0 m
	    public static final double PERFECT_DETECT_FAR = 1.0;        // chance per frame to see an item at CAMERA_RANGE
	    public static final double PERFECT_FALSE_ALARMS_PER_MIN = 0;
	    public static final double PERFECT_WRONG_CLASS = 0;
	    // Weaker camera, for the sensitivity test. Team-proposed worse case (no measured detector data yet);
	    // to be replaced by the measured YOLO recall and precision. The pass result holds with both cameras.
	    public static final double WEAK_DETECT_NEAR = 0.30;         // chance per frame at 0 m (ASSUMED)
	    public static final double WEAK_DETECT_FAR = 0.05;          // chance per frame at 15 m (ASSUMED)
	    public static final double WEAK_FALSE_ALARMS_PER_MIN = 0.5; // phantom waste reports per minute (ASSUMED)
	    public static final double WEAK_WRONG_CLASS = 0.10;         // chance an item is reported with the wrong eligibility (ASSUMED)
 
	    // Energy sensitivity test (Limits and risks): how much energy the robot REALLY uses while moving,
	    // compared with what the planner assumes (MOVING_POWER). 1.0 = as assumed. Main also runs 0.8 and 1.2
	    // (20 % less and 20 % more, for example because of currents). The planner always plans with MOVING_POWER.
	    public static double ENERGY_FACTOR = 1.0;
	    public static final double[] ENERGY_TEST_FACTORS = {0.8, 1.2};
 
	    // Engineering measure
	    public static final double MAX_DECISION_MS = 100;    // planner time per decision (team-proposed)
	    
	 // Known waste tie-breaker for Adaptive Planner
	    public static final double WASTE_PRIORITY_RADIUS = 15; // metres
	    public static final double WASTE_TIE_MARGIN = 0.05;    // score difference
	}
 
 