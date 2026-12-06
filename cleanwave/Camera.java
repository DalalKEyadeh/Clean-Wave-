package cleanwave;
 
// MOCKED camera. Turns hidden waste into detections the planner can see.
// All numbers come from Settings.java and are ASSUMED. This mock says nothing about NFR-06 (real detector accuracy).
public class Camera {
    public String name;
    public double detectNear;        // chance per frame to see an item at 0 m
    public double detectFar;         // chance per frame to see an item at CAMERA_RANGE
    public double falseAlarmsPerMin; // phantom waste reports per minute
    public double wrongClass;        // chance an item is reported with the wrong eligibility (FR-04)
 
    public Camera(String name, double near, double far, double falseAlarmsPerMin, double wrongClass) {
        this.name = name;
        this.detectNear = near;
        this.detectFar = far;
        this.falseAlarmsPerMin = falseAlarmsPerMin;
        this.wrongClass = wrongClass;
    }
 
    public static Camera perfect() {
        return new Camera("perfect", Settings.PERFECT_DETECT_NEAR, Settings.PERFECT_DETECT_FAR,
                Settings.PERFECT_FALSE_ALARMS_PER_MIN, Settings.PERFECT_WRONG_CLASS);
    }
 
    public static Camera weaker() {
        return new Camera("weaker", Settings.WEAK_DETECT_NEAR, Settings.WEAK_DETECT_FAR,
                Settings.WEAK_FALSE_ALARMS_PER_MIN, Settings.WEAK_WRONG_CLASS);
    }
 
    // Chance to see an item in one frame, falling linearly with distance.
    public double detectChance(double distance) {
        double f = Math.min(1, distance / Settings.CAMERA_RANGE);
        return detectNear - (detectNear - detectFar) * f;
    }
}
 