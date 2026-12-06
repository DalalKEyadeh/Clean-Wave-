package cleanwave;
 
// A point in the mission area (in metres).
public class Location {
    public double x;
    public double y;
 
    public Location(double x, double y) {
        this.x = x;
        this.y = y;
    }
 
    public double distanceTo(Location other) {
        double dx = other.x - x;
        double dy = other.y - y;
        return Math.sqrt(dx * dx + dy * dy);
    }
 
    // Inside the operator-defined mission area? (AC1)
    public boolean isInsideArea() {
        return x >= 0 && x <= Settings.AREA_SIZE && y >= 0 && y <= Settings.AREA_SIZE;
    }
 
    @Override
    public String toString() {
        return String.format("(%.0f, %.0f)", x, y);
    }
 
    // Returns a new location moved "step" metres toward the target.
    public Location moveTowards(Location target, double step) {
        double d = distanceTo(target);
        if (d <= step) {
            return new Location(target.x, target.y);
        }
        double newX = x + (target.x - x) / d * step;
        double newY = y + (target.y - y) / d * step;
        return new Location(newX, newY);
    }
}