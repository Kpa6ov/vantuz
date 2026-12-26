package com.he.vantuz;

import com.he.vantuz.command.ChatCommands;
import com.he.vantuz.config.ConfigManager;
import com.he.vantuz.config.LegacyVantuzMigration;
import com.he.vantuz.config.ProfileService;
import com.he.vantuz.event.EventBus;
import com.he.vantuz.gui.HudRenderer;
import com.he.vantuz.gui.crosshair.CrosshairRenderer;
import com.he.vantuz.gui.crosshair.CrosshairStore;
import com.he.vantuz.module.ModuleManager;
import com.he.vantuz.module.misc.AutoUpdate;
import com.he.vantuz.util.Updater;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VantuzClient implements ClientModInitializer {
    public static final String MOD_ID = "vantuz";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final EventBus EVENTS = new EventBus();

    public static ModuleManager MODULES;
    public static ConfigManager CONFIG;
    /** Owns profile cards, apply/save/rename/delete and the Next/Previous hotkeys. */
    public static ProfileService PROFILES;
    private boolean updateResultRequested;

    @Override
    public void onInitializeClient() {
        // Must stay first: moves pre-rename state before any config, stats,
        // gallery, crosshair or updater code resolves the new paths.
        LegacyVantuzMigration.migrate();

        ResourceManagerHelper.registerBuiltinResourcePack(
                Identifier.of(MOD_ID, "pvp"),
                FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow(),
                Text.literal("Vantuz PvP"),
                ResourcePackActivationType.DEFAULT_ENABLED);

        MODULES = new ModuleManager();
        MODULES.init();

        CONFIG = new ConfigManager();
        CONFIG.load();
        com.he.vantuz.statistics.Statistics.init();
        com.he.vantuz.gui.statistics.StatisticsCenterRuntime.install();
        com.he.vantuz.gallery.GalleryCapture.install();

        CrosshairStore.get().start();
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override public Identifier getFabricId() {
                        return Identifier.of(MOD_ID, "crosshair_textures");
                    }

                    @Override public void reload(ResourceManager manager) {
                        CrosshairRenderer.clear();
                        CrosshairStore.get().reload();
                    }
                });

        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override public Identifier getFabricId() { return Identifier.of(MOD_ID, "gallery_textures"); }
                    @Override public void reload(ResourceManager manager) { com.he.vantuz.gallery.GalleryRuntime.reload(); com.he.vantuz.gui.LiquidSurface.reload(); }
                });

        // Created after the config so the active profile is known.
        PROFILES = new ProfileService();

        ClientSendMessageEvents.ALLOW_CHAT.register(ChatCommands::handle);
        // Joining a world or a server never loads or
        // swaps a profile; settings stay universal and are changed by hand only.
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            com.he.vantuz.module.extras.AutoReconnect reconnect = com.he.vantuz.module.extras.AutoReconnect.instance();
            if (reconnect != null && client.isOnThread()
                    && !com.he.vantuz.multi.MultiSessionManager.isBackground()
                    && handler == client.getNetworkHandler()) reconnect.joined();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Chat isn't visible at the title screen. Wait until Minecraft can actually
            // show the result, regardless of AutoUpdate's current enabled setting.
            if (!updateResultRequested && client.getOverlay() == null && client.textRenderer != null) {
                updateResultRequested = true;
                Updater.readResult(result -> client.execute(() -> {
                    result.ifPresent(ChatCommands::reportUpdate);
                    AutoUpdate update = MODULES.get(AutoUpdate.class);
                    if (update != null) update.onClientStarted(result.isPresent());
                }));
            }
            var chat = MODULES.get(com.he.vantuz.module.extras.ClientChat.class);
            com.he.vantuz.relay.ClientChatPresence.setVisible(
                    chat != null && chat.isEnabled() && chat.showServer.get());
            com.he.vantuz.relay.ClientChatPresence.tick();
            com.he.vantuz.statistics.Statistics.tick(client);
            MODULES.onTick();
            com.he.vantuz.gui.statistics.StatisticsCenterRuntime.tick();
            CrosshairRenderer.trim();
            if (chat != null) com.he.vantuz.gui.ClientChatNotifications.tick(chat);
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            com.he.vantuz.module.combat.MaceKiller.observeFallBoundary();
            MODULES.onTickStart();
        });
        WorldRenderEvents.AFTER_ENTITIES.register(MODULES::onRender);
        HudRenderCallback.EVENT.register((context, tickCounter) -> HudRenderer.render(context));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            com.he.vantuz.gui.LiquidSurface.release();
            try {
                var chat = MODULES.get(com.he.vantuz.module.extras.ClientChat.class);
                if (chat != null && chat.isEnabled()) chat.onDisable();
                else com.he.vantuz.gui.ClientChatNotifications.stop();
                CONFIG.save();
            } finally {
                try {
                    try {
                        try {
                            com.he.vantuz.module.render.Notifications.clearScreenshot();
                            com.he.vantuz.gallery.GalleryRuntime.close();
                        } finally {
                            com.he.vantuz.statistics.Statistics.close();
                        }
                    } finally {
                        CrosshairStore.get().close();
                        CrosshairRenderer.clear();
                    }
                } finally {
                    Updater.applyOnExit();
                }
            }
        });
        com.he.vantuz.gui.AutoReconnectButton.register();

        LOGGER.info("{} loaded with {} modules", MOD_ID, MODULES.all().size());
    }
}
