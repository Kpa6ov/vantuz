package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.multi.MultiSessionManager;
import com.he.vantuz.setting.NumberSetting;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Detached camera. Only the movement input of the body is suppressed: gravity,
 * knockback and every other vanilla player simulation keep running normally, so
 * the body is not frozen in place. The camera itself is anchored in world space
 * at the point where Freecam was enabled and flies with its own look direction.
 */
public class Freecam extends Module {
    public static Freecam INSTANCE;

    private final NumberSetting speed = add(new NumberSetting("Speed", 1.0, 0.1, 5.0, 0.1));

    private Vec3d offset = Vec3d.ZERO;
    private Vec3d velocity = Vec3d.ZERO;
    private long lastFrame;
    private float viewYaw;
    private float viewPitch;

    private boolean anchored;
    private ClientPlayerEntity anchorPlayer;
    private ClientWorld anchorWorld;
    private Vec3d anchor = Vec3d.ZERO;

    public Freecam() {
        super("Freecam", "Detached camera; only movement input is suspended", Category.RENDER);
        INSTANCE = this;
    }

    public Vec3d getOffset() {
        return offset;
    }

    /** World position of the camera anchor: the player's eye position at enable time. */
    public Vec3d getAnchor() {
        return anchor;
    }

    public float getViewYaw() {
        return viewYaw;
    }

    public float getViewPitch() {
        return viewPitch;
    }

    /** True while the camera belongs to this module in the active session. */
    public boolean isActive() {
        return isEnabled() && !MultiSessionManager.isBackground()
                && mc.player != null && anchored && anchorPlayer == mc.player && anchorWorld == mc.world;
    }

    /** True while the player body must not receive movement/jump/sneak/sprint input. */
    public boolean suppressesPlayerInput() {
        return isEnabled() && !MultiSessionManager.isBackground() && mc.player != null;
    }

    public boolean controlsLook(Entity entity) {
        return isActive() && entity == mc.player && mc.currentScreen == null;
    }

    /** Mouse deltas that vanilla would apply to the body now turn only the camera. */
    public void addLook(double deltaX, double deltaY) {
        viewYaw = MathHelper.wrapDegrees(viewYaw + (float) deltaX * 0.15f);
        viewPitch = MathHelper.clamp(viewPitch + (float) deltaY * 0.15f, -90.0f, 90.0f);
    }

    @Override
    public void onEnable() {
        lastFrame = System.nanoTime();
        anchored = false;
        anchorPlayer = null;
        anchorWorld = null;
        if (mc.player != null) {
            anchor(mc.player);
            Camera camera = mc.gameRenderer == null ? null : mc.gameRenderer.getCamera();
            if (camera != null && camera.isReady()) {
                viewYaw = camera.getYaw();
                viewPitch = camera.getPitch();
            }
        }
    }

    @Override
    public void onTick() {
        if (mc.player == null || MultiSessionManager.isBackground()) {
            return;
        }
        if (!anchored || anchorPlayer != mc.player || anchorWorld != mc.world) {
            anchor(mc.player);
        }
    }

    /** Captures the camera anchor for a new player/world (join, respawn, dimension change). */
    private void anchor(ClientPlayerEntity player) {
        offset = Vec3d.ZERO;
        velocity = Vec3d.ZERO;
        anchorPlayer = player;
        anchorWorld = mc.world;
        anchor = player.getEyePos();
        viewYaw = player.getYaw();
        viewPitch = player.getPitch();
        anchored = true;
    }

    @Override
    public void onFrame() {
        if (mc.player == null || !isEnabled() || MultiSessionManager.isBackground()) {
            return;
        }
        long now = System.nanoTime();
        double delta = Math.min((now - lastFrame) / 1_000_000_000.0, 0.1);
        lastFrame = now;

        Vec3d wish = Vec3d.ZERO;
        if (mc.currentScreen == null) {
            double forward = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
            double strafe = (mc.options.rightKey.isPressed() ? 1 : 0) - (mc.options.leftKey.isPressed() ? 1 : 0);
            double up = (mc.options.jumpKey.isPressed() ? 1 : 0) - (mc.options.sneakKey.isPressed() ? 1 : 0);

            double yaw = Math.toRadians(viewYaw);
            double pitch = Math.toRadians(viewPitch);
            Vec3d look = new Vec3d(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch),
                    Math.cos(yaw) * Math.cos(pitch));
            Vec3d right = new Vec3d(-Math.cos(yaw), 0, -Math.sin(yaw));

            wish = look.multiply(forward).add(right.multiply(strafe)).add(0, up, 0);
            if (wish.lengthSquared() > 1.0) {
                wish = wish.normalize();
            }
            wish = wish.multiply(speed.get() * 8.0);
        }

        velocity = velocity.lerp(wish, 1.0 - Math.exp(-delta * 10.0));
        offset = offset.add(velocity.multiply(delta));
    }

    @Override
    public void onDisable() {
        offset = Vec3d.ZERO;
        velocity = Vec3d.ZERO;
        anchored = false;
        anchorPlayer = null;
        anchorWorld = null;
    }
}
