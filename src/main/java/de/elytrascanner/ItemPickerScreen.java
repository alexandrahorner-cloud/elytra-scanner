package de.elytrascanner;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Alle Items mit Suchleiste. */
final class ItemPickerScreen extends Screen {
    private final Screen parent;
    private final Config config;
    private final List<ItemStack> matches = new ArrayList<>();
    private final List<ButtonWidget> cells = new ArrayList<>();
    private String query = "";
    private int page;
    private int columns;
    private int perPage;
    private int left;

    ItemPickerScreen(Screen parent, Config config) {
        super(Text.literal("Item suchen"));
        this.parent = parent;
        this.config = config;
    }

    static ItemStack stack(String id) {
        return new ItemStack(Registries.ITEM.get(Identifier.of(id)));
    }

    @Override
    protected void init() {
        columns = Math.max(1, Math.min(14, (width - 20) / 20));
        int rows = Math.max(1, (height - 80) / 20);
        perPage = columns * rows;
        left = (width - columns * 20) / 2;

        TextFieldWidget search = new TextFieldWidget(textRenderer, width / 2 - 100, 20, 200, 20, Text.literal("Suche"));
        search.setText(query);
        search.setChangedListener(text -> {
            query = text;
            page = 0;
            filter();
        });
        addDrawableChild(search);
        setInitialFocus(search);

        cells.clear();
        for (int i = 0; i < perPage; i++) {
            int slot = i;
            ButtonWidget cell = ButtonWidget.builder(Text.empty(), button -> pick(slot))
                    .dimensions(left + i % columns * 20, 46 + i / columns * 20, 20, 20).build();
            cells.add(cell);
            addDrawableChild(cell);
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> turn(-1))
                .dimensions(width / 2 - 100, height - 26, 30, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Zurück"), b -> close())
                .dimensions(width / 2 - 50, height - 26, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> turn(1))
                .dimensions(width / 2 + 70, height - 26, 30, 20).build());
        filter();
    }

    private void filter() {
        String needle = query.toLowerCase(Locale.ROOT).trim();
        matches.clear();
        for (Item item : Registries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            if (stack.getName().getString().toLowerCase(Locale.ROOT).contains(needle)
                    || Registries.ITEM.getId(item).getPath().contains(needle)) {
                matches.add(stack);
            }
        }
        updateCells();
    }

    private void updateCells() {
        for (int i = 0; i < cells.size(); i++) cells.get(i).visible = page * perPage + i < matches.size();
    }

    private void turn(int step) {
        int pages = Math.max(1, (matches.size() + perPage - 1) / perPage);
        page = Math.floorMod(page + step, pages);
        updateCells();
    }

    private void pick(int slot) {
        ItemStack stack = matches.get(page * perPage + slot);
        client.setScreen(new CountScreen(parent, config, Registries.ITEM.getId(stack.getItem()).toString()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical != 0) turn(vertical > 0 ? -1 : 1);
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 7, 0xFFFFFFFF);
        ItemStack hovered = null;
        for (int i = 0; i < cells.size() && page * perPage + i < matches.size(); i++) {
            ItemStack stack = matches.get(page * perPage + i);
            context.drawItem(stack, cells.get(i).getX() + 2, cells.get(i).getY() + 2);
            if (cells.get(i).isHovered()) hovered = stack;
        }
        if (hovered != null) context.drawItemTooltip(textRenderer, hovered, mouseX, mouseY);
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
