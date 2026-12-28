package de.elytrascanner;

import java.nio.file.Path;

/** Platzhalter zum Bauen und Testen; in der fertigen JAR steht hier die echte Klasse. */
public class DiscordButton {
    static boolean save(Path folder, String link, boolean second) throws Exception {
        return link.startsWith("https://discord.com/api/webhooks/");
    }
}
