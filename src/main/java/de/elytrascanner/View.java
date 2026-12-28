package de.elytrascanner;

/** Platzhalter zum Bauen und Testen; in der fertigen JAR steht hier die echte Klasse. */
final class View {
    static String change(int kind, boolean next) {
        return kind == 0 ? "Chunks: " + (next ? 16 : 12) : kind == 1 ? "Entitäten: 100 %" : "Distant Horizons fehlt";
    }
}
