package de.elytrascanner;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.Map;

/** Menü auf Taste U. */
final class MenuScreen extends Screen {
    private final Config config;
    private final Scanner scanner;

    MenuScreen(Config config, Scanner scanner) {
        super(Text.literal("Queue Bot - Gegner braucht alle gewählten Items"));
        this.config = config;
        this.scanner = scanner;
    }

    @Override
    protected void init() {
        int left = width / 2 - 154;
        int top = 30;

        addDrawableChild(ButtonWidget.builder(Text.literal("Items wählen..."),
                button -> client.setScreen(new ItemPickerScreen(this, config)))
                .dimensions(left, top, 308, 20).build());

        // Gewählte Items: Klick ändert die Anzahl
        int i = 0;
        for (Map.Entry<String, Integer> entry : config.wanted.entrySet()) {
            if (i == 6) break;
            String id = entry.getKey();
            Text label = Text.literal(entry.getValue() + "x ").append(ItemPickerScreen.stack(id).getName());
            addDrawableChild(ButtonWidget.builder(label,
                    button -> client.setScreen(new CountScreen(this, config, id)))
                    .dimensions(left + (i % 2) * 158, top + 22 + (i / 2) * 22, 150, 20).build());
            i++;
        }

        int y = top + 4 * 22 + 6;
        addDrawableChild(ButtonWidget.builder(onOff("/rtpqueue zweimal", config.queueTwice), button -> {
            config.queueTwice = !config.queueTwice;
            button.setMessage(onOff("/rtpqueue zweimal", config.queueTwice));
        }).dimensions(left, y, 150, 20).build());

        addDrawableChild(ButtonWidget.builder(onOff("Weitsicht", config.viewEnabled), button -> {
            config.viewEnabled = !config.viewEnabled;
            button.setMessage(onOff("Weitsicht", config.viewEnabled));
        }).dimensions(left + 158, y, 150, 20).build());

        addDrawableChild(new SliderWidget(left, y + 22, 308, 20, Text.empty(), (config.viewChunks - 10) / 90.0) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Text.literal("Sichtweite hoch/runter: " + config.viewChunks + " Chunks ("
                        + config.viewChunks * 16 + " Blöcke)"));
            }

            @Override
            protected void applyValue() {
                config.viewChunks = 10 + (int) Math.round(value * 90);
            }
        });

        addDrawableChild(ButtonWidget.builder(Text.literal("Bot starten"), button -> {
            close();
            scanner.start(client);
        }).dimensions(left, y + 50, 150, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), button -> close())
                .dimensions(left + 158, y + 50, 150, 20).build());
    }

    private static Text onOff(String label, boolean on) {
        return Text.literal(label + (on ? ": §aAN" : ": §cAUS"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        config.save();
        // Sichtbare Chunks neu suchen, sonst gilt die neue Weite erst nach dem Weiterfliegen
        if (client.world != null) client.worldRenderer.scheduleTerrainUpdate();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
