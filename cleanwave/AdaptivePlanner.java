package cleanwave;
 
import java.util.ArrayList;
 
// Our Clean Wave planner (FR-10, FR-11, FR-12).
// Score for every candidate:  S = 0.4 W + 0.4 Q + 0.2 D
//   W = how much known waste is around the candidate (0 to 1)
//   Q = water-quality score from FR-08 readings (0 to 1, 0.5 if unknown).
//       For waste, Q is never below 0.5: clean water must not make waste less important to collect.
//       Q is there to choose where to measure water, not which waste to pick up.
//   D = how close the candidate is (1 = closest, 0 = farthest)
// Candidates that fail the shared safety check (Mission.isSafe) are skipped.
// Order: known waste and unmeasured sites -> search unexplored areas -> revisit flagged sites.
public class AdaptivePlanner extends Planner {
 
    public AdaptivePlanner() {
        super("Adaptive (Clean Wave)");
    }
 
    @Override
    public Target chooseNextTarget(Mission mission) {
        // 1. Make a list of candidates: known waste + unmeasured sites
        ArrayList<Target> candidates = new ArrayList<>();
        if (!mission.robot.storage.isFull()) {
            for (WasteItem w : mission.world.waste) {
                if (w.isTarget()) candidates.add(Target.forWaste(w));
            }
        }
        for (MonitoringSite s : mission.world.sites) {
            if (!s.measured) candidates.add(Target.forSite(s));
        }
 
        // 2. Pick the best one
        Target best = pickBest(candidates, mission);
        
        best = applyWasteTieBreaker(best, candidates, mission);
        
 
        // 3. If nothing is reachable, search an unexplored area for more waste
        if (best == null) {
            ArrayList<Target> searchTargets = new ArrayList<>();
            for (Location p : mission.world.searchPoints) {
                searchTargets.add(new Target(Target.WAYPOINT, p));
            }
            best = pickBest(searchTargets, mission);
        }
 
        // 4. Revisit phase: after the known-waste and coverage work, take a second reading
        //    at flagged (abnormal) sites, if energy and time permit
        if (best == null && Settings.REVISIT_FLAGGED_SITES) {
            ArrayList<Target> revisitTargets = new ArrayList<>();
            for (MonitoringSite s : mission.world.sites) {
                if (s.measured && s.abnormal && !s.revisited) revisitTargets.add(Target.forRevisit(s));
            }
            best = pickBest(revisitTargets, mission);
        }
        return best;
    }
 
    private Target applyWasteTieBreaker(
            Target best,
            ArrayList<Target> candidates,
            Mission mission) {
 
        if (best == null || best.type == Target.WASTE) {
            return best;
        }
 
        Target bestWaste = null;
 
        for (Target t : candidates) {
            if (t.type != Target.WASTE) continue;
            if (t.waste == null || !t.waste.isTarget()) continue;
            if (!mission.isSafe(t)) continue;
 
            double distance = mission.robot.location.distanceTo(t.location);
 
            if (distance <= Settings.WASTE_PRIORITY_RADIUS) {
                if (bestWaste == null || t.score > bestWaste.score) {
                    bestWaste = t;
                }
            }
        }
 
        if (bestWaste != null &&
            bestWaste.score + Settings.WASTE_TIE_MARGIN >= best.score) {
 
            return bestWaste;
        }
 
        return best;
    }
 
	private Target pickBest(ArrayList<Target> candidates, Mission mission) {
        Location here = mission.robot.location;
 
        // find values used to normalise W and D
        double farthest = 0;
        int mostWaste = 0;
        for (Target t : candidates) {
            farthest = Math.max(farthest, here.distanceTo(t.location));
            mostWaste = Math.max(mostWaste, countWasteNear(t.location, mission));
        }
 
        Target best = null;
        mission.lastCandidates.clear();
        for (Target t : candidates) {
            if (!mission.isSafe(t)) continue;   // shared safety check: area, storage, energy reserve (FR-12), time
 
            double w = 0;
            if (mostWaste > 0) w = (double) countWasteNear(t.location, mission) / mostWaste;
            double q = waterQualityScore(t.location, mission);
            if (t.type == Target.WASTE) q = Math.max(q, Settings.UNKNOWN_QUALITY);   // clean water never lowers waste priority
            double d = 1;
            if (farthest > 0) d = 1 - here.distanceTo(t.location) / farthest;
 
            t.score = Settings.WEIGHT_WASTE * w + Settings.WEIGHT_QUALITY * q + Settings.WEIGHT_DISTANCE * d;
            t.w = w;
            t.q = q;
            t.d = d;
            mission.lastCandidates.add(t);
            if (best == null || t.score > best.score) {
                best = t;
            }
        }
        return best;
    }
 
    // W: number of known waste items within 20 m
    private int countWasteNear(Location loc, Mission mission) {
        int count = 0;
        for (WasteItem w : mission.world.waste) {
            if (w.isTarget() && w.location.distanceTo(loc) <= 20) count++;
        }
        return count;
    }
 
    // Q: use the nearest measured site within 75 m, otherwise "unknown" = 0.5 (FR-10)
    private double waterQualityScore(Location loc, Mission mission) {
        MonitoringSite nearest = null;
        double nearestDistance = Settings.NEARBY_RADIUS;
        for (MonitoringSite s : mission.world.sites) {
            double dist = s.location.distanceTo(loc);
            if (s.measured && dist <= nearestDistance) {
                nearest = s;
                nearestDistance = dist;
            }
        }
        if (nearest == null) return Settings.UNKNOWN_QUALITY;
        return nearest.qualityScore;
    }
}