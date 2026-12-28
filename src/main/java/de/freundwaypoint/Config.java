package de.freundwaypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Liegt unter .minecraft/config/freund-waypoint.json, alles ist im Menü (ß) einstellbar. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    static final int MAX_FRIENDS = 10;
    static final int MIN_SIZE = 20, MAX_SIZE = 300;

    /** Aussehen eines Spielers, Farben als RGB. */
    public static final class Style {
        public boolean waypoint = true;
        public boolean glow = true;
        public int waypointColor = 0xFFFFFF;
        public int glowColor = 0xFFFFFF;

        // Version 1.5 und 1.6, werden übernommen
        private String mode;
        private String color;

        private void migrate() {
            if (mode != null) {
                waypoint = !mode.equals("GLOW");
                glow = !mode.equals("WAYPOINT");
            }
            if (color != null) {
                waypointColor = color.equals("BLUE") ? 0x3C7BFF : color.equals("RED") ? 0xFF2020 : 0xFFFFFF;
                glowColor = waypointColor;
            }
            mode = null;
            color = null;
        }
    }

    private Map<String, Style> styles = new HashMap<>();
    public int size = 100;             // Größe des Waypoints in Prozent

    public List<String> friends = new ArrayList<>();
    private String friend;             // aus Version 1.0 bis 1.2, wird übernommen
    public boolean sharing = false;    // eigene Position schicken, Taste 0
    public String code = "";           // Freundes-Code, bei allen Freunden gleich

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
        config.styles.values().removeIf(style -> style == null);
        config.styles.values().forEach(Style::migrate);
        config.size = Math.clamp(config.size, MIN_SIZE, MAX_SIZE);
        List<String> names = config.friends == null ? List.of() : config.friends;
        config.setFriends(String.join(",", names) + "," + (config.friend == null ? "" : config.friend));
        config.friend = null;
        if (config.code == null) config.code = "";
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
        return styles.computeIfAbsent(name, n -> new Style());
    }

    /** Eingetragener Name in der eigenen Schreibweise oder null. */
    String match(String name) {
        for (String f : friends) if (f.equalsIgnoreCase(name)) return f;
        return null;
    }

    /** Groß/klein, Leerzeichen und Striche sind egal. Leer, wenn der Code zu kurz ist. */
    String cleanCode() {
        String c = code.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return c.length() >= 8 ? c : "";
    }

    static String newCode() {
        String letters = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) code.append('-');
            code.append(letters.charAt(random.nextInt(letters.length())));
        }
        return code.toString();
    }
}
