package cleanwave;
 
// Battery (BATTERY in the class diagram).
public class Battery {
    private double energy;   // Wh left
 
    public Battery(double startEnergy) {
        energy = startEnergy;
    }
 
    public double getEnergy() {
        return energy;
    }
 
    // Use energy: power in watts for some seconds.
    public void use(double watts, double seconds) {
        energy = energy - watts * seconds / 3600.0;
    }
 
    // Estimated energy to travel a distance (with the 10 % safety margin).
    public static double energyForDistance(double metres) {
        double seconds = metres / Settings.SPEED;
        return Settings.MOVING_POWER * seconds / 3600.0 * Settings.SAFETY_FACTOR;
    }
 
    // FR-13: low-battery warning below 30 % (192 Wh)
    public boolean isLow() {
        return energy < Settings.LOW_BATTERY;
    }
 
    // FR-12: must we go home now?
    public boolean mustReturn(double distanceToBase) {
        return energy <= energyForDistance(distanceToBase) + Settings.RESERVE;
    }
}
 