# Clean Wave: adaptive mission planner PoC

CpE-494 proof of concept for **Clean Wave: Autonomous Marine Waste Collection and Environmental Monitoring System**.

This Java simulation tests our **adaptive mission planner** (FR-10, FR-11, FR-12). The planner decides where the robot goes next: collect waste, measure water quality at an operator-marked checkpoint, search an unexplored area, or return to base. We compare it with two baseline planners (NFR-09) on the same 30 simulated missions.

| Part | Status | Notes |
|---|---|---|
| Adaptive planner, anomaly detector (FR-08 rules), safety check, event log, metrics | **REAL** | The code that would run on the Raspberry Pi 5 |
| Mission area, robot movement, battery, storage, water conditions | **SIMULATED** | All numbers in `Settings.java` |
| Camera detections | **MOCKED** | Perfect and weaker settings; says nothing about the real detector (NFR-06) |

There is no hardware, real camera or real sensor in this PoC.

---

## Requirements

- Java 8 or newer (JDK)
- Eclipse IDE (or any Java IDE, or the command line)
- No external libraries


## How to run

All classes are in the `cleanwave` package. Right-click a file → **Run As → Java Application**.

| File to run | What it does |
|---|---|
| `Main.java` | **Full test.** Runs the boundary tests, then 30 missions × 3 planners with the perfect camera, then again with the weaker camera, then the energy test (±20%). Prints results and PASS/FAIL for AC1–AC6, and saves `results.csv` and `events.csv`. |
| `SimulationViewer.java` | **Visual demo.** Shows the three planners side by side on the same map. Type a seed, choose a camera, click **Load scenario**, then **Play**. Teal **+** marks are the search points (grey once explored); a ring shows the one the robot is heading to. |
| `ShowLog.java` | **Explains one mission.** Prints every decision of the adaptive planner with its score and reason, waste the camera never saw (with the closest distance), waste seen but not collected and why, and every checkpoint. Change `SEED` at the top of the file. |
| `BoundaryTests.java` | **Shows each boundary test line by line** (just above and just below every limit). `Main` already runs these automatically. |

Command line (from the project folder):

```
javac -d bin cleanwave/*.java
java -cp bin cleanwave.Main
java -cp bin cleanwave.Main log 1000        # event log of the adaptive planner, seed 1000
java -cp bin cleanwave.SimulationViewer
```

### Seeds

- **2000 to 2029**: the 30 test missions used for the results. Each seed makes one map; every planner gets the same map.
- **0**: the operator demo layout. The checkpoint positions come from `DEMO_SITES` in `Settings.java` instead of being random.
- Any other number (for example 1000 or 2013) gives another map for exploring.

---

## How the planners work

All three planners use the **same shared safety check** (`Mission.isSafe`), so differences in results come from planning, not from different rules. A destination is allowed only if it is inside the area, storage is below 90% (for waste), the battery stays above the 128 Wh reserve after the trip, the task and the return (FR-12), and it fits in the 30-minute mission.

All planners know where the operator's checkpoints are. None of them knows the water quality at a checkpoint until it measures there. Waste is known only after the camera sees it (within 15 m).

### Adaptive planner (ours): `AdaptivePlanner.java`

Every candidate gets a score:

```
S = 0.4 W + 0.4 Q + 0.2 D
```

- **W**: known waste within 20 m of the candidate, relative to the busiest candidate (0 to 1)
- **Q**: water quality from FR-08 readings. 0 = measured clean, 0.5 = unknown, 1 = all three readings abnormal. **For waste, Q is never below 0.5**, so clean water does not make waste less important.
  - **Estimate from a nearby reading:** each measured checkpoint covers a circle with a **75 m radius** (`NEARBY_RADIUS`, assumed), about one fifth of the 300 × 300 m map. An unmeasured checkpoint or search point inside that circle takes the measured reading as its guess (the closest one if it is inside several circles). Outside every circle, the water stays unknown (Q = 0.5). The guess is replaced when the robot measures there itself. Example: a checkpoint 74 m from a clean reading is guessed "probably clean" (Q = 0), so the planner may visit a farther, unknown checkpoint first.
- **D**: closeness (1 = closest candidate, 0 = farthest)

Order of decisions:

1. Known waste and unmeasured checkpoints, highest safe score. If a checkpoint wins but safe waste within 15 m scores within 0.05 of it, the waste is chosen (tie-breaker).
2. If none: unexplored search points, scored the same way.
3. If none: revisit checkpoints flagged abnormal.
4. If none: return to base.

### Baseline 1: boustrophedon coverage: `FixedRoutePlanner.java`

Follows a fixed back-and-forth ("lawn-mower") route with lines 30 m apart (Choset & Pignon, 1997). It leaves the route only for waste or a checkpoint within 15 m.

### Baseline 2: Nearest Neighbour: `NearestWastePlanner.java`

Goes to the nearest waste it has seen (Rosenkrantz, Stearns & Lewis, 1977). If it knows no waste, it measures a checkpoint within 15 m, otherwise it goes to the nearest unexplored search point. It does not target checkpoints on purpose.

### When a planner has seen no waste

A planner can only go to waste the camera has reported (within 15 m of the robot's path). Waste it has never seen does not exist for it.

| Planner | Where it goes when it knows no waste |
|---|---|
| Adaptive | The unmeasured checkpoint with the highest score S; when all are done, the best search point; then revisits; then base |
| Boustrophedon | The next point on its fixed lawn-mower route; it stops for a checkpoint only within 15 m |
| Nearest Neighbour | A checkpoint only if one is within 15 m; otherwise the **nearest unvisited search point** |

**Search points** (`World.java`, shown in the viewer as teal **+** marks): 36 points on a 50 m grid, (25, 25), (25, 75), (75, 75) and so on. A point is crossed off when the robot comes within 25 m of it, because the camera has seen that area.

**Why the Nearest Neighbour path looks like a staircase:** on a 50 m grid, two search points are often the same distance away. When there is a tie, the code takes the first one in its list (built column by column, bottom to top). The robot also counts a point as reached within 1.5 m, so it stops slightly short, which can make one neighbour a little closer than another. These two effects decide whether it turns up, down or right.


---

## What is measured

**Mission utility (NFR-09):**

```
U = 0.5 × (eligible waste collected ÷ eligible waste) + 0.5 × (checkpoints measured ÷ checkpoints)
```

**Pass rule (AC3):** the adaptive planner's mean U is at least 10% higher (relative) than each baseline, it scores higher on at least 20 of 30 missions against each (sign test, p = 0.049), and there are zero safety violations.

## Latest results (seeds 2000–2029)

| Planner | Mean U, perfect camera | Mean U, weaker camera |
|---|---|---|
| Boustrophedon | 0.301 | 0.272 |
| Nearest Neighbour | 0.381 | 0.353 |
| **Adaptive (Clean Wave)** | **0.659** | **0.635** |

- Adaptive vs boustrophedon: **+119.1%** (perfect), **+133.1%** (weaker); higher on 30 of 30 missions
- Adaptive vs Nearest Neighbour: **+72.7%** (perfect), **+80.1%** (weaker); higher on 30 of 30 missions
- AC1–AC6: all **PASS**. 0 reserve or storage violations in 90 runs; boundary tests 40/40
- Slowest planner decision: under 7 ms (limit 100 ms)

### Energy sensitivity test (±20%)

The robot really uses 20% less or 20% more energy while moving (for example because of currents), but the planner still plans with 100 W. Same 30 seeds, perfect camera.

| Real energy use | Adaptive vs baselines | Adaptive below the 128 Wh reserve | Baselines below the reserve |
|---|---|---|---|
| −20% | +119.1% / +72.7%, won 30 of 30 | 0 of 30 (closest 17.2 Wh above) | 0 |
| **+20%** | +129.0% / +77.4%, won 30 of 30 | **0 of 30** (closest 2.2 Wh above) | boustrophedon 30 of 30, Nearest Neighbour 25 of 30 (at most 0.8 Wh below) |

**Result:** our planner passes at both settings. The shared safety check over-estimates energy by 10%, so it protects every planner up to +10%. At +20%, the two baselines dipped slightly below the reserve because they use their battery right up to the limit; our planner did not. **Next step:** if real energy use turns out to be more than 10% above the estimate, raise `SAFETY_FACTOR` or measure the real value on water.

Run `Main` again on the final commit to confirm these numbers.

## Output files

Written to the project folder by `Main`:

- `results.csv`: one row per mission (camera, seed, planner, U, waste, checkpoints, distance, energy, return reason, …)
- `events.csv`: every logged event of every mission (ACCEPT, COLLECT, READING, RETURN, WARNING, ALERT, … with the reason). Open in Excel and filter by camera, seed and planner.

---

## Files

| File | Role |
|---|---|
| `Main.java` | Runs the full test and prints the results |
| `Mission.java` | Runs one mission, one second per step; holds the shared safety check, camera and tasks |
| `World.java` | Builds one map from a seed: checkpoints, polluted zone, waste, search points |
| `Settings.java` | **Every number in one place**, each labelled REPORT, team-proposed or ASSUMED |
| `Planner.java` | Parent class of all planners; builds the lawn-mower route |
| `AdaptivePlanner.java` | Our planner |
| `FixedRoutePlanner.java` | Baseline 1, boustrophedon |
| `NearestWastePlanner.java` | Baseline 2, Nearest Neighbour |
| `Robot.java`, `Battery.java`, `Storage.java` | The boat, its battery and its waste storage |
| `Camera.java` | Mock camera (perfect and weaker) |
| `MonitoringSite.java` | A checkpoint; hides its water quality until measured; FR-08 checks |
| `WasteItem.java` | One piece of waste (eligible or excluded type, FR-04) |
| `Target.java` | A destination chosen by a planner |
| `Location.java` | A point on the map, in metres |
| `EventLog.java` | Time-stamped log of every decision with its reason |
| `BoundaryTests.java` | Tests just above and just below each limit (AC2, AC4, AC6) |
| `SimulationViewer.java` | Visual demo window |
| `ShowLog.java` | Prints one mission's decisions for explaining them |

## Changing settings

Edit `Settings.java`, then run `Main` again. Examples:

- Operator demo checkpoints: `DEMO_SITES` (x, y in metres; the area is 300 × 300 m, base at (10, 10) bottom-left; keep at least one checkpoint 100 m or more from base)
- Planner weights: `WEIGHT_WASTE`, `WEIGHT_QUALITY`, `WEIGHT_DISTANCE`
- How far one water reading counts as a guess for nearby checkpoints: `NEARBY_RADIUS` (75 m)
- Battery at start: `START_BATTERY` (180 Wh: a limited budget so the planners must make choices)
- Weaker camera: `WEAK_DETECT_NEAR`, `WEAK_DETECT_FAR`, `WEAK_FALSE_ALARMS_PER_MIN`, `WEAK_WRONG_CLASS`
- Energy test: `ENERGY_TEST_FACTORS` (default 0.8 and 1.2). `ENERGY_FACTOR` is the real energy use compared with what the planner assumes; leave it at 1.0.

## Limits

- Simulation only: no waves, currents or obstacles; the area is a rectangle.
- The camera is mocked; its numbers are team-proposed and are not results for NFR-06.
- Energy use per metre is assumed. The ±20% test shows our planner stays above the reserve, but the shared 10% safety margin only covers up to +10% for every planner. Next: measure real energy use on water.

## References

- H. Choset and P. Pignon, "Coverage Path Planning: The Boustrophedon Cellular Decomposition," in *Field and Service Robotics (FSR '97)*, 1997.
- D. J. Rosenkrantz, R. E. Stearns and P. M. Lewis II, "An Analysis of Several Heuristics for the Traveling Salesman Problem," *SIAM J. Comput.*, vol. 6, no. 3, pp. 563–581, 1977.

## Repository and demo

- Repository: https://github.com/DalalKEyadeh/Clean-Wave-
- Commit hash of the demo version: 819e110
- Commit hash of the final version (energy test, search points): 0d168a4
- Recorded demo: 
