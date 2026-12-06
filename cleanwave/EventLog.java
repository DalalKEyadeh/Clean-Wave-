package cleanwave;
 
import java.util.ArrayList;
 
// REAL logger: one time-stamped line for every accept, reject, return, warning and alert, with the reason.
public class EventLog {
 
    public static class Event {
        public final double time;
        public final String type;
        public final String detail;
 
        Event(double time, String type, String detail) {
            this.time = time;
            this.type = type;
            this.detail = detail;
        }
 
        @Override
        public String toString() {
            return String.format("%6.0f s  %-9s %s", time, type, detail);
        }
    }
 
    public ArrayList<Event> events = new ArrayList<>();
 
    public void add(double time, String type, String detail) {
        events.add(new Event(time, type, detail));
    }
 
    public int count(String type) {
        int n = 0;
        for (Event e : events) {
            if (e.type.equals(type)) n++;
        }
        return n;
    }
 
    public boolean contains(String type, String text) {
        for (Event e : events) {
            if (e.type.equals(type) && e.detail.contains(text)) return true;
        }
        return false;
    }
}
 