package de.elytrascanner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Liegt nach dem ersten Start unter .minecraft/config/queuebot.json */
public final class Config {
    public String queueCommand = "rtpqueue";          // ohne "/"
    public String queueChoice = "normalen";          // Auswahl im rtpqueue-Fenster
    public String invseeCommand = "invsee %s";        // %s = Spielername
    public String messageFilter = "(?i)(rtp|queue|teleport|match)";
    public String opponentRegex = "(?i)Gegner gefunden:\\s*(\\.?[A-Za-z0-9_]{3,16})"; // Gruppe 1 = Name
    public String failRegex = "(?i)(keine sichere RTP-Position|nicht mehr verfügbar)";
    // optional, Gruppe 1 = Name
    public int minCommandDelayTicks = 10;             // 20 Ticks = 1 Sekunde
    public int nameTimeoutTicks = 600;                // max. Warten in der Queue
    public int inventoryTimeoutTicks = 30;
    public int settleTicks = 2;                       // Wartezeit nach Inventar-Empfang
    public boolean logMessages = true;                // Servermeldungen ins Log schreiben

    // Einstellungen aus dem Menü (Taste U)
    public Map<String, Integer> wanted = new LinkedHashMap<>(Map.of("minecraft:elytra", 1)); // Item -> Mindestanzahl
    public boolean queueTwice = false;               // /rtpqueue zweimal senden
    public boolean rtpMode = false;                  // true: antreten, false: nur scannen
    public String rtpTarget = "";                    // nur gegen diesen Spieler, leer = jeder mit den Items
    public boolean viewEnabled = false;
    public int viewBlocks = 1000;                    // klare Sicht nach oben/unten, 100 bis 1000
    public int viewChunks = 32;                      // 10 bis 100

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("queuebot.json");
    }

    public void save() {
        try {
            Files.writeString(path(), GSON.toJson(this));
        } catch (Exception e) {
            ElytraScannerClient.LOGGER.error("Config konnte nicht gespeichert werden", e);
        }
    }

    public static Config load() {
        Path file = path();
        try {
            if (Files.exists(file)) {
                Config loaded = GSON.fromJson(Files.readString(file), Config.class);
                if (loaded != null) return loaded;
            } else {
                new Config().save();
            }
        } catch (Exception e) {
            ElytraScannerClient.LOGGER.error("Config fehlerhaft, nutze Standardwerte", e);
        }
        return new Config();
    }
}
