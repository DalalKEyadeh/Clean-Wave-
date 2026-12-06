package cleanwave;
 
// A place the planner decided to go to.
public class Target {
    public static final int WASTE = 1;
    public static final int SITE = 2;
    public static final int WAYPOINT = 3;   // a route or search point
    public static final int REVISIT = 4;    // second reading at a flagged site
    public static final int PARTIAL = 5;    // part of a route leg (the whole leg was not safe)
 
    public int type;
    public Location location;
    public WasteItem waste;          // only for WASTE
    public MonitoringSite site;      // only for SITE
    public double score;             // S value (adaptive planner only)
    public double w = Double.NaN, q = Double.NaN, d = Double.NaN;   // parts of S, for the log
 
    public Target(int type, Location location) {
        this.type = type;
        this.location = location;
    }
 
    public static Target forWaste(WasteItem w) {
        Target t = new Target(WASTE, w.location);
        t.waste = w;
        return t;
    }
 
    public static Target forSite(MonitoringSite s) {
        Target t = new Target(SITE, s.location);
        t.site = s;
        return t;
    }
 
    public static Target forRevisit(MonitoringSite s) {
        Target t = new Target(REVISIT, s.location);
        t.site = s;
        return t;
    }
 
    public String describe() {
        if (type == WASTE) return "waste #" + waste.id + " " + location;
        if (type == SITE) return "site " + site.id + " " + location;
        if (type == REVISIT) return "revisit site " + site.id + " " + location;
        if (type == PARTIAL) return "part of route leg, to " + location;
        return "waypoint " + location;
    }
 
    // seconds of work needed when we arrive
    public double taskTime() {
        if (type == WASTE) return Settings.COLLECT_TIME;
        if (type == SITE || type == REVISIT) return Settings.MEASURE_TIME;
        return 0;
    }
}