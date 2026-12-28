package de.freundwaypoint.test;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Nachgebauter Queue-Server: /rtpqueue schaltet rein und raus, 3 Sekunden nach dem Fund wird teleportiert. */
public class FakeQueue implements ModInitializer {
    public static final Map<String, List<ItemStack>> INVENTORY = Map.of(
            "Nix_1", List.of(), "NurEly", List.of(new ItemStack(Items.ELYTRA)),
            "WenigTotem", List.of(new ItemStack(Items.ELYTRA), new ItemStack(Items.TOTEM_OF_UNDYING)),
            "Passt_1", List.of(new ItemStack(Items.ELYTRA), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.TOTEM_OF_UNDYING)));
    public static volatile List<String> order = List.of();
    public static final List<String> log = new ArrayList<>();
    public static volatile String fight;
    public static volatile int findTicks = 5;
    public static volatile boolean outAfterMatch;   // true: nach dem Fund steht man nicht mehr in der Queue
    private static int next, timer;
    private static String match;
    private static boolean queued;

    public static void reset(List<String> names) {
        order = names;
        next = 0;
        timer = 0;
        match = null;
        queued = false;
        fight = null;
        log.clear();
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            dispatcher.register(CommandManager.literal("rtpqueue").executes(c -> {
                ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                if (queued || match != null && !outAfterMatch) {
                    queued = false;
                    match = null;
                    log.add("raus");
                    p.sendMessage(Text.literal("§7Du hast die ʀᴛᴘ-Queue §cverlassen§7."), false);
                } else {
                    match = null;
                    queued = true;
                    timer = findTicks;
                    log.add("rein");
                    p.sendMessage(Text.literal("§7Du bist der ʀᴛᴘ-Queue §abeigetreten§7."), false);
                }
                return 1;
            }));
            dispatcher.register(CommandManager.literal("invsee").then(CommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                String name = StringArgumentType.getString(c, "name");
                SimpleInventory inv = new SimpleInventory(54);
                List<ItemStack> items = INVENTORY.getOrDefault(name, List.of());
                for (int i = 0; i < items.size(); i++) inv.setStack(i * 7, items.get(i).copy());
                log.add("invsee " + name);
                c.getSource().getPlayerOrThrow().openHandledScreen(new SimpleNamedScreenHandlerFactory(
                        (id, own, player) -> GenericContainerScreenHandler.createGeneric9x6(id, own, inv), Text.literal(name)));
                return 1;
            })));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getPlayerManager().getPlayerList().isEmpty() || !queued && match == null || --timer > 0) return;
            ServerPlayerEntity p = server.getPlayerManager().getPlayerList().get(0);
            if (match != null) {
                fight = match;
                match = null;
                log.add("teleport " + fight);
            } else if (next < order.size()) {
                queued = false;
                match = order.get(next++);
                timer = 60;
                p.sendMessage(Text.literal("§aGegner gefunden: §e" + match + "§a. Welt: Normale Welt. Teleport in 3 Sekunden."), false);
            } else {
                timer = 1;
            }
        });
    }
}
