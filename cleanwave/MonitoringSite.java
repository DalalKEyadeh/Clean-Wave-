package cleanwave;
 
// A monitoring location. The real water quality is hidden until the robot measures it.
public class MonitoringSite {
    public int id;
    public Location location;
 
    // hidden "true" values (only the simulation knows them)
    private double realDO;
    private double realTemperature;
    private double realTurbidity;
    private double referenceTemperature;
 
    // what the robot knows after measuring (WATER_QUALITY_READING)
    public boolean noticed = false;   // the robot has been close enough to see this site
    public boolean measured = false;
    public double measuredTime = -1;
    public double dissolvedOxygen;
    public double temperature;
    public double turbidity;
    public boolean abnormal = false;
    public double qualityScore = 0;   // Q in FR-10
    public boolean revisited = false;
    public double revisitTime = -1;
 
    public MonitoringSite(int id, Location location, double dO, double temp, double turb, double refTemp) {
        this.id = id;
        this.location = location;
        this.realDO = dO;
        this.realTemperature = temp;
        this.realTurbidity = turb;
        this.referenceTemperature = refTemp;
    }
 
    // Take a reading (FR-07) and check it against the FR-08 thresholds.
    public void measure(double time) {
        measured = true;
        measuredTime = time;
        dissolvedOxygen = realDO;
        temperature = realTemperature;
        turbidity = realTurbidity;
        checkAnomaly();
    }
 
    // Second reading at a flagged site (revisit phase).
    public void remeasure(double time) {
        revisited = true;
        revisitTime = time;
        dissolvedOxygen = realDO;
        temperature = realTemperature;
        turbidity = realTurbidity;
        checkAnomaly();
    }
 
    public String readingText() {
        return String.format("DO %.2f mg/L, turbidity %.2f NTU, temperature %.2f C (ref %.1f)",
                dissolvedOxygen, turbidity, temperature, referenceTemperature);
    }
 
    // readings are rounded to the sensor resolution, so 5.00 C counts as 5.00 and not 5.0000000001
    private static double round(double v) {
        return Math.round(v / Settings.SENSOR_RESOLUTION) * Settings.SENSOR_RESOLUTION;
    }
 
    // FR-08 and FR-10: Q = (A_DO + A_Turbidity + A_Temperature) / 3
    private void checkAnomaly() {
        int count = 0;
        if (round(dissolvedOxygen) <= Settings.DO_LIMIT) count++;
        if (round(turbidity) > Settings.TURBIDITY_LIMIT) count++;
        if (round(Math.abs(temperature - referenceTemperature)) > Settings.TEMPERATURE_CHANGE) count++;
        abnormal = count > 0;
        qualityScore = count / 3.0;
    }
 
    // Used only to report results, never by the planners.
    public boolean isReallyAbnormal() {
        return realDO <= Settings.DO_LIMIT || realTurbidity > Settings.TURBIDITY_LIMIT
                || Math.abs(realTemperature - referenceTemperature) > Settings.TEMPERATURE_CHANGE;
    }
}