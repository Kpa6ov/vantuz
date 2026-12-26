package com.he.vantuz.module.misc;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.event.PacketEvent;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.network.ClientCommandSource;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Identifies what a server runs without /plugins.
 *
 * <p>Sources: custom payload channels (plug-in names appear in the identifier), the
 * command tree the server sends to the client, the server brand, and the exact text of
 * every disconnect, because custom cores name their checks in the kick reason
 * ("AnticheatKick Reach"). Everything is also dumped to {@code config/vantuz/probe.txt}
 * so the chat is not flooded.
 *
 * <p>The active probe sends a random nonexistent command and then a list of known
 * anti-cheat commands, comparing each system reply with the control reply. A
 * registered command hidden behind permissions answers differently from an unknown
 * one; a server that answers everything identically cannot be told apart.
 *
 * <p>The optional behavioral probe sends a short series of characteristic cheat
 * packets (duplicate aim, bad pitch, tiny fly, timer burst, attack-after-move) and
 * records whether the server answers with a set-back, a kick, or nothing. It is
 * off by default and must only be used from a throwaway account.
 */
public class ServerProbe extends Module {
    private static final long JOIN_DELAY_MS = 2_000L;
    private static final int REPLY_CLIP = 200;
    private static final long BEHAVIOR_WINDOW_MS = 1_500L;
    private static final long BEHAVIOR_GAP_MS = 300L;
    private static final long BEHAVIOR_RESTORE_MS = 100L;
    private static final double BEHAVIOR_TARGET_RANGE = 3.5;
    private static final int KICK_CLIP = 300;

    private static final Map<String, String> KNOWN = Map.ofEntries(
            Map.entry("vulcan", "Vulcan"),
            Map.entry("grim", "GrimAC"),
            Map.entry("matrix", "Matrix"),
            Map.entry("spartan", "Spartan"),
            Map.entry("themis", "Themis"),
            Map.entry("intave", "Intave"),
            Map.entry("polar", "Polar"),
            Map.entry("verus", "Verus"),
            Map.entry("aac", "AAC"),
            Map.entry("ncp", "NoCheatPlus"),
            Map.entry("karhu", "Karhu"),
            Map.entry("negativity", "Negativity"),
            Map.entry("sentinel", "Sentinel"),
            Map.entry("reflex", "Reflex"),
            Map.entry("horizon", "Horizon"),
            Map.entry("watchdog", "Watchdog"),
            Map.entry("anticheat", "Generic anti-cheat"),
            Map.entry("vv", "ViaVersion (protocol translation)"));

    private final BoolSetting printOnEnable = add(new BoolSetting("Print On Enable", true));
    private final BoolSetting dumpToFile = add(new BoolSetting("Dump To File", true));
    private final BoolSetting activeProbe = add(new BoolSetting("Active Probe", true));
    private final NumberSetting probeDelay = add(new NumberSetting("Probe Delay", 600, 200, 5000, 50));
    private final BoolSetting behavioralProbe = add(new BoolSetting("Behavioral Probe", false));

    private final Map<String, Integer> channels = new TreeMap<>();
    private final Set<String> kicks = new LinkedHashSet<>();
    private final List<String> lastCommands = new ArrayList<>();
    private boolean printed;

    private enum Stage { IDLE, WAIT_CONTROL, WAIT_CANDIDATE, DONE }

    private final List<String> captured = new ArrayList<>();
    private final Map<String, String> activeReplies = new LinkedHashMap<>();
    private Stage stage = Stage.IDLE;
    private ClientPlayNetworkHandler session;
    private long sessionSince;
    private long deadline;
    private String controlCommand = "";
    private String controlReply = "";
    private int candidateIndex;
    private boolean commandDone;

    private enum Behavior {
        AIMDUPL, AIMMODULO, INVALIDPITCH, TINYFLY, TIMER, POST;

        String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private enum BehaviorStage { IDLE, RUNNING, GAP, DONE }

    private record BehaviorResult(String probe, String reaction, long at) {
    }

    private final List<BehaviorResult> behaviorResults = new ArrayList<>();
    private BehaviorStage behaviorStage = BehaviorStage.IDLE;
    private int behaviorIndex;
    private int behaviorPhase;
    private long behaviorStepAt;
    private long behaviorDeadline;
    private long behaviorGapUntil;
    private boolean behaviorSetback;
    private long behaviorSetbackAt;
    private boolean behaviorDone;
    private boolean behaviorKicked;
    private String behaviorKickReason = "";
    /** Last probe that actually sent packets; a kick in its window is attributed to it. */
    private String lastBehaviorProbe = "";

    public ServerProbe() {
        super("ServerProbe", "Определяет античит сервера: каналы, команды, причины киков",
                Category.MISC);
        // Passive capture for the active check: only system chat (not action bar),
        // only while a probe window is open.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || (stage != Stage.WAIT_CONTROL && stage != Stage.WAIT_CANDIDATE)) {
                return;
            }
            String text = message.getString();
            if (text != null && !text.startsWith("[ServerProbe]")) {
                captured.add(text);
            }
        });
    }

    @Override
    public void onDisable() {
        printed = false;
        resetActiveProbe();
    }

    @Override
    public void onEnable() {
        printed = false;
        channels.clear();
        kicks.clear();
        resetActiveProbe();
    }

    @Override
    public void onPacket(PacketEvent event) {
        if (event.outgoing) {
            return;
        }
        if (event.packet instanceof PlayerPositionLookS2CPacket) {
            if (behaviorStage == BehaviorStage.RUNNING) {
                behaviorSetback = true;
                if (behaviorSetbackAt == 0L) {
                    behaviorSetbackAt = System.currentTimeMillis();
                }
            }
            return;
        }
        if (event.packet instanceof DisconnectS2CPacket disconnect) {
            String reason = disconnect.reason() == null ? "?" : disconnect.reason().getString();
            if (kicks.add(reason)) {
                VantuzClient.LOGGER.info("[probe] kick reason: {}", reason);
            }
            if (behaviorStage == BehaviorStage.RUNNING || behaviorStage == BehaviorStage.GAP) {
                onBehaviorKick(reason);
            }
            dump("kick");
            return;
        }
        if (!(event.packet instanceof CustomPayloadS2CPacket packet)) {
            return;
        }
        CustomPayload payload = packet.payload();
        if (payload == null) {
            return;
        }
        Identifier id = payload.getId().id();
        if (id != null) {
            channels.merge(id.toString(), 1, Integer::sum);
        }
    }

    @Override
    public void onTick() {
        if (mc.player == null) {
            return;
        }
        if (!printed && printOnEnable.get()) {
            printed = true;
            print();
        }
        tickActiveProbe();
    }

    private void tickActiveProbe() {
        if (mc.player == null || mc.getNetworkHandler() == null) {
            resetActiveProbe();
            return;
        }
        boolean commandOn = activeProbe.get();
        boolean behaviorOn = behavioralProbe.get();
        if (!commandOn && !behaviorOn) {
            resetActiveProbe();
            return;
        }
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        long now = System.currentTimeMillis();
        if (handler != session) {
            clearActiveState();
            session = handler;
            sessionSince = now;
            return;
        }
        // A local world has no anti-cheat to discover and would only get chat noise.
        if (mc.isInSingleplayer() || now - sessionSince < JOIN_DELAY_MS) {
            return;
        }
        if (commandOn) {
            if (!commandDone) {
                tickCommandProbe(now);
            }
        } else if (!commandDone) {
            // Active Probe is off: the behavioral probe must be able to run alone.
            clearCommandState();
            commandDone = true;
        }
        if (behaviorOn) {
            if (commandDone && !behaviorDone) {
                tickBehaviorProbe(now);
            }
        } else if (behaviorStage != BehaviorStage.IDLE && behaviorStage != BehaviorStage.DONE) {
            clearBehaviorState();
        }
    }

    private void tickCommandProbe(long now) {
        long delay = Math.max(200L, (long) (double) probeDelay.get());
        switch (stage) {
            case IDLE -> {
                controlCommand = "vantuzprobe" + ThreadLocalRandom.current().nextInt(1000, 10000);
                captured.clear();
                if (!sendCommand(controlCommand)) {
                    return;
                }
                deadline = now + delay;
                stage = Stage.WAIT_CONTROL;
            }
            case WAIT_CONTROL -> {
                if (now < deadline) {
                    return;
                }
                controlReply = String.join("\n", captured);
                captured.clear();
                if (CommandProbe.normalize(controlReply).isEmpty()) {
                    finishCommandProbe(false);
                    return;
                }
                candidateIndex = 0;
                sendCommand(CommandProbe.CANDIDATES.get(candidateIndex));
                deadline = now + delay;
                stage = Stage.WAIT_CANDIDATE;
            }
            case WAIT_CANDIDATE -> {
                if (now < deadline) {
                    return;
                }
                String command = CommandProbe.CANDIDATES.get(candidateIndex);
                activeReplies.put(command, String.join("\n", captured));
                captured.clear();
                candidateIndex++;
                if (candidateIndex >= CommandProbe.CANDIDATES.size()) {
                    finishCommandProbe(true);
                    return;
                }
                sendCommand(CommandProbe.CANDIDATES.get(candidateIndex));
                deadline = now + delay;
            }
            default -> {
            }
        }
    }

    private boolean sendCommand(String command) {
        if (mc.player == null || mc.player.networkHandler == null) {
            return false;
        }
        mc.player.networkHandler.sendChatCommand(command);
        return true;
    }

    private void clearCommandState() {
        stage = Stage.IDLE;
        captured.clear();
        activeReplies.clear();
        controlCommand = "";
        controlReply = "";
        candidateIndex = 0;
        commandDone = false;
    }

    private void clearBehaviorState() {
        behaviorStage = BehaviorStage.IDLE;
        behaviorIndex = 0;
        behaviorPhase = 0;
        behaviorStepAt = 0L;
        behaviorDeadline = 0L;
        behaviorGapUntil = 0L;
        behaviorSetback = false;
        behaviorSetbackAt = 0L;
        behaviorDone = false;
        behaviorKicked = false;
        behaviorKickReason = "";
        lastBehaviorProbe = "";
        behaviorResults.clear();
    }

    private void clearActiveState() {
        clearCommandState();
        clearBehaviorState();
    }

    private void resetActiveProbe() {
        session = null;
        clearActiveState();
    }

    private void finishCommandProbe(boolean controlAnswered) {
        stage = Stage.DONE;
        commandDone = true;
        captured.clear();
        if (controlAnswered) {
            StringBuilder present = new StringBuilder();
            StringBuilder absent = new StringBuilder();
            StringBuilder silent = new StringBuilder();
            for (String command : CommandProbe.CANDIDATES) {
                String reply = activeReplies.getOrDefault(command, "");
                switch (CommandProbe.classify(controlReply, controlCommand, reply, command)) {
                    case PRESENT -> appendItem(present, mapLabel(command) + " (/" + command + ")");
                    case ABSENT -> appendItem(absent, command);
                    case UNKNOWN -> appendItem(silent, command);
                }
            }
            chat("[ServerProbe] Active probe: найден(ы) " + orNone(present)
                    + "; не найдено (или сервер не различает): " + orNone(absent)
                    + "; нет ответа: " + orNone(silent));
        } else {
            chat("[ServerProbe] Active probe: контрольная команда не получила ответа — "
                    + "активный пробник неработоспособен (сервер не отвечает на команды)");
        }
        chat("[ServerProbe] control /" + controlCommand + " → "
                + (CommandProbe.normalize(controlReply).isEmpty()
                ? "(нет ответа)" : "«" + CommandProbe.clip(controlReply, REPLY_CLIP) + "»"));
        dumpActive();
    }

    private void tickBehaviorProbe(long now) {
        if (behaviorStage == BehaviorStage.IDLE) {
            behaviorStage = BehaviorStage.GAP;
            behaviorGapUntil = now;
        }
        if (behaviorStage == BehaviorStage.GAP) {
            if (now < behaviorGapUntil) {
                return;
            }
            startBehaviorProbe(now);
            return;
        }
        if (behaviorStage == BehaviorStage.RUNNING) {
            tickRunningBehavior(now);
        }
    }

    private void startBehaviorProbe(long now) {
        Behavior behavior = Behavior.values()[behaviorIndex];
        behaviorSetback = false;
        behaviorSetbackAt = 0L;
        behaviorPhase = 0;
        behaviorStepAt = now;
        behaviorDeadline = now + BEHAVIOR_WINDOW_MS;
        if (behavior == Behavior.POST) {
            LivingEntity target = findBehaviorTarget();
            if (target == null) {
                recordBehavior(behavior, "нет цели", now);
                advanceBehavior(now);
                return;
            }
            sendPost(target);
            lastBehaviorProbe = behavior.label();
            behaviorPhase = 1;
            behaviorStage = BehaviorStage.RUNNING;
            return;
        }
        lastBehaviorProbe = behavior.label();
        behaviorStage = BehaviorStage.RUNNING;
        tickRunningBehavior(now);
    }

    private void tickRunningBehavior(long now) {
        if (now >= behaviorDeadline) {
            Behavior behavior = Behavior.values()[behaviorIndex];
            recordBehavior(behavior, behaviorSetback ? "сетбек" : "нет реакции",
                    behaviorSetback ? behaviorSetbackAt : now);
            advanceBehavior(now);
            return;
        }
        if (mc.player == null) {
            return;
        }
        Behavior behavior = Behavior.values()[behaviorIndex];
        boolean restore = now - behaviorStepAt >= BEHAVIOR_RESTORE_MS;
        switch (behavior) {
            case AIMDUPL -> {
                if (behaviorPhase == 0) {
                    sendLook(mc.player.getYaw(), mc.player.getPitch());
                    behaviorPhase = 1;
                } else if (behaviorPhase == 1) {
                    sendLook(mc.player.getYaw(), mc.player.getPitch());
                    behaviorPhase = 2;
                }
            }
            case AIMMODULO -> {
                if (behaviorPhase == 0) {
                    sendLook(mc.player.getYaw() + 17.3f, mc.player.getPitch());
                    behaviorPhase = 1;
                    behaviorStepAt = now;
                } else if (behaviorPhase == 1 && restore) {
                    sendLook(mc.player.getYaw(), mc.player.getPitch());
                    behaviorPhase = 2;
                }
            }
            case INVALIDPITCH -> {
                if (behaviorPhase == 0) {
                    sendLook(mc.player.getYaw(), 100.0f);
                    behaviorPhase = 1;
                    behaviorStepAt = now;
                } else if (behaviorPhase == 1 && restore) {
                    sendLook(mc.player.getYaw(), mc.player.getPitch());
                    behaviorPhase = 2;
                }
            }
            case TINYFLY -> {
                if (behaviorPhase == 0) {
                    sendPosition(mc.player.getX(), mc.player.getY() + 0.15, mc.player.getZ(), false);
                    behaviorPhase = 1;
                    behaviorStepAt = now;
                } else if (behaviorPhase == 1 && restore) {
                    sendPosition(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                            mc.player.isOnGround());
                    behaviorPhase = 2;
                }
            }
            case TIMER -> {
                if (behaviorPhase == 0) {
                    sendFull();
                    sendFull();
                    behaviorPhase = 1;
                }
            }
            case POST -> {
                // Both packets went out together when the probe started; only observe.
            }
        }
    }

    private void advanceBehavior(long now) {
        behaviorIndex++;
        behaviorPhase = 0;
        if (behaviorIndex >= Behavior.values().length) {
            finishBehaviorProbe();
            return;
        }
        behaviorStage = BehaviorStage.GAP;
        behaviorGapUntil = now + BEHAVIOR_GAP_MS;
    }

    private void onBehaviorKick(String reason) {
        long now = System.currentTimeMillis();
        behaviorKicked = true;
        behaviorKickReason = reason == null ? "?" : reason;
        if (behaviorStage == BehaviorStage.RUNNING) {
            recordBehavior(Behavior.values()[behaviorIndex], "кик", now);
        }
        finishBehaviorProbe();
    }

    private void finishBehaviorProbe() {
        behaviorStage = BehaviorStage.DONE;
        behaviorDone = true;
        StringBuilder line = new StringBuilder("[ServerProbe] Behavior probe: ");
        for (int i = 0; i < behaviorResults.size(); i++) {
            if (i > 0) {
                line.append("; ");
            }
            BehaviorResult result = behaviorResults.get(i);
            line.append(result.probe()).append(" → ").append(result.reaction());
        }
        chat(line.toString());
        if (behaviorKicked) {
            chat("[ServerProbe] Behavior probe: кик после "
                    + (lastBehaviorProbe.isEmpty() ? "?" : lastBehaviorProbe)
                    + "; причина: «" + CommandProbe.clip(behaviorKickReason, 200) + "»");
        }
        dumpBehavior();
    }

    private void recordBehavior(Behavior behavior, String reaction, long at) {
        behaviorResults.add(new BehaviorResult(behavior.label(), reaction, at));
    }

    private LivingEntity findBehaviorTarget() {
        if (mc.player == null || mc.world == null) {
            return null;
        }
        LivingEntity best = null;
        double bestSquared = BEHAVIOR_TARGET_RANGE * BEHAVIOR_TARGET_RANGE;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player
                    || entity instanceof PlayerEntity || !living.isAlive()) {
                continue;
            }
            double squared = mc.player.squaredDistanceTo(living);
            if (squared <= bestSquared) {
                bestSquared = squared;
                best = living;
            }
        }
        return best;
    }

    private void sendLook(float yaw, float pitch) {
        if (mc.player == null || mc.player.networkHandler == null) {
            return;
        }
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, mc.player.isOnGround(), mc.player.horizontalCollision));
    }

    private void sendPosition(double x, double y, double z, boolean onGround) {
        if (mc.player == null || mc.player.networkHandler == null) {
            return;
        }
        mc.player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                x, y, z, onGround, mc.player.horizontalCollision));
    }

    private void sendFull() {
        ClientPlayerEntity player = mc.player;
        if (player == null || player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.Full(
                player.getX(), player.getY(), player.getZ(), player.getYaw(), player.getPitch(),
                player.isOnGround(), player.horizontalCollision));
    }

    private void sendPost(LivingEntity target) {
        ClientPlayerEntity player = mc.player;
        if (player == null || player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(
                player.getX(), player.getY(), player.getZ(), player.isOnGround(),
                player.horizontalCollision));
        player.networkHandler.sendPacket(PlayerInteractEntityC2SPacket.attack(target, player.isSneaking()));
    }

    /** Appends the behavioral probe results to the same probe.txt. */
    private void dumpBehavior() {
        if (!dumpToFile.get()) {
            return;
        }
        StringBuilder body = new StringBuilder();
        body.append("=== ").append(Instant.now()).append(" (behavior probe)\n");
        if (mc.getCurrentServerEntry() != null) {
            body.append("address: ").append(mc.getCurrentServerEntry().address).append('\n');
        }
        for (BehaviorResult result : behaviorResults) {
            body.append(result.probe()).append(": ").append(result.reaction())
                    .append(" [at ").append(Instant.ofEpochMilli(result.at())).append("]\n");
        }
        if (behaviorKicked) {
            body.append("kick: after ").append(lastBehaviorProbe.isEmpty() ? "?" : lastBehaviorProbe)
                    .append("; reason: ")
                    .append(CommandProbe.clip(behaviorKickReason, KICK_CLIP)).append('\n');
        }
        body.append('\n');
        appendToProbeFile(body);
    }

    private static void appendItem(StringBuilder builder, String item) {
        if (builder.length() > 0) {
            builder.append(", ");
        }
        builder.append(item);
    }

    private static String orNone(StringBuilder builder) {
        return builder.length() == 0 ? "нет" : builder.toString();
    }

    private static String mapLabel(String command) {
        String known = KNOWN.get(command);
        if (known != null) {
            return known;
        }
        return command.isEmpty() ? command
                : Character.toUpperCase(command.charAt(0)) + command.substring(1);
    }

    private void chat(String line) {
        if (mc.inGameHud != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal(line));
        }
    }

    /** Appends the raw (clipped) active-probe replies to the same probe.txt. */
    private void dumpActive() {
        if (!dumpToFile.get()) {
            return;
        }
        StringBuilder body = new StringBuilder();
        body.append("=== ").append(Instant.now()).append(" (active probe)\n");
        if (mc.getCurrentServerEntry() != null) {
            body.append("address: ").append(mc.getCurrentServerEntry().address).append('\n');
        }
        body.append("control: /").append(controlCommand).append('\n');
        body.append("control reply: ").append(replyOrNone(controlReply)).append('\n');
        boolean controlAnswered = !CommandProbe.normalize(controlReply).isEmpty();
        if (!controlAnswered) {
            body.append("result: контрольная команда не получила ответа — "
                    + "активный пробник неработоспособен\n");
        } else {
            for (String command : CommandProbe.CANDIDATES) {
                String reply = activeReplies.getOrDefault(command, "");
                body.append("active ")
                        .append(CommandProbe.classify(controlReply, controlCommand, reply, command).name())
                        .append(" /").append(command).append(": ")
                        .append(replyOrNone(reply)).append('\n');
            }
        }
        body.append('\n');
        appendToProbeFile(body);
    }

    private static String replyOrNone(String reply) {
        String text = CommandProbe.clip(reply, REPLY_CLIP);
        return text.isEmpty() ? "(нет ответа)" : text;
    }

    /** Chat summary; the full dump goes to the file. */
    public void print() {
        if (mc.inGameHud == null) {
            return;
        }
        lastCommands.clear();
        if (mc.getNetworkHandler() != null) {
            try {
                for (CommandNode<ClientCommandSource> node
                        : mc.getNetworkHandler().getCommandDispatcher().getRoot().getChildren()) {
                    lastCommands.add(node.getName());
                }
            } catch (RuntimeException ignored) {
                // No command tree available.
            }
        }
        String guess = guess();
        StringBuilder head = new StringBuilder("[ServerProbe] ");
        if (mc.getCurrentServerEntry() != null) {
            head.append(mc.getCurrentServerEntry().address).append(" · ");
        }
        String brand = brand();
        if (brand != null && !brand.isEmpty()) {
            head.append(brand).append(" · ");
        }
        head.append(channels.size()).append(" каналов · ")
                .append(lastCommands.size()).append(" команд");
        if (guess != null) {
            head.append(" · похоже на ").append(guess);
        }
        mc.inGameHud.getChatHud().addMessage(Text.literal(head.toString()));
        for (String channel : channels.keySet()) {
            mc.inGameHud.getChatHud().addMessage(Text.literal("  ch " + channel));
        }
        if (!kicks.isEmpty()) {
            mc.inGameHud.getChatHud().addMessage(Text.literal(
                    "  киков записано: " + kicks.size()));
        }
        Path file = dump("print");
        if (file != null) {
            mc.inGameHud.getChatHud().addMessage(Text.literal(
                    "[ServerProbe] полный дамп: " + file));
        }
    }

    /** Writes brand, channels, commands and kick reasons; returns the path. */
    public Path dump(String why) {
        if (!dumpToFile.get()) {
            return null;
        }
        StringBuilder body = new StringBuilder();
        body.append("=== ").append(Instant.now()).append(" (").append(why).append(")\n");
        if (mc.getCurrentServerEntry() != null) {
            body.append("address: ").append(mc.getCurrentServerEntry().address).append('\n');
        }
        body.append("brand: ").append(brand()).append('\n');
        body.append("guess: ").append(guess()).append('\n');
        body.append("channels (").append(channels.size()).append("):\n");
        for (Map.Entry<String, Integer> entry : channels.entrySet()) {
            body.append("  ").append(entry.getKey()).append(" x").append(entry.getValue()).append('\n');
        }
        body.append("commands (").append(lastCommands.size()).append("):\n");
        for (String command : lastCommands) {
            body.append("  /").append(command).append('\n');
        }
        body.append("kick reasons:\n");
        for (String kick : kicks) {
            body.append("  ").append(kick).append('\n');
        }
        body.append('\n');
        return appendToProbeFile(body);
    }

    private static Path appendToProbeFile(StringBuilder body) {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("config/vantuz");
        Path file = dir.resolve("probe.txt");
        try {
            Files.createDirectories(dir);
            Files.writeString(file, body.toString(), StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
            return file;
        } catch (IOException exception) {
            VantuzClient.LOGGER.warn("ServerProbe dump failed", exception);
            return null;
        }
    }

    private String brand() {
        if (mc.getNetworkHandler() == null) {
            return null;
        }
        try {
            return mc.getNetworkHandler().getBrand();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Best guess from channels first, then from command names, then from kick text. */
    public String guess() {
        for (String channel : channels.keySet()) {
            String hit = mapName(channel.toLowerCase(Locale.ROOT));
            if (hit != null) {
                return hit;
            }
        }
        for (String command : lastCommands) {
            String hit = mapName(command.toLowerCase(Locale.ROOT));
            if (hit != null) {
                return hit;
            }
        }
        for (String kick : kicks) {
            String lower = kick.toLowerCase(Locale.ROOT);
            String hit = mapName(lower);
            if (hit != null) {
                return hit;
            }
            if (lower.contains("anticheatkick")) {
                return "собственный античит ядра (AnticheatKick)";
            }
        }
        return null;
    }

    private static String mapName(String text) {
        for (Map.Entry<String, String> known : KNOWN.entrySet()) {
            String key = known.getKey();
            if (key.length() < 3) {
                continue;
            }
            if (text.contains(key)) {
                return known.getValue();
            }
        }
        return null;
    }

    public int channelCount() {
        return channels.size();
    }
}
