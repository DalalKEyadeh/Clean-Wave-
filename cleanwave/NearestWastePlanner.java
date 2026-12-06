package cleanwave;
 
// Baseline 2 (NFR-09): the Nearest Neighbour heuristic.
//
// Algorithm: Nearest Neighbour (NN) heuristic, the classic greedy construction method for the
// travelling salesman problem (analysed in D. J. Rosenkrantz, R. E. Stearns and P. M. Lewis II,
// "An Analysis of Several Heuristics for the Traveling Salesman Problem", SIAM J. Comput. 6(3):563-581, 1977).
// Rule: from the current node, always move to the nearest node not yet visited.
// Here the nodes are the waste items the camera has detected, and distance is straight-line (open water).
// Because new waste appears while the robot moves, the rule is applied again at every decision
// (an online version of the NN tour). Unreachable items are skipped by the shared safety check.
// If no waste is known, it goes to the nearest unexplored region (search point), as NFR-09 defines it.
// (It no longer follows the boustrophedon route, so it does not copy the fixed-route baseline.)
public class NearestWastePlanner extends Planner {
 
    public NearestWastePlanner() {
        super("Nearest Neighbour");
    }
 
    @Override
    public Target chooseNextTarget(Mission mission) {
        Location here = mission.robot.location;
 
        // find the nearest known waste that passes the shared safety check
        Target nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        if (!mission.robot.storage.isFull()) {
            for (WasteItem w : mission.world.waste) {
                double d = here.distanceTo(w.location);
                if (w.isTarget() && d < nearestDistance) {
                    Target t = Target.forWaste(w);
                    if (mission.isSafe(t)) {
                        nearest = t;
                        nearestDistance = d;
                    }
                }
            }
        }
        if (nearest != null) {
            return nearest;
        }
        // measure a site only if we happen to be next to it
        for (MonitoringSite s : mission.world.sites) {
            if (!s.measured && here.distanceTo(s.location) <= Settings.CAMERA_RANGE) {
                Target t = Target.forSite(s);
                if (mission.isSafe(t)) return t;
            }
        }
        // NFR-09: no waste known -> go to the nearest unexplored region
        Target nearestRegion = null;
        double regionDistance = Double.MAX_VALUE;
        for (Location p : mission.world.searchPoints) {
            double d = here.distanceTo(p);
            Target t = new Target(Target.WAYPOINT, p);
            if (d < regionDistance && mission.canReach(t)) {
                nearestRegion = t;
                regionDistance = d;
            }
        }
        return nearestRegion;   // null = nothing reachable, the robot returns to base
    }
}
 