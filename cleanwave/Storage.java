package cleanwave;
 
// Waste storage (STORAGE in the class diagram).
public class Storage {
    private double used = 0;   // litres
 
    public void add(double litres) {
        used = used + litres;
    }
 
    public double getUsed() {
        return used;
    }
 
    public double getOccupancy() {
        return used / Settings.STORAGE_CAPACITY;
    }
 
    // FR-06: full at 90 %
    public boolean isFull() {
        // small tolerance so that exactly 90 % counts as full despite rounding (10.8 / 12 is not exact in binary)
        return getOccupancy() >= Settings.STORAGE_LIMIT - 1e-9;
    }
}