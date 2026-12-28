package de.elytrascanner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Liegt nach dem ersten Start unter .minecraft/config/elytrascanner.json */
public final class Config {
    public String queueCommand = "rtpqueue";          // ohne "/"
    public String queueChoice = "overworld";         // Auswahl im rtpqueue-Fenster
    public String invseeCommand = "invsee ing %s";    // %s = Spielername
    public String messageFilter = "(?i)(rtp|queue|teleport|match)";
    public String nameRegex = "";                     // optional, Gruppe 1 = Name
    public int minCommandDelayTicks = 10;             // 20 Ticks = 1 Sekunde
    public int nameTimeoutTicks = 600;                // max. Warten in der Queue
    public int inventoryTimeoutTicks = 30;
    public int settleTicks = 2;                       // Wartezeit nach Inventar-Empfang
    public boolean logMessages = true;                // Servermeldungen ins Log schreiben

    public static Config load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Path file = FabricLoader.getInstance().getConfigDir().resolve("elytrascanner.json");
        try {
            if (Files.exists(file)) {
                Config loaded = gson.fromJson(Files.readString(file), Config.class);
                if (loaded != null) return loaded;
            } else {
                Files.writeString(file, gson.toJson(new Config()));
            }
        } catch (Exception e) {
            ElytraScannerClient.LOGGER.error("Config fehlerhaft, nutze Standardwerte", e);
        }
        return new Config();
    }
}
