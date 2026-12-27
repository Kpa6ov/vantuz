package com.he.vantuz.module.combat;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.multi.MultiSessionManager;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.VisibilityConfigurable;

import java.util.List;

/**
 * Entity Bounds style hitbox expansion plus ESP, ported to Vantuz settings.
 *
 * <ul>
 *   <li>Expand feeds {@code Entity.getTargetingMargin} (and the drawn boxes); it is
 *       limited by Range and the target filters.</li>
 *   <li>Attack Margin feeds {@code AttackRangeComponent.hitboxMargin()}, which is what
 *       vanilla's {@code isWithinRange} adds to the weapon's max range. That component
 *       is shared, so this margin is global and not limited by Range or Players/Mobs.</li>
 *   <li>ESP is independent of Render and Only With Weapon, exactly like the original mod.</li>
 * </ul>
 */
public class Hitboxes extends Module {
    public static Hitboxes INSTANCE;

    private final NumberSetting expand = add(new NumberSetting("Expand", 0.3, 0.0, 1.5, 0.05));
    private final NumberSetting attackMargin = add(new NumberSetting("Attack Margin", 0.5, 0.0, 1.0, 0.05));
    private final NumberSetting range = add(new NumberSetting("Range", 32, 0, 128, 4));
    private final BoolSetting players = add(new BoolSetting("Players", true));
    private final BoolSetting mobs = add(new BoolSetting("Mobs", false));
    private final BoolSetting onlyWithWeapon = add(new BoolSetting("Only With Weapon", false));
    private final BoolSetting invisible = add(new BoolSetting("Invisible", true));
    private final BoolSetting render = add(new BoolSetting("Render", true));
    private final BoolSetting originalBox = add(new BoolSetting("Original Box", true));
    private final ColorSetting boxColor = add(new ColorSetting("Box Color", 0xFFFF3355));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.5, 0.5, 5.0, 0.1));
    private final BoolSetting esp = add(new BoolSetting("ESP", true));
    private final BoolSetting espPlayersOnly = add(new BoolSetting("ESP Players Only", true));
    private final BoolSetting espInvisible = add(new BoolSetting("ESP Invisible", true));
    private final BoolSetting espThroughWalls = add(new BoolSetting("ESP Through Walls", true));
    private final NumberSetting espFill = add(new NumberSetting("ESP Fill", 25, 0, 100, 5));
    private final ColorSetting espColor = add(new ColorSetting("ESP Color", 0xFF33AAFF));
    private final ColorSetting espInvisibleColor = add(new ColorSetting("ESP Invisible Color", 0xFFFF33FF));

    public Hitboxes() {
        super("Hitboxes", "Enlarges entity hitboxes, attack range margin and ESP", Category.COMBAT);
        INSTANCE = this;
    }

    // ---------------------------------------------------------------- pure rules
    // Kept free of client state so HitboxesCheck can exercise them in an isolated JVM.

    /** Bounds/Expand target type from the existing Players/Mobs switches. */
    public static boolean isTargetType(boolean isPlayer, boolean isMob, boolean players, boolean mobs) {
        return isPlayer ? players : isMob && mobs;
    }

    /** Range gate. Zero (or less) means no distance limit, as in Entity Bounds. */
    public static boolean withinRange(double distanceSquared, double range) {
        return range <= 0.0 || distanceSquared <= range * range;
    }

    /** Common gate for bounds drawing and Expand (invisible toggle, weapon, range, filters). */
    public static boolean targetApplies(boolean enabled, boolean playerAlive, boolean spectator,
                                        boolean isPlayer, boolean isMob, boolean players, boolean mobs,
                                        boolean isInvisible, boolean invisibleAllowed,
                                        boolean onlyWithWeapon, boolean holdingWeapon,
                                        double distanceSquared, double range) {
        if (!enabled || !playerAlive || spectator) {
            return false;
        }
        if (!isTargetType(isPlayer, isMob, players, mobs)) {
            return false;
        }
        if (isInvisible && !invisibleAllowed) {
            return false;
        }
        if (onlyWithWeapon && !holdingWeapon) {
            return false;
        }
        return withinRange(distanceSquared, range);
    }

    /** Expand (targeting margin) additionally requires a positive value. */
    public static boolean expandApplies(boolean enabled, boolean playerAlive, boolean spectator,
                                        boolean isPlayer, boolean isMob, boolean players, boolean mobs,
                                        boolean isInvisible, boolean invisibleAllowed,
                                        boolean onlyWithWeapon, boolean holdingWeapon,
                                        double distanceSquared, double range, double expand) {
        return expand > 0.0 && targetApplies(enabled, playerAlive, spectator, isPlayer, isMob,
                players, mobs, isInvisible, invisibleAllowed, onlyWithWeapon, holdingWeapon,
                distanceSquared, range);
    }

    /**
     * AttackRangeComponent is shared by every user of the component and has no target
     * entity, so only player state, Only With Weapon and the value itself can gate it.
     */
    public static boolean attackMarginApplies(boolean enabled, boolean playerAlive, boolean spectator,
                                              boolean onlyWithWeapon, boolean holdingWeapon, double margin) {
        if (!enabled || !playerAlive || spectator || margin <= 0.0) {
            return false;
        }
        return !onlyWithWeapon || holdingWeapon;
    }

    /** ESP gate; deliberately independent of Only With Weapon and of the bounds filters. */
    public static boolean espApplies(boolean enabled, boolean espEnabled, boolean playersOnly,
                                     boolean isPlayer, boolean isInvisible, boolean invisibleAllowed,
                                     double distanceSquared, double range) {
        if (!enabled || !espEnabled) {
            return false;
        }
        if (playersOnly && !isPlayer) {
            return false;
        }
        if (isInvisible && !invisibleAllowed) {
            return false;
        }
        return withinRange(distanceSquared, range);
    }

    // ---------------------------------------------------------------- live rules

    /** Extra margin for the client-side target raycast (Entity.getTargetingMargin). */
    public float marginFor(Entity entity) {
        if (MultiSessionManager.isBackground() || mc.player == null || entity == null
                || entity == mc.player || entity == mc.getCameraEntity()) {
            return 0.0f;
        }
        double extra = expand.get();
        return expandApplies(isEnabled(), mc.player.isAlive(), mc.player.isSpectator(),
                entity instanceof PlayerEntity, entity instanceof MobEntity, players.get(), mobs.get(),
                entity.isInvisible(), invisible.get(), onlyWithWeapon.get(), holdingWeapon(),
                mc.player.squaredDistanceTo(entity), range.get(), extra) ? (float) extra : 0.0f;
    }

    /**
     * Extra margin for AttackRangeComponent.hitboxMargin(). Vanilla isWithinRange adds
     * this value to the weapon's effective max range and subtracts it from the min range.
     */
    public float attackMargin() {
        if (MultiSessionManager.isBackground() || mc.player == null) {
            return 0.0f;
        }
        double extra = attackMargin.get();
        return attackMarginApplies(isEnabled(), mc.player.isAlive(), mc.player.isSpectator(),
                onlyWithWeapon.get(), holdingWeapon(), extra) ? (float) extra : 0.0f;
    }

    private boolean holdingWeapon() {
        return mc.player != null && mc.player.getMainHandStack().contains(DataComponentTypes.ATTACK_RANGE);
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void onRender(WorldRenderContext context) {
        if (!isEnabled() || MultiSessionManager.isBackground() || mc.player == null || mc.world == null) {
            return;
        }
        boolean alive = mc.player.isAlive();
        boolean spectator = mc.player.isSpectator();
        boolean drawBounds = render.get() && alive && !spectator;
        boolean drawEsp = esp.get() && alive && !spectator;
        if (!drawBounds && !drawEsp) {
            return;
        }

        float tickProgress = mc.getRenderTickCounter().getTickProgress(false);
        double limit = range.get();
        // Range 0 means unlimited; 256 covers every entity the client normally tracks.
        Box search = mc.player.getBoundingBox().expand(limit <= 0.0 ? 256.0 : limit);
        Entity cameraEntity = mc.getCameraEntity();
        List<Entity> entities = mc.world.getOtherEntities(mc.player, search,
                candidate -> candidate != cameraEntity && !candidate.isRemoved());
        if (entities.isEmpty()) {
            return;
        }

        double expandBy = expand.get();
        float width = lineWidth.get().floatValue();
        boolean weaponHeld = holdingWeapon();

        try (GizmoDrawing.CollectorScope scope = context.worldRenderer().startDrawingGizmos()) {
            for (Entity entity : entities) {
                double distanceSquared = mc.player.squaredDistanceTo(entity);
                boolean isPlayer = entity instanceof PlayerEntity;
                boolean isMob = entity instanceof MobEntity;

                Vec3d lerped = entity.getLerpedPos(tickProgress);
                Box box = entity.getBoundingBox().offset(lerped.subtract(entity.getEntityPos()));

                if (drawEsp && espApplies(isEnabled(), esp.get(), espPlayersOnly.get(), isPlayer,
                        entity.isInvisible(), espInvisible.get(), distanceSquared, limit)) {
                    int base = entity.isInvisible() ? espInvisibleColor.get() : espColor.get();
                    float fillPercent = espFill.get().floatValue();
                    DrawStyle style;
                    if (fillPercent <= 0.0f) {
                        // Zero opacity is outline only; no invisible fill geometry is submitted.
                        style = DrawStyle.stroked(base, width);
                    } else {
                        int alpha = (int) Math.round(Math.max(0.0f, Math.min(1.0f, fillPercent / 100.0f)) * 255.0f);
                        style = DrawStyle.filledAndStroked(base, width, (alpha << 24) | (base & 0x00FFFFFF));
                    }
                    VisibilityConfigurable vis = GizmoDrawing.box(box, style);
                    if (espThroughWalls.get()) {
                        vis.ignoreOcclusion();
                    }
                }

                if (drawBounds && targetApplies(isEnabled(), alive, spectator, isPlayer, isMob,
                        players.get(), mobs.get(), entity.isInvisible(), invisible.get(),
                        onlyWithWeapon.get(), weaponHeld, distanceSquared, limit)) {
                    if (expandBy > 0.0) {
                        if (originalBox.get()) {
                            GizmoDrawing.box(box, DrawStyle.stroked(0x66FFFFFF, 1.0f));
                        }
                        GizmoDrawing.box(box.expand(expandBy), DrawStyle.stroked(boxColor.get(), width));
                    } else {
                        // Without expansion the two boxes would coincide; draw one.
                        GizmoDrawing.box(box, DrawStyle.stroked(boxColor.get(), width));
                    }
                }
            }
        }
    }
}
