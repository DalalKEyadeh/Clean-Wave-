package cleanwave;
 
// The boat (ROBOT in the class diagram).
public class Robot {
    public Location location;
    public Battery battery;
    public Storage storage;
    public double distanceTravelled = 0;
 
    public Robot(Location start) {
        location = new Location(start.x, start.y);
        battery = new Battery(Settings.START_BATTERY);
        storage = new Storage();
    }
 
    // Move for one second toward the destination.
    public void moveTowards(Location destination) {
        Location next = location.moveTowards(destination, Settings.SPEED);
        distanceTravelled += location.distanceTo(next);
        location = next;
        battery.use(Settings.MOVING_POWER * Settings.ENERGY_FACTOR, 1);   // real use; the planner assumes MOVING_POWER
    }
}