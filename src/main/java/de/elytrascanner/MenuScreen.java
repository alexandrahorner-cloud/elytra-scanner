package de.elytrascanner;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

/** Menü auf Taste U. */
final class MenuScreen extends Screen {
    private static final String[][] ITEMS = {
            {"Elytra", "minecraft:elytra"},
            {"Totem", "minecraft:totem_of_undying"},
            {"Mace", "minecraft:mace"},
            {"Netherite-Schwert", "minecraft:netherite_sword"},
            {"Verz. Goldapfel", "minecraft:enchanted_golden_apple"},
            {"Enderperle", "minecraft:ender_pearl"},
            {"End-Kristall", "minecraft:end_crystal"},
            {"Windkugel", "minecraft:wind_charge"}
    };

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

        for (int i = 0; i < ITEMS.length; i++) {
            String label = ITEMS[i][0];
            String id = ITEMS[i][1];
            addDrawableChild(ButtonWidget.builder(onOff(label, config.requiredItems.contains(id)), button -> {
                if (!config.requiredItems.remove(id)) config.requiredItems.add(id);
                button.setMessage(onOff(label, config.requiredItems.contains(id)));
            }).dimensions(left + (i % 2) * 158, top + (i / 2) * 22, 150, 20).build());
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
                setMessage(Text.literal("Sichtweite hoch/runter: " + config.viewChunks + " Chunks"));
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
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
