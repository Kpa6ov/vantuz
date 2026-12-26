package com.he.vantuz.module.extras;

import com.google.gson.JsonElement;
import com.he.vantuz.VantuzClient;
import com.he.vantuz.gui.HudStyle;
import com.he.vantuz.gui.Theme;
import com.he.vantuz.gui.UiFont;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.module.combat.KillAura;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import com.he.vantuz.setting.ModeSetting;
import net.minecraft.util.hit.EntityHitResult;
import org.joml.Matrix3x2fStack;

import java.util.Locale;

/**
 * Target readout in the shared HUD pill style: a single row with a crosshair icon,
 * the name, HP as digits, the distance and the held item, with an animated health line.
 * <p>
 * Colours are read from {@link Theme} at draw time: name is {@code Theme.TEXT}, HP and
 * the icon are {@code Theme.ACCENT}, the distance is {@code Theme.TEXT_DIM}. For a player
 * that {@link Nametags} already labels above the head this panel stays hidden, so the
 * same pill is never drawn twice.
 */
public class TargetHUD extends Module {
    /** Gap between two pieces of content inside the pill. */
    private static final int GAP = 4;
    /** Held item sprite is 16x16; it is scaled to the {@link HudStyle#ICON} px icon slot. */
    private static final int ITEM_SIZE = HudStyle.ICON;
    private static final float ITEM_SCALE = ITEM_SIZE / 16.0f;
    /** Long nicknames are ellipsized so the pill stays compact. */
    private static final int NAME_LIMIT = 120;
    /** Base Y offset from the screen centre, the same as the old panel. */
    public static final int CENTER_OFFSET_Y = 42;
    /** Old default opacity; configs that still carry it are moved to the pill default. */
    private static final int LEGACY_OPACITY = 92;

    public final ModeSetting layout = add(new ModeSetting("TargetHUD Layout", "Detailed", "Minimal", "Detailed", "Dynamic"));
    private final BoolSetting health = add(new BoolSetting("Health", true));
    private final BoolSetting distance = add(new BoolSetting("Distance", true));
    private final BoolSetting heldItem = add(new BoolSetting("Held Item", true));
    private final NumberSetting offsetX = add(new NumberSetting("Offset X", 0, -8192, 8192, 1));
    private final NumberSetting offsetY = add(new NumberSetting("Offset Y", 0, -8192, 8192, 1));
    private final NumberSetting opacity = add(new NumberSetting("Opacity", 54, 20, 100, 1) {
        @Override
        public void fromJson(JsonElement json) {
            super.fromJson(json);
            // The old panel used a 92 % black fill; a saved 92 was never a choice.
            if (get().intValue() == LEGACY_OPACITY) {
                set(54.0);
            }
        }
    });

    /** Bounds of the last drawn frame, used by the HUD editor. */
    private int lastLeft;
    private int lastTop;
    private int lastWidth = HudStyle.ICON * 2 + HudStyle.PADDING * 2;
    private int lastHeight = HudStyle.HEIGHT;

    public TargetHUD() {
        super("TargetHUD", "Цель, здоровье, дистанция и предмет в руке", Category.RENDER);
    }

    public final com.he.vantuz.gui.HudAppearance appearance =
            new com.he.vantuz.gui.HudAppearance(this);

    public int offsetX() {
        return offsetX.get().intValue();
    }

    public int offsetY() {
        return offsetY.get().intValue();
    }

    public void setOffset(int x, int y) {
        offsetX.set((double) Math.max(-8192, Math.min(8192, x)));
        offsetY.set((double) Math.max(-8192, Math.min(8192, y)));
    }

    /** Real width of the last drawn pill, including the held item when shown. */
    public int panelWidth() {
        return Math.max(1, lastWidth);
    }

    /** Measured height of this mode, including the optional details/change row. */
    public int panelHeight() {
        return Math.max(1, lastHeight);
    }

    /** Left edge of the last drawn pill in scaled screen coordinates. */
    public int panelLeft() {
        return lastLeft;
    }

    /** Top edge of the last drawn pill in scaled screen coordinates. */
    public int panelTop() {
        return lastTop;
    }

    public void renderHud(DrawContext context) {
        if (mc.player == null) {
            return;
        }
        LivingEntity target = currentTarget();
        if (target == null || target == mc.player || !target.isAlive() || target.isRemoved()) {
            return;
        }
        // Nametags already draws the same name/HP/distance pill above this player's head.
        // A second plate at the crosshair would be a visible duplicate of the same data,
        // so the target readout defers to the nametag for players it covers. Mobs and
        // players outside the nametag range keep the target pill.
        if (target instanceof AbstractClientPlayerEntity player) {
            Nametags nametags = VantuzClient.MODULES.get(Nametags.class);
            if (nametags != null && nametags.labelsPlayer(player)) {
                return;
            }
        }
        long now = System.nanoTime();
        float fraction = Math.clamp(target.getHealth() / Math.max(1f, target.getMaxHealth()), 0f, 1f);
        if (lastEntity != target.getId() || now - lastTime > 500_000_000L) bar = fraction;
        else bar += (fraction - bar) * (1f - (float)Math.exp(-(now-lastTime) / 95_000_000.0));
        lastTime = now;
        lastEntity = target.getId();
        float hp = target.getHealth() + target.getAbsorptionAmount();
        if (lastTracked.get() == target && now - sampleTime <= 500_000_000L && Float.isFinite(hp) && hp != previousHp) {
            change = hp - previousHp;
            changeUntil = now + 2_000_000_000L;
        } else if (lastTracked.get() != target || now - sampleTime > 500_000_000L) {
            changeUntil = 0;
        }
        previousHp = hp;
        if (lastTracked.get() != target) lastTracked = new java.lang.ref.WeakReference<>(target);
        sampleTime = now;
        String changeLabel = now < changeUntil ? String.format(Locale.ROOT, "%+.1f HP", change) : "";
        drawPill(context, target.getName().getString(),
                String.format(Locale.ROOT, "%.1f HP", hp),
                String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(target)),
                target.getMainHandStack(), changeLabel, bar);
    }

    /** Paint one observation without advancing the live tracker or modifying its interpolation. */
    public boolean renderEditor(DrawContext context) {
        LivingEntity target = currentTarget();
        if (target == null || mc.player == null || target == mc.player || target.getEntityWorld() != mc.world
                || !target.isAlive() || target.isRemoved() || target.isSpectator()) {
            renderPreview(context);
            return false;
        }
        float fraction = Math.clamp(target.getHealth() / Math.max(1f, target.getMaxHealth()), 0f, 1f);
        String changeLabel = lastTracked.get() == target && System.nanoTime() < changeUntil
                ? String.format(Locale.ROOT, "%+.1f HP", change) : "";
        drawPill(context, target.getName().getString(),
                String.format(Locale.ROOT, "%.1f HP", target.getHealth() + target.getAbsorptionAmount()),
                String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(target)),
                target.getMainHandStack(), changeLabel, fraction);
        return true;
    }

    /** Editor preview reads the local player, never creates a target or starts tracking one. */
    public void renderPreview(DrawContext context) {
        var p = mc.player;
        float fraction = p == null ? 0f : Math.clamp(p.getHealth()/Math.max(1f, p.getMaxHealth()), 0f, 1f);
        drawPill(context, p == null ? "Нет игрока" : p.getName().getString(),
                p == null ? "" : String.format(Locale.ROOT, "%.1f HP", p.getHealth()+p.getAbsorptionAmount()),
                "Дистанция —", p == null ? ItemStack.EMPTY : p.getMainHandStack(), "Изменение HP: —", fraction);
    }

    private java.lang.ref.WeakReference<LivingEntity> lastTracked = new java.lang.ref.WeakReference<>(null);
    private float previousHp, change;
    private long sampleTime, changeUntil;

    private float bar;
    private long lastTime;
    private int lastEntity;

    private void drawPill(DrawContext context, String rawName, String healthText,
                          String distanceText, ItemStack heldStack, String changeLabel, float fraction) {
        TextRenderer textRenderer = mc.textRenderer;
        String name = UiFont.HUD.trim(textRenderer, rawName, NAME_LIMIT);
        boolean showHealth = health.get() && !healthText.isEmpty();
        boolean expanded = layout.is("Detailed");
        boolean showDistance = expanded && distance.get() && !distanceText.isEmpty();
        boolean showItem = expanded && heldItem.get() && heldStack != null && !heldStack.isEmpty();

        int nameWidth = UiFont.HUD.width(textRenderer, name);
        int healthWidth = showHealth ? UiFont.HUD.width(textRenderer, healthText) : 0;
        int distanceWidth = showDistance ? UiFont.HUD.width(textRenderer, distanceText) : 0;

        int width = HudStyle.pillWidth(HudStyle.Icon.PLAYER, nameWidth);
        if (showHealth) {
            width += GAP + healthWidth;
        }
        boolean deltaRow = layout.is("Dynamic") && showHealth && !changeLabel.isEmpty();
        boolean second = showDistance || showItem || deltaRow;
        int detailWidth = HudStyle.PADDING * 2 + (showDistance ? distanceWidth + GAP : 0)
                + (showItem ? ITEM_SIZE : 0) + (deltaRow ? UiFont.HUD.width(textRenderer, changeLabel) : 0);
        width = Math.max(width, detailWidth);
        int height = HudStyle.HEIGHT * (second ? 2 : 1);

        lastWidth = Math.round(width * appearance.scale());
        lastHeight = Math.round(height * appearance.scale());
        int left = appearance.screenX(mc.getWindow().getScaledWidth(), lastWidth, offsetX());
        int top = appearance.screenY(mc.getWindow().getScaledHeight(), lastHeight, offsetY());
        lastLeft = left;
        lastTop = top;


        appearance.pushScale(context, left, top);
        appearance.draw(context, left, top, width, height);
        if (showHealth) {
            int y = top + HudStyle.HEIGHT - 2;
            context.fill(left + 4, y, left + width - 4, y + 1, Theme.alpha(Theme.TEXT, 32));
            context.fill(left + 4, y, left + 4 + Math.round((width - 8) * fraction), y + 1, Theme.ACCENT);
        }

        int iconX = left + HudStyle.PADDING;
        HudStyle.drawIcon(context, iconX, top, HudStyle.Icon.PLAYER, Theme.ACCENT);
        int baseline = UiFont.HUD.baselineInBox(top, HudStyle.HEIGHT);
        int x = HudStyle.textX(context, iconX, HudStyle.Icon.PLAYER);
        UiFont.HUD.drawBaseline(context, textRenderer, name, x, baseline, Theme.TEXT);
        x += nameWidth;
        if (showHealth) {
            x += GAP;
            UiFont.HUD.drawBaseline(context, textRenderer, healthText, x, baseline,
                    Theme.ACCENT);
            x += healthWidth;
        }
        x = left + HudStyle.PADDING;
        if (deltaRow) UiFont.HUD.drawBaseline(context, textRenderer, changeLabel, x,
                baseline+HudStyle.HEIGHT, changeLabel.endsWith("—") ? Theme.TEXT_DIM : change < 0 ? Theme.DANGER : Theme.ACCENT);
        if (showDistance) {
            UiFont.HUD.drawBaseline(context, textRenderer, distanceText, x, baseline+HudStyle.HEIGHT, Theme.TEXT_DIM);
            x += distanceWidth;
        }
        if (showItem) {
            if (showDistance) x += GAP;
            drawHeldItem(context, heldStack, x, top+HudStyle.HEIGHT);
        }
        context.getMatrices().popMatrix();
    }

    /**
     * The vanilla item sprite is 16x16; drawing it at half GUI scale keeps it inside
     * the one-row pill (and is pixel-perfect at GUI scale 2, where 8 logical pixels
     * are exactly 16 physical ones).
     */
    private void drawHeldItem(DrawContext context, ItemStack stack, int x, int top) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, top + (HudStyle.HEIGHT - ITEM_SIZE) / 2.0f);
        matrices.scale(ITEM_SCALE, ITEM_SCALE);
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    private LivingEntity currentTarget() {
        KillAura aura = VantuzClient.MODULES.get(KillAura.class);
        if (aura != null && aura.isEnabled()) {
            LivingEntity target = aura.currentTarget();
            if (target != null && target.isAlive() && !target.isRemoved()) {
                return target;
            }
        }
        if (mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living) {
            return living;
        }
        return null;
    }
}
