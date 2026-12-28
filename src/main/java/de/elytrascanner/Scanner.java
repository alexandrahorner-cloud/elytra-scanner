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

    // Antwort auf /rtpqueue, wenn man dadurch aus der Queue geflogen statt beigetreten ist
    private static final Pattern LEFT_QUEUE = Pattern.compile("(queue|warteschlange|suche).*(verlassen|abgebrochen|entfernt|beendet|left)");
    private static final Pattern JOINED_QUEUE = Pattern.compile("(queue|warteschlange|suche).*(beigetreten|betreten|joined)");
    private static final int RETRY_TICKS = 1800;    // RTP-Modus: so lange auf einen Gegner warten, dann neu anstellen
    private static final int REPLY_TICKS = 60;      // so lange gilt eine Meldung als Antwort auf /rtpqueue
    private static final int SHOT_TICKS = 25;       // höchstens so lange auf das Discord-Bild warten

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
    private int rejoins;
    private boolean leaving;        // Match verlassen, die Antwort des Servers steht noch aus
    private int shotWait;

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
            if (Leave.hunt && Leave.target.isEmpty() && config.wanted.isEmpty()) {
                info(client, "Wähle zuerst mindestens ein Item");
                return;
            }
            failures = 0;
            rejoins = 0;
            leaving = false;
            setState(State.SEND_QUEUE);
            info(client, Leave.hunt ? "RTP gestartet, ich suche bis ein Gegner passt" : "Gestartet");
        }
    }

    void stop(MinecraftClient client, String reason) {
        Leave.cancel(client);
        matchedAt = -1000;
        reset();
        info(client, reason);
    }

    void reset() {
        Leave.reset();
        state = State.IDLE;
        target = null;
    }

    void tick(MinecraftClient client) {
        ticks++;
        if (!isRunning() || client.player == null) return;

        switch (state) {
            case SEND_QUEUE -> {
                if (send(client, config.queueCommand, false)) {
                    leaving = false;
                    if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
                    choiceClicked = false;
                    settled = 0;
                    setState(State.WAIT_NAME);
                }
            }
            case WAIT_NAME -> {
                if (!choiceClicked) clickChoice(client);
                // Nicht erneut senden: manche Queues werden dadurch wieder verlassen
                if (Leave.hunt) {
                    if (waited() > RETRY_TICKS) setState(State.SEND_QUEUE); // nie aufgeben
                } else if (waited() > config.nameTimeoutTicks) {
                    stop(client, "Kein Name erkannt, gestoppt");
                }
            }
            case SEND_INVSEE -> {
                // Auswahlfenster schliessen, damit es nicht als Invsee gilt
                if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
                // im RTP-Modus zählt jede Sekunde bis zum Teleport, deshalb ohne Pause
                if (send(client, String.format(config.invseeCommand, target), Leave.hunt)) {
                    settled = 0;
                    shotWait = 0;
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
        if (message.startsWith("[QueueBot]")) return; // eigene Meldungen
        if (config.logMessages) ElytraScannerClient.LOGGER.info("Servermeldung: {}", message);
        if (failRegex.matcher(message).find()) {
            // Match geplatzt: neu suchen, auch wenn gerade erst "du bist dran" kam
            if (isRunning() || ticks - matchedAt < 200) {
                MinecraftClient mc = MinecraftClient.getInstance();
                matchedAt = -1000;
                if (mc.player != null) {
                    Leave.reset();
                    next(mc);
                }
            }
            return;
        }
        // Das Verlassen hat stattdessen neu angestellt: dann nicht noch einmal senden, das ginge wieder raus
        boolean again = leaving && state == State.SEND_QUEUE;
        if (again && JOINED_QUEUE.matcher(plain(message)).find()) {
            choiceClicked = false;
            settled = 0;
            setState(State.WAIT_NAME);
            return;
        }
        if (state != State.WAIT_NAME && !again) return;

        // /rtpqueue schaltet um: kam statt "beigetreten" ein "verlassen", gleich noch einmal senden
        if (Leave.hunt && !again && waited() <= REPLY_TICKS && rejoins < 3 && LEFT_QUEUE.matcher(plain(message)).find()) {
            rejoins++;
            setState(State.SEND_QUEUE);
            return;
        }

        String name = findName(MinecraftClient.getInstance(), message);
        if (name != null) {
            target = name;
            rejoins = 0;
            setState(State.SEND_INVSEE);
            Leave.now(target);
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
                if (!Shots.ready(client, target) && (!Leave.hunt || ++shotWait < SHOT_TICKS)) return;
                boolean items = hasItems(client, handler);
                if (Leave.hunt) {
                    if (Leave.locked || Leave.target.isEmpty() && items) {
                        accept(client);
                    } else {
                        next(client);
                    }
                    return;
                }
                if (items) {
                    client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    matchedAt = ticks;
                }
                next(client);
                return;
            }
        }

        if (waited() > config.inventoryTimeoutTicks) {
            if (Leave.locked) { // den gesuchten Spieler nicht verpassen, auch ohne Inventar
                accept(client);
            } else if (++failures >= (Leave.hunt ? 10 : 3)) {
                stop(client, "Invsee " + failures + "x fehlgeschlagen, gestoppt");
            } else {
                next(client);
            }
        }
    }

    /** Passender Gegner: im Match bleiben, der Server teleportiert gleich. */
    private void accept(MinecraftClient client) {
        String name = target;
        Leave.reset(); // damit stop() nicht wieder rausgeht
        if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
        client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        stop(client, name + " passt - du bist dran!");
        matchedAt = ticks; // platzt das Match noch, sucht der Bot von selbst weiter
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
        leaving = Leave.pending;
        Leave.cancel(client);
        Pace.pause();
        if (client.currentScreen instanceof HandledScreen<?>) client.player.closeHandledScreen();
        target = null;
        rejoins = 0;
        setState(State.SEND_QUEUE);
    }

    private boolean send(MinecraftClient client, String command, boolean urgent) {
        if (!urgent && Pace.waiting()) return false;
        if (ticks - lastCommand < config.minCommandDelayTicks) return false; // Spam-Schutz
        client.player.networkHandler.sendChatCommand(command);
        Pace.sent();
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
