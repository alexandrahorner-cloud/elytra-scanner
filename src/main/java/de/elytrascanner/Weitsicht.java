package de.elytrascanner;

/** Sichtweite nach oben und unten, von allen Mixins gelesen. */
public final class Weitsicht {
    public static final int MIN = 100;
    public static final int MAX = 1000;

    private Weitsicht() { }

    /** Eingestellte Weite: bis hierhin ist die Sicht ganz klar. */
    public static float blocks() {
        Config config = ElytraScannerClient.config;
        return config == null ? 0.0f : Math.clamp(config.viewBlocks, MIN, MAX);
    }

    /** Etwas mehr als eingestellt: dahinter läuft der Nebel aus. */
    public static float reach() {
        return blocks() * 1.25f;
    }

    public static int chunks() {
        return (int) Math.ceil(reach() / 16.0f);
    }
}
