package de.freundwaypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Liegt unter .minecraft/config/freund-waypoint.json, alles ist im Menü (ß) einstellbar. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    static final int MAX_FRIENDS = 10;
    static final int MIN_SIZE = 50, MAX_SIZE = 300;

    public enum Mode {
        BOTH("Beides"), WAYPOINT("Nur Waypoint"), GLOW("Nur Leuchten");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    public enum Color {
        WHITE("§fWeiß", 0xFFFFFF), BLUE("§9Blau", 0x3C7BFF), RED("§cRot", 0xFF2020);

        final String label;
        public final int rgb;

        Color(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }
    }

    /** Aussehen eines Spielers. */
    public static final class Style {
        public Mode mode = Mode.BOTH;
        public Color color = Color.WHITE;
    }

    private Map<String, Style> styles = new HashMap<>();
    public int interval = 1;           // Sekunden zwischen zwei Positionen, 1 bis 10
    public int size = 100;             // Größe des Waypoints in Prozent

    public List<String> friends = new ArrayList<>();
    private String friend;             // aus Version 1.0 bis 1.2, wird übernommen
    public boolean sharing = false;    // eigene Position automatisch schicken, Taste 0
    public String command = "msg %s";   // %s = Name des Freundes, dahinter kommt der Text

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("freund-waypoint.json");
    }

    public static Config load() {
        Config config = null;
        try {
            if (Files.exists(file())) config = GSON.fromJson(Files.readString(file()), Config.class);
        } catch (Exception e) {
            FreundWaypoint.LOGGER.error("Config fehlerhaft, nutze Standardwerte", e);
        }
        if (config == null) config = new Config();
        if (config.styles == null) config.styles = new HashMap<>();
        config.interval = Math.clamp(config.interval, 1, 10);
        config.size = Math.clamp(config.size, MIN_SIZE, MAX_SIZE);
        List<String> names = config.friends == null ? List.of() : config.friends;
        config.setFriends(String.join(",", names) + "," + (config.friend == null ? "" : config.friend));
        config.friend = null;
        if (config.command == null || config.command.isBlank()) config.command = "msg %s";
        return config;
    }

    public void save() {
        try {
            Files.writeString(file(), GSON.toJson(this));
        } catch (Exception e) {
            FreundWaypoint.LOGGER.error("Config nicht gespeichert", e);
        }
    }

    /** Namen, getrennt durch Komma oder Leerzeichen. */
    public void setFriends(String text) {
        List<String> names = new ArrayList<>();
        for (String name : text.split("[,;\\s]+")) {
            if (name.matches("\\.?\\w{3,16}") && names.size() < MAX_FRIENDS
                    && names.stream().noneMatch(name::equalsIgnoreCase)) names.add(name);
        }
        friends = names;
    }

    void addFriend(String name) {
        setFriends(String.join(",", friends) + "," + name);
    }

    void removeFriend(String name) {
        friends.remove(name);
        styles.remove(name);
    }

    public Style style(String name) {
        Style style = styles.computeIfAbsent(name, n -> new Style());
        if (style.mode == null) style.mode = Mode.BOTH;
        if (style.color == null) style.color = Color.WHITE;
        return style;
    }

    /** Eingetragener Name in der eigenen Schreibweise oder null. */
    String match(String name) {
        for (String f : friends) if (f.equalsIgnoreCase(name)) return f;
        return null;
    }

    String line(String friend, String text) {
        String c = command.trim();
        if (c.startsWith("/")) c = c.substring(1).trim();
        c = c.contains("%s") ? c.replace("%s", friend) : c + " " + friend;
        return c + " " + text;
    }
}
