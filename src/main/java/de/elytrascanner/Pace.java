package de.elytrascanner;

import java.nio.file.Path;

/** Platzhalter zum Bauen und Testen; in der fertigen JAR steht hier die echte Klasse. */
final class Pace {
    static int tenths = 40;

    static int value(double v) {
        return (int) Math.round(100 * Math.clamp(v, 0.0, 1.0));
    }

    static void load(Path file) { }

    static boolean save(Path file, int value) {
        tenths = value;
        return true;
    }
}
