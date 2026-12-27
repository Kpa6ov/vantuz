package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.util.EspStyle;
import com.he.vantuz.util.Friends;
import com.he.vantuz.util.Projection;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3x2fStack;

public class Tracers extends Module {
    private final NumberSetting range = add(new NumberSetting("Range", 96, 0, 256, 4));
    private final NumberSetting radius = add(new NumberSetting("Radius", 60, 24, 160, 4));
    private final ColorSetting color = add(new ColorSetting("Color", 0xFFFF5555));
    private final BoolSetting onlyOffscreen = add(new BoolSetting("Only Offscreen", false));
    private final BoolSetting invisible = add(new BoolSetting("Invisible", true));
    private final ColorSetting invisibleColor = add(new ColorSetting("Invisible Color", 0xFFFF33FF));
    private final ColorSetting friendColor = add(new ColorSetting("Friend Color", 0xFF33FFFF));
    private final NumberSetting size = add(new NumberSetting("Size", 1.0, 0.5, 3.0, 0.1));

    public Tracers() {
        super("Tracers", "Arrows around the crosshair point at players", Category.RENDER);
    }

    /**
     * Pure: Invisible Color wins over Friend Color, then the regular Color.
     * Only Enemies is a PlayerESP setting; Tracers always shows friends separately.
     */
    public static int arrowColor(boolean hidden, boolean friend, int color, int invisibleColor, int friendColor) {
        if (hidden) {
            return invisibleColor;
        }
        if (friend) {
            return friendColor;
        }
        return color;
    }

    /** Pure: gates for one HUD arrow (module on, invisible toggle, Only Offscreen, Range). */
    public static boolean drawsArrow(boolean enabled, boolean hidden, boolean showInvisible,
                                     boolean onlyOffscreen, boolean onScreen,
                                     double distanceSquared, double range) {
        if (!enabled) {
            return false;
        }
        if (hidden && !showInvisible) {
            return false;
        }
        if (onlyOffscreen && onScreen) {
            return false;
        }
        return EspStyle.withinRange(distanceSquared, range);
    }

    /** Same invisibility test PlayerESP uses for its ItemPanel. */
    private boolean isHidden(AbstractClientPlayerEntity player) {
        return player.isInvisible() || player.isInvisibleTo(mc.player);
    }

    public void renderHud(DrawContext context) {
        if (mc.player == null || mc.world == null || mc.gameRenderer == null) {
            return;
        }
        float delta = mc.getRenderTickCounter().getTickProgress(false);
        Vec3d cameraPos = mc.gameRenderer.getCamera().getCameraPos();
        float cameraYaw = mc.gameRenderer.getCamera().getYaw();
        float cameraPitch = mc.gameRenderer.getCamera().getPitch();
        int scaledWidth = mc.getWindow().getScaledWidth();
        int scaledHeight = mc.getWindow().getScaledHeight();
        int centerX = scaledWidth / 2;
        int centerY = scaledHeight / 2;
        double circle = Math.min(radius.get(), Math.min(scaledWidth, scaledHeight) / 2.0 - 12.0);
        float arrowScale = size.get().floatValue();

        for (AbstractClientPlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) {
                continue;
            }
            boolean hidden = isHidden(player);
            double distanceSquared = mc.player.squaredDistanceTo(player);
            Vec3d target = player.getLerpedPos(delta).add(0, player.getHeight() / 2.0, 0);

            boolean onScreen = false;
            if (onlyOffscreen.get() && EspStyle.withinRange(distanceSquared, range.get())
                    && !(hidden && !invisible.get())) {
                // Projection.project returns GUI pixels and null behind the camera or outside
                // the +-1.1 clip window; the extra screen check removes that 10 % margin.
                float[] projected = Projection.project(target);
                onScreen = projected != null
                        && projected[0] >= 0.0f && projected[0] <= scaledWidth
                        && projected[1] >= 0.0f && projected[1] <= scaledHeight;
            }
            if (!drawsArrow(isEnabled(), hidden, invisible.get(), onlyOffscreen.get(), onScreen,
                    distanceSquared, range.get())) {
                continue;
            }

            Vec3d direction = target.subtract(cameraPos);
            if (direction.lengthSquared() < 0.25) {
                continue;
            }

            double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
            float targetYaw = (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90.0f;
            float targetPitch = (float) -Math.toDegrees(Math.atan2(direction.y, horizontal));
            double screenX = Math.sin(Math.toRadians(MathHelper.wrapDegrees(targetYaw - cameraYaw)));
            double screenY = Math.sin(Math.toRadians(MathHelper.clamp(targetPitch - cameraPitch, -89.0f, 89.0f)));
            double length = Math.hypot(screenX, screenY);
            if (length < 0.02) {
                continue;
            }

            float x = (float) (centerX + screenX / length * circle);
            float y = (float) (centerY + screenY / length * circle);
            int arrow = arrowColor(hidden, Friends.contains(player.getName().getString()),
                    color.get(), invisibleColor.get(), friendColor.get());
            Matrix3x2fStack matrices = context.getMatrices();
            matrices.pushMatrix();
            matrices.translate(x, y);
            matrices.rotate((float) Math.atan2(screenY, screenX));
            matrices.scale(arrowScale, arrowScale);
            context.drawTextWithShadow(mc.textRenderer, Text.literal(">"), -1, -4, arrow);
            matrices.popMatrix();
        }
    }
}
