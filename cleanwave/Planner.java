package cleanwave;
 
import java.util.ArrayList;
 
// Parent class for all mission planners (MISSION_PLANNER in the class diagram).
public abstract class Planner {
    protected String name;
 
    // a boustrophedon (back-and-forth, "lawn-mower") route over the whole area, used by the baselines
    protected ArrayList<Location> route = new ArrayList<>();
    protected int routeIndex = 0;
 
    public Planner(String name) {
        this.name = name;
        boolean leftToRight = true;
        for (double y = 15; y < Settings.AREA_SIZE; y += 30) {
            if (leftToRight) {
                route.add(new Location(15, y));
                route.add(new Location(Settings.AREA_SIZE - 15, y));
            } else {
                route.add(new Location(Settings.AREA_SIZE - 15, y));
                route.add(new Location(15, y));
            }
            leftToRight = !leftToRight;
        }
    }
 
    public String getName() {
        return name;
    }
 
    // Decide where to go next. Return null if there is nowhere to go (robot returns to base).
    public abstract Target chooseNextTarget(Mission mission);
 
    // Called when the robot reaches a waypoint.
    public void reachedWaypoint() {
        routeIndex++;
    }
 
    // Next point on the lawn-mower route, checked with the shared safety check.
    // If the whole leg is not safe, go as far along the leg as is safe (the waypoint is not counted as reached).
    // Returns null when the route is finished or no useful safe point is left (the robot then returns to base).
    protected Target nextRoutePoint(Mission mission) {
        if (routeIndex >= route.size()) return null;
        Location goal = route.get(routeIndex);
        Target t = new Target(Target.WAYPOINT, goal);
        if (mission.isSafe(t)) return t;
        Location here = mission.robot.location;
        double lo = 0, hi = here.distanceTo(goal);   // binary search for the farthest safe point on the leg
        for (int i = 0; i < 20; i++) {
            double mid = (lo + hi) / 2;
            if (mission.canReach(new Target(Target.PARTIAL, here.moveTowards(goal, mid)))) lo = mid;
            else hi = mid;
        }
        if (lo < 5) return null;   // less than 5 m left that is safe: not worth it
        return new Target(Target.PARTIAL, here.moveTowards(goal, lo));
    }
}