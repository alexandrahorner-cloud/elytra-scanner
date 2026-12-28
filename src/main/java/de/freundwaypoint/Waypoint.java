package de.freundwaypoint;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Markierung und ihr Textformat: [WP] Name x y z welt id (id = Nummer des Spielers auf dem Server) */
public record Waypoint(String name, int x, int y, int z, String world, int id) {
    private static final Pattern FORMAT = Pattern.compile(
            "\\[WP] (\\.?\\w{3,16}) (-?\\d{1,8}) (-?\\d{1,6}) (-?\\d{1,8}) ([a-z0-9_.:/-]+)(?: (\\d{1,9}))?");

    public static Waypoint parse(String message) {
        Matcher m = FORMAT.matcher(message);
        if (!m.find()) return null;
        return new Waypoint(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                Integer.parseInt(m.group(4)), m.group(5),
                m.group(6) == null ? -1 : Integer.parseInt(m.group(6)));
    }

    public String text() {
        return "[WP] " + name + " " + x + " " + y + " " + z + " " + world + " " + id;
    }
}
