package de.elytrascanner;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ElytraScannerClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("ElytraScanner");

    /** Auch vom Nebel-Mixin gelesen. */
    public static Config config;
    static Scanner scanner;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        Leave.hunt = config.rtpMode;
        Leave.target = config.rtpTarget == null ? "" : config.rtpTarget;
        scanner = new Scanner(config);
        QueuePages.register();

        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.elytrascanner.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_U,
                KeyBinding.Category.create(Identifier.of("elytrascanner", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.wasPressed()) {
                if (scanner.isRunning()) scanner.stop(client, "Gestoppt");
                else if (client.currentScreen == null) client.setScreen(new MenuScreen(config, scanner));
            }
            scanner.tick(client);
        });

        // Damit U auch bei offenem Invsee-Fenster stoppt
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof HandledScreen<?>)) return;
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> {
                if (scanner.isRunning() && toggle.matchesKey(key)) {
                    scanner.stop(client, "Gestoppt");
                    return false;
                }
                return true;
            });
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) ->
                scanner.onServerMessage(message.getString()));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> scanner.reset());
    }
}
