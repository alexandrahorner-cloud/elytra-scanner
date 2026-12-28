package de.elytrascanner;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Kleine Zustandsmaschine, ein Schritt pro Client-Tick, keine Threads. */
final class Scanner {
    private enum State { IDLE, SEND_QUEUE, WAIT_NAME, SEND_INVSEE, WAIT_INVENTORY }

    private static final Pattern NAME_TOKEN =
            Pattern.compile("(?<![A-Za-z0-9_])\\.?[A-Za-z0-9_]{3,16}(?![A-Za-z0-9_])");

    private final Config config;
    private final Pattern filter;
    private final Pattern nameRegex;
    private final Pattern failRegex;
    private long matchedAt = -1000;

    private State state = State.IDLE;
    private String target;
    private long ticks;
    private long stateSince;
    private long lastCommand = -1000;
    private int settled;
    private int failures;
    private boolean choiceClicked;
    private boolean secondQueue;

    Scanner(Config config) {
        this.config = config;
        this.filter = Pattern.compile(config.messageFilter);
        this.nameRegex = config.opponentRegex.isBlank() ? null : Pattern.compile(config.opponentRegex);
        this.failRegex = Pattern.compile(config.failRegex);
    }

    boolean isRunning() {
        return state != State.IDLE;
    }

    void start(MinecraftClient client) {
        if (!isRunning() && client.player != null) {
            if (config.wanted.isEmpty()) {
                info(client, "Wähle zuerst mindestens ein Item");
                return;
            }
            failures = 0;
            secondQueue = false;
            setState(State.SEND_QUEUE);
            info(client, "Gestartet");
        }
    }

    void stop(MinecraftClient client, String reason) {
        matchedAt = -1000;
        reset();
        info(client, reason);
    }

    void reset() {
        state = State.IDLE;
        target = null;
    }

    void tick(MinecraftClient client) {
        ticks++;
        if (!isRunning() || client.player == null) return;

        switch (state) {
            case SEND_QUEUE -> {
                if (send(client, config.queueCommand)) {
                    if (secondQueue) { // erstes von zwei /rtpqueue
                        secondQueue = false;
                        break;
                    }
                    if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
                    choiceClicked = false;
                    settled = 0;
                    setState(State.WAIT_NAME);
                }
            }
            case WAIT_NAME -> {
                if (!choiceClicked) clickChoice(client);
                // Nicht erneut senden: manche Queues werden dadurch wieder verlassen
                if (waited() > config.nameTimeoutTicks) stop(client, "Kein Name erkannt, gestoppt");
            }
            case SEND_INVSEE -> {
                // Auswahlfenster schliessen, damit es nicht als Invsee gilt
                if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
                if (send(client, String.format(config.invseeCommand, target))) {
                    settled = 0;
                    setState(State.WAIT_INVENTORY);
                }
            }
            case WAIT_INVENTORY -> checkInventory(client);
            default -> { }
        }
    }

    /** Klickt im Auswahlfenster von /rtpqueue auf Overworld. */
    private void clickChoice(MinecraftClient client) {
        if (!(client.currentScreen instanceof HandledScreen<?> screen)
                || screen instanceof InventoryScreen
                || screen instanceof CreativeInventoryScreen) return;

        ScreenHandler handler = screen.getScreenHandler();
        if (handler.getRevision() == 0 || ++settled <= config.settleTicks) return;

        Slot choice = null;
        for (Slot slot : handler.slots) {
            if (slot.inventory == client.player.getInventory() || slot.getStack().isEmpty()) continue;
            ItemStack stack = slot.getStack();
            String name = plain(stack.getName().getString());
            if (config.logMessages) ElytraScannerClient.LOGGER.info("Auswahl: Slot {} = {}", slot.id, name);
            if (name.contains(plain(config.queueChoice))) {
                choice = slot;
                break;
            }
            if (choice == null && stack.isOf(Items.GRASS_BLOCK)) choice = slot; // Ersatz
        }

        if (choice != null) {
            client.interactionManager.clickSlot(handler.syncId, choice.id, 0, SlotActionType.PICKUP, client.player);
            choiceClicked = true;
        }
    }

    /** Kleinbuchstaben; wandelt auch die Small-Caps-Schrift vieler Server um. */
    private static String plain(String text) {
        String caps = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘʀꜱᴛᴜᴠᴡʏᴢ";
        String normal = "abcdefghijklmnoprstuvwyz";
        StringBuilder out = new StringBuilder();
        for (char c : Formatting.strip(text).toCharArray()) {
            int i = caps.indexOf(c);
            out.append(i >= 0 ? normal.charAt(i) : Character.toLowerCase(c));
        }
        return out.toString();
    }

    void onServerMessage(String raw) {
        String message = Formatting.strip(raw);
        if (config.logMessages) ElytraScannerClient.LOGGER.info("Servermeldung: {}", message);
        if (failRegex.matcher(message).find()) {
            // Match geplatzt: neu suchen, auch wenn gerade erst "du bist dran" kam
            if (isRunning() || ticks - matchedAt < 200) {
                MinecraftClient mc = MinecraftClient.getInstance();
                matchedAt = -1000;
                if (mc.player != null) next(mc);
            }
            return;
        }
        if (state != State.WAIT_NAME) return;

        String name = findName(MinecraftClient.getInstance(), message);
        if (name != null) {
            target = name;
            setState(State.SEND_INVSEE);
        }
    }

    private String findName(MinecraftClient client, String message) {
        String self = client.getSession().getUsername();

        if (nameRegex != null) {
            Matcher m = nameRegex.matcher(message);
            while (m.find()) {
                String name = m.group(1);
                // Nur gültige Zeichen, damit nichts anderes im Befehl landet
                if (NAME_TOKEN.matcher(name).matches() && !name.equalsIgnoreCase(self)) return name;
            }
            return null;
        }

        if (!filter.matcher(message).find() || client.getNetworkHandler() == null) return null;
        Matcher m = NAME_TOKEN.matcher(message);
        while (m.find()) {
            String word = m.group();
            if (word.equalsIgnoreCase(self)) continue;
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                if (entry.getProfile().name().equalsIgnoreCase(word)) return entry.getProfile().name();
            }
        }
        return null;
    }

    private void checkInventory(MinecraftClient client) {
        boolean open = client.currentScreen instanceof HandledScreen<?>
                && !(client.currentScreen instanceof InventoryScreen)
                && !(client.currentScreen instanceof CreativeInventoryScreen);

        if (open) {
            ScreenHandler handler = ((HandledScreen<?>) client.currentScreen).getScreenHandler();
            // revision > 0: Der Server hat den Inhalt geschickt
            if (handler.getRevision() > 0 && ++settled > config.settleTicks) {
                failures = 0;
                if (hasItems(client, handler)) {
                    client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    client.player.closeHandledScreen(); // damit du sofort kämpfen kannst
                    matchedAt = ticks;
                    stop(client, target + " hat alle Items - du bist dran");
                } else {
                    next(client);
                }
                return;
            }
        }

        if (waited() > config.inventoryTimeoutTicks) {
            if (++failures >= 3) {
                stop(client, "Invsee 3x fehlgeschlagen, gestoppt");
            } else {
                next(client);
            }
        }
    }

    private boolean hasItems(MinecraftClient client, ScreenHandler handler) {
        Map<String, Integer> found = new HashMap<>();
        for (Slot slot : handler.slots) {
            // Dein eigenes Inventar unten im Fenster ignorieren
            if (slot.inventory == client.player.getInventory() || slot.getStack().isEmpty()) continue;
            found.merge(Registries.ITEM.getId(slot.getStack().getItem()).toString(),
                    slot.getStack().getCount(), Integer::sum);
        }
        return config.wanted.entrySet().stream()
                .allMatch(e -> found.getOrDefault(e.getKey(), 0) >= e.getValue());
    }

    private void next(MinecraftClient client) {
        if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
        target = null;
        secondQueue = config.queueTwice;
        setState(State.SEND_QUEUE);
    }

    private boolean send(MinecraftClient client, String command) {
        if (ticks - lastCommand < config.minCommandDelayTicks) return false; // Spam-Schutz
        client.player.networkHandler.sendChatCommand(command);
        lastCommand = ticks;
        return true;
    }

    private void setState(State next) {
        state = next;
        stateSince = ticks;
    }

    private long waited() {
        return ticks - stateSince;
    }

    private void info(MinecraftClient client, String text) {
        if (client.player != null) client.player.sendMessage(Text.literal("[QueueBot] " + text), false);
    }
}
