package de.elytrascanner;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Anzahl für ein gewähltes Item eingeben. */
final class CountScreen extends Screen {
    private final Screen parent;
    private final Config config;
    private final String id;
    private TextFieldWidget count;

    CountScreen(Screen parent, Config config, String id) {
        super(Text.literal("Wie viele mindestens? ").append(ItemPickerScreen.stack(id).getName()));
        this.parent = parent;
        this.config = config;
        this.id = id;
    }

    @Override
    protected void init() {
        count = new TextFieldWidget(textRenderer, width / 2 - 50, height / 2 - 20, 100, 20, Text.literal("Anzahl"));
        count.setMaxLength(4);
        count.setText(String.valueOf(config.wanted.getOrDefault(id, 1)));
        addDrawableChild(count);
        setInitialFocus(count);

        addDrawableChild(ButtonWidget.builder(Text.literal("OK"), b -> {
            String text = count.getText().trim();
            if (!text.matches("[0-9]{1,4}") || Integer.parseInt(text) < 1) return;
            config.wanted.put(id, Integer.parseInt(text));
            config.save();
            close();
        }).dimensions(width / 2 - 102, height / 2 + 10, 100, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Entfernen"), b -> {
            config.wanted.remove(id);
            config.save();
            close();
        }).dimensions(width / 2 + 2, height / 2 + 10, 100, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 40, 0xFFFFFFFF);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
