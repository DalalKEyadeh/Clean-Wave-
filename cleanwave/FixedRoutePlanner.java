package cleanwave;
 
// Baseline 1 (NFR-09): boustrophedon (lawn-mower) coverage.
//
// Algorithm: boustrophedon coverage path: parallel back-and-forth sweeps 30 m apart (2 x camera range),
// the standard coverage pattern of H. Choset and P. Pignon, "Coverage Path Planning: The Boustrophedon
// Cellular Decomposition", Field and Service Robotics (FSR '97), 1997. The area is one obstacle-free
// rectangle, so it is a single cell and needs no decomposition.
// It only leaves the route for waste or a site that the camera sees nearby.
public class FixedRoutePlanner extends Planner {
 
    public FixedRoutePlanner() {
        super("Boustrophedon route");
    }
 
    @Override
    public Target chooseNextTarget(Mission mission) {
        Location here = mission.robot.location;
 
        // collect waste that is close by
        if (!mission.robot.storage.isFull()) {
            for (WasteItem w : mission.world.waste) {
                if (w.isTarget() && here.distanceTo(w.location) <= Settings.CAMERA_RANGE) {
                    Target t = Target.forWaste(w);
                    if (mission.isSafe(t)) return t;   // same safety check as every planner
                }
            }
        }
        // measure a site that is close by
        for (MonitoringSite s : mission.world.sites) {
            if (!s.measured && here.distanceTo(s.location) <= Settings.CAMERA_RANGE) {
                Target t = Target.forSite(s);
                if (mission.isSafe(t)) return t;
            }
        }
        // otherwise continue the route
        return nextRoutePoint(mission);
    }
}