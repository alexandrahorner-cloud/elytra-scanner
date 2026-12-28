package de.elytrascanner;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

/** Regler im Menü: Sichtweite nach oben und unten, 100 bis 1000 Blöcke in 50er-Schritten. */
final class BlockSlider extends SliderWidget {
    private static final int STEP = 50;

    private BlockSlider(int x, int y) {
        super(x, y, 150, 20, Text.empty(),
                (Weitsicht.blocks() - Weitsicht.MIN) / (double) (Weitsicht.MAX - Weitsicht.MIN));
        updateMessage();
    }

    static SliderWidget make(int width) {
        return new BlockSlider(width / 2 - 154, 146);
    }

    @Override
    protected void updateMessage() {
        setMessage(Text.literal("Sicht: " + (int) Weitsicht.blocks() + " Blöcke"));
    }

    @Override
    protected void applyValue() {
        int steps = (int) Math.round(value * (Weitsicht.MAX - Weitsicht.MIN) / STEP);
        ElytraScannerClient.config.viewBlocks = Weitsicht.MIN + steps * STEP;
        // Sichtbare Chunks neu suchen, sonst gilt die neue Weite erst nach dem Weiterfliegen
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null) client.worldRenderer.scheduleTerrainUpdate();
    }
}
