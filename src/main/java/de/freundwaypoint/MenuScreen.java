package de.freundwaypoint;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Menü auf ß: Spieler eintragen und für jeden das Aussehen wählen. */
final class MenuScreen extends Screen {
    private static final int GRAY = 0xFFC8C8C8;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int PANEL = 300;
    private static final int ROWS = 5;
    private static final int LIST_TOP = 48;

    private final Config config = FreundWaypoint.config;
    private final int page;
    private TextFieldWidget nameField;

    MenuScreen() {
        this(0);
    }

    private MenuScreen(int page) {
        super(Text.literal("Freund-Waypoint"));
        this.page = Math.min(page, pages() - 1);
    }

    private static int pages() {
        return Math.max(1, (FreundWaypoint.config.friends.size() + ROWS - 1) / ROWS);
    }

    @Override
    protected void init() {
        int left = width / 2 - PANEL / 2;

        nameField = new TextFieldWidget(textRenderer, left, 24, 218, 20, Text.literal("Name"));
        nameField.setMaxLength(100);
        nameField.setPlaceholder(Text.literal("Name eintragen"));
        addDrawableChild(nameField);
        setInitialFocus(nameField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Hinzufügen"), b -> {
            addTypedName();
            client.setScreen(new MenuScreen(pages() - 1));
        }).dimensions(left + 222, 24, 78, 20).build());

        for (int i = page * ROWS; i < Math.min(config.friends.size(), (page + 1) * ROWS); i++) {
            String name = config.friends.get(i);
            Config.Style style = config.style(name);
            int y = LIST_TOP + (i - page * ROWS) * 21;
            addDrawableChild(ButtonWidget.builder(Text.literal(style.mode.label), b -> {
                style.mode = Config.Mode.values()[(style.mode.ordinal() + 1) % Config.Mode.values().length];
                b.setMessage(Text.literal(style.mode.label));
            }).dimensions(left + 112, y, 106, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal(style.color.label), b -> {
                style.color = Config.Color.values()[(style.color.ordinal() + 1) % Config.Color.values().length];
                b.setMessage(Text.literal(style.color.label));
            }).dimensions(left + 222, y, 54, 20).build());
            addDrawableChild(ButtonWidget.builder(Text.literal("X"), b -> {
                config.removeFriend(name);
                FreundWaypoint.SEEN.remove(name);
                client.setScreen(new MenuScreen(page));
            }).dimensions(left + 280, y, 20, 20).build());
        }

        int y = LIST_TOP + ROWS * 21 + 3;
        addDrawableChild(new SliderWidget(left, y, 98, 20, Text.empty(),
                (config.size - Config.MIN_SIZE) / (double) (Config.MAX_SIZE - Config.MIN_SIZE)) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Text.literal("Größe: " + config.size + " %"));
            }

            @Override
            protected void applyValue() {
                config.size = Config.MIN_SIZE + (int) Math.round(value * (Config.MAX_SIZE - Config.MIN_SIZE) / 10) * 10;
            }
        });
        addDrawableChild(new SliderWidget(left + 101, y, 98, 20, Text.empty(), (config.interval - 1) / 9.0) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Text.literal("Update: alle " + config.interval + " s"));
            }

            @Override
            protected void applyValue() {
                config.interval = 1 + (int) Math.round(value * 9);
            }
        });
        addDrawableChild(ButtonWidget.builder(shareText(), b -> {
            addTypedName();
            if (config.friends.isEmpty()) return;
            FreundWaypoint.toggle(client);
            b.setMessage(shareText());
        }).dimensions(left + 202, y, 98, 20).build());

        TextFieldWidget command = new TextFieldWidget(textRenderer, left + 90, y + 23, 104, 20, Text.literal("Nachricht-Befehl"));
        command.setMaxLength(60);
        command.setText(config.command);
        command.setChangedListener(text -> {
            if (!text.isBlank()) config.command = text;
        });
        addDrawableChild(command);
        if (pages() > 1) {
            addDrawableChild(ButtonWidget.builder(Text.literal((page + 1) + "/" + pages() + " >"),
                    b -> client.setScreen(new MenuScreen((page + 1) % pages())))
                    .dimensions(left + 198, y + 23, 38, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("Fertig"), b -> close())
                .dimensions(left + 240, y + 23, 60, 20).build());

        if (FreundWaypoint.request != null) {
            addDrawableChild(ButtonWidget.builder(Text.literal("§a" + FreundWaypoint.request + " annehmen (ihr seht euch beide)"), b -> {
                FreundWaypoint.accept();
                close();
            }).dimensions(left, y + 46, PANEL, 20).build());
        }
    }

    private Text shareText() {
        return Text.literal("Mich zeigen: " + (config.sharing ? "§aAN" : "§cAUS"));
    }

    private void addTypedName() {
        config.addFriend(nameField.getText());
        nameField.setText("");
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int left = width / 2 - PANEL / 2;
        context.drawTextWithShadow(textRenderer, title, left, 10, WHITE);
        String own = "Dein Name: " + client.getSession().getUsername();
        context.drawTextWithShadow(textRenderer, own, left + PANEL - textRenderer.getWidth(own), 10, GRAY);
        for (int i = page * ROWS; i < Math.min(config.friends.size(), (page + 1) * ROWS); i++) {
            String name = config.friends.get(i);
            context.drawTextWithShadow(textRenderer, name, left + 2, LIST_TOP + (i - page * ROWS) * 21 + 6,
                    0xFF000000 | config.style(name).color.rgb);
        }
        if (config.friends.isEmpty()) {
            context.drawTextWithShadow(textRenderer, "Noch niemand eingetragen", left + 2, LIST_TOP + 6, GRAY);
        }
        context.drawTextWithShadow(textRenderer, "Nachricht-Befehl:", left, LIST_TOP + ROWS * 21 + 32, GRAY);
    }

    @Override
    public void close() {
        addTypedName();
        config.save();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
