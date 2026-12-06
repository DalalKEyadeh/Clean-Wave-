package cleanwave;
 
// One piece of floating waste (WASTE_TARGET in the class diagram).
public class WasteItem {
    public int id;
    public Location location;
    public String category;
    public boolean eligible;      // false for glass, nets, ropes and plastic wrapping (FR-04)
    public double volume;         // litres it takes in storage
    public boolean detected = false;
    public boolean collected = false;
    public int attempts = 0;
    public double collectedTime = -1;
 
    // mock camera (Camera.java)
    public boolean phantom = false;          // a camera false alarm: nothing is really there
    public boolean seenEligible = false;     // what the camera reported; may be wrong with a weaker camera
    public boolean cameWithinRange = false;  // the item was inside camera range at least once (for camera recall)
    public boolean dismissed = false;        // close look showed a false alarm or an excluded type: stop trying
    public int detectedStep = -1;            // replay step when the camera first reported it (for the viewer)
 
    public WasteItem(int id, Location location, String category, boolean eligible, double volume) {
        this.id = id;
        this.location = location;
        this.category = category;
        this.eligible = eligible;
        this.volume = volume;
    }
 
    // The robot should still try this item: seen, reported eligible, not collected, fewer than 2 failed tries.
    // Uses only what the camera reported, never the hidden truth.
    public boolean isTarget() {
        return detected && seenEligible && !dismissed && !collected && attempts < 2;
    }
}