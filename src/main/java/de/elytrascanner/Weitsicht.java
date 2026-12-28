package de.elytrascanner;

/** Sichtweite aus dem Menü, von allen Mixins gelesen. */
public final class Weitsicht {
    private Weitsicht() { }

    /** Eingestellte Weite in Chunks oder 0, wenn die Weitsicht aus ist. */
    public static int chunks() {
        Config config = ElytraScannerClient.config;
        if (config == null || !config.viewEnabled) return 0;
        return Math.clamp(config.viewChunks, 10, 100);
    }

    public static float blocks() {
        return chunks() * 16.0f;
    }
}
