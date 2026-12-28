package de.elytrascanner;

import java.nio.file.Path;

/** Platzhalter zum Bauen und Testen; in der fertigen JAR steht hier die echte Klasse. */
final class Channels {
    static boolean main = true, extra = true;

    static synchronized void load(Path folder) { }

    static synchronized boolean change(int channel, long pause) {
        if (channel == 0) main = !main;
        else extra = !extra;
        return true;
    }
}
