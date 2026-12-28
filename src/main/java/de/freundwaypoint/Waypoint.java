package de.freundwaypoint;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Position eines Spielers; id ist seine Nummer auf dem Server, server die Adresse, auf der er spielt. */
public record Waypoint(String name, int x, int y, int z, String world, int id, long time, String server) {
    private static final Pattern FORMAT = Pattern.compile(
            "(\\.?\\w{3,16}) (-?\\d{1,8}) (-?\\d{1,6}) (-?\\d{1,8}) ([a-z0-9_.:/-]{1,100}) (\\d{1,9}) (\\d{1,15}) (\\S{1,100})");

    public static Waypoint parse(String text) {
        Matcher m = FORMAT.matcher(text);
        if (!m.matches()) return null;
        return new Waypoint(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)),
                m.group(5), Integer.parseInt(m.group(6)), Long.parseLong(m.group(7)), m.group(8));
    }

    public String text() {
        return name + " " + x + " " + y + " " + z + " " + world + " " + id + " " + time + " " + server;
    }
}
