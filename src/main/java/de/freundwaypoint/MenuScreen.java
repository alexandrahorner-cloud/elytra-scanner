package de.freundwaypoint;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Menü auf ß. */
final class MenuScreen extends Screen {
    private static final int GRAY = 0xFFC8C8C8;

    MenuScreen() {
        super(Text.literal("Freund-Waypoint"));
    }

    @Override
    protected void init() {
        int left = width / 2 - 100;
        TextFieldWidget friend = new TextFieldWidget(textRenderer, left, 52, 200, 20, Text.literal("Namen der Freunde"));
        friend.setMaxLength(180);
        friend.setText(String.join(", ", FreundWaypoint.config.friends));
        friend.setPlaceholder(Text.literal("Name1, Name2, Name3"));
        friend.setChangedListener(FreundWaypoint.config::setFriends);
        addDrawableChild(friend);
        setInitialFocus(friend);

        TextFieldWidget command = new TextFieldWidget(textRenderer, left, 92, 200, 20, Text.literal("Nachricht-Befehl"));
        command.setMaxLength(60);
        command.setText(FreundWaypoint.config.command);
        command.setChangedListener(text -> {
            if (!text.isBlank()) FreundWaypoint.config.command = text;
        });
        addDrawableChild(command);

        addDrawableChild(ButtonWidget.builder(Text.literal("Mich zeigen, wenn weit weg: "
                + (FreundWaypoint.config.sharing ? "§aAN" : "§cAUS")), b -> {
            if (FreundWaypoint.config.friends.isEmpty()) return;
            close();
            FreundWaypoint.toggle(client);
        }).dimensions(left, 124, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Marker weg"), b -> FreundWaypoint.SEEN.clear())
                .dimensions(left, 148, 98, 20).build());
        if (FreundWaypoint.request != null) {
            addDrawableChild(ButtonWidget.builder(Text.literal("§a" + FreundWaypoint.request + " annehmen (ihr seht euch beide)"), b -> {
                FreundWaypoint.accept();
                close();
            }).dimensions(left - 20, 174, 240, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), b -> close())
                .dimensions(left + 102, 148, 98, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 16, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Dein Name: " + client.getSession().getUsername()),
                width / 2, 29, GRAY);
        context.drawTextWithShadow(textRenderer, "Wer soll rot leuchten? (mit Komma)", width / 2 - 100, 41, GRAY);
        context.drawTextWithShadow(textRenderer, "Nachricht-Befehl (%s = Name):", width / 2 - 100, 81, GRAY);
    }

    @Override
    public void close() {
        FreundWaypoint.config.save();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
