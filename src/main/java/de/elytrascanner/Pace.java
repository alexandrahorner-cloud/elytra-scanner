package de.elytrascanner;

import java.nio.file.Path;

/** Platzhalter zum Bauen und Testen; in der fertigen JAR steht hier die echte Klasse. */
final class Pace {
    static int tenths = 40;
    static long deadline = System.nanoTime();

    static int value(double v) {
        return (int) Math.round(100 * Math.clamp(v, 0.0, 1.0));
    }

    static void pause() {
        deadline = System.nanoTime() + tenths * 100_000_000L;
    }

    static boolean waiting() {
        return System.nanoTime() - deadline < 0;
    }

    static void sent() {
        deadline = System.nanoTime() + Math.clamp(tenths, 10, 30) * 100_000_000L;
    }

    static void load(Path file) { }

    static boolean save(Path file, int value) {
        tenths = value;
        return true;
    }
}
