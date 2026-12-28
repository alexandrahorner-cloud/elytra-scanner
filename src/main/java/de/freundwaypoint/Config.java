package de.freundwaypoint;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Liegt unter .minecraft/config/freund-waypoint.json, alles ist im Menü (ß) einstellbar. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public String friend = "";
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
        if (config.friend == null) config.friend = "";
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

    String line(String text) {
        String c = command.trim();
        if (c.startsWith("/")) c = c.substring(1).trim();
        c = c.contains("%s") ? c.replace("%s", friend) : c + " " + friend;
        return c + " " + text;
    }
}
