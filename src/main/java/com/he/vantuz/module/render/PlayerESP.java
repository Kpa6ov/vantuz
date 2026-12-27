package com.he.vantuz.module.render;

import com.he.vantuz.gui.ItemPanel;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.setting.StringListSetting;
import com.he.vantuz.util.EspStyle;
import com.he.vantuz.util.Friends;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.VisibilityConfigurable;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class PlayerESP extends Module {
    private final NumberSetting range = add(new NumberSetting("Range", 64, 0, 256, 4));
    private final NumberSetting strikeRange = add(new NumberSetting("StrikeRange", 3.0, 1.0, 6.0, 0.1));
    private final BoolSetting box = add(new BoolSetting("Box", true));
    private final BoolSetting outline = add(new BoolSetting("Outline", true));
    private final BoolSetting rangeTint = add(new BoolSetting("RangeTint", true));
    private final BoolSetting rainbow = add(new BoolSetting("Rainbow", false));
    public final BoolSetting panel = add(new BoolSetting("ItemPanel", true));
    private final ColorSetting enemyColor = add(new ColorSetting("EnemyColor", 0xFFFF3333));
    private final ColorSetting friendColor = add(new ColorSetting("FriendColor", 0xFF33FFFF));
    private final NumberSetting fill = add(new NumberSetting("Fill", 25, 0, 100, 5));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.0, 0.5, 5.0, 0.1));
    private final BoolSetting throughWalls = add(new BoolSetting("Through Walls", true));
    private final BoolSetting invisible = add(new BoolSetting("Invisible", true));
    private final ColorSetting invisibleColor = add(new ColorSetting("Invisible Color", 0xFFFF33FF));
    private final BoolSetting onlyEnemies = add(new BoolSetting("Only Enemies", false));

    // The inspector owns the controls; Settings is still the only persisted source.
    public final BoolSetting itemArmor = add(new BoolSetting("ItemArmor", true));
    public final BoolSetting itemOffhand = add(new BoolSetting("ItemOffhand", true));
    public final BoolSetting itemEnchantments = add(new BoolSetting("ItemEnchantments", true));
    public final NumberSetting itemHudScale = add(new NumberSetting("ItemHudScale", 100, 70, 150, 5));
    private final Map<ItemPanel.Kind, StringListSetting> filters = new EnumMap<>(ItemPanel.Kind.class);

    public PlayerESP() {
        super("PlayerESP", "Boxes and item panels for players", Category.RENDER);
        itemArmor.visibleWhen(() -> false);
        itemOffhand.visibleWhen(() -> false);
        itemEnchantments.visibleWhen(() -> false);
        itemHudScale.visibleWhen(() -> false);
        for (ItemPanel.Kind kind : ItemPanel.Kind.values()) {
            String key = switch (kind) {
                case ARMOR -> "ItemFilterArmor";
                case SWORD -> "ItemFilterSword";
                case BOW -> "ItemFilterBow";
                case MACE -> "ItemFilterMace";
                case SPEAR -> "ItemFilterSpear";
            };
            var filter = add(new StringListSetting(key, ItemPanel.defaults(kind)).editable(false));
            filter.visibleWhen(() -> false);
            filters.put(kind, filter);
        }
    }

    public StringListSetting itemFilter(ItemPanel.Kind kind) {
        return filters.get(kind);
    }

    public ItemPanel.Options itemOptions() {
        Map<ItemPanel.Kind, List<String>> values = new EnumMap<>(ItemPanel.Kind.class);
        filters.forEach((kind, filter) -> values.put(kind, filter.get()));
        return new ItemPanel.Options(itemArmor.get(), itemOffhand.get(), itemEnchantments.get(), values);
    }

    /** Pure: do the Invisible and Only Enemies switches allow showing this player at all? */
    public static boolean targetsPlayer(boolean enabled, boolean hidden, boolean showInvisible,
                                        boolean friend, boolean onlyEnemies) {
        if (!enabled) {
            return false;
        }
        if (hidden && !showInvisible) {
            return false;
        }
        return !(onlyEnemies && friend);
    }

    @Override
    public void onRender(WorldRenderContext context) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        double fillPercent = box.get() ? fill.get() : 0.0;
        boolean drawOutline = outline.get();
        if (!drawOutline && fillPercent <= 0.0) {
            return;
        }
        float width = lineWidth.get().floatValue();
        float delta = mc.getRenderTickCounter().getTickProgress(false);

        try (GizmoDrawing.CollectorScope scope = context.worldRenderer().startDrawingGizmos()) {
            for (AbstractClientPlayerEntity player : mc.world.getPlayers()) {
                if (player == mc.player) {
                    continue;
                }
                double distanceSquared = mc.player.squaredDistanceTo(player);
                if (!EspStyle.withinRange(distanceSquared, range.get())) {
                    continue;
                }
                boolean hidden = isHidden(player);
                boolean friend = Friends.contains(player.getName().getString());
                if (!targetsPlayer(isEnabled(), hidden, invisible.get(), friend, onlyEnemies.get())) {
                    continue;
                }
                DrawStyle style = EspStyle.style(colorFor(player, hidden, friend), width, fillPercent, drawOutline);
                if (style == null) {
                    continue;
                }

                Vec3d lerped = player.getLerpedPos(delta);
                Box worldBox = player.getBoundingBox().offset(lerped.subtract(player.getEntityPos()));
                VisibilityConfigurable gizmo = GizmoDrawing.box(worldBox, style);
                if (throughWalls.get()) {
                    gizmo.ignoreOcclusion();
                }
            }
        }
    }

    /** Called only by the shared overhead compositor, never by the inspector. */
    public boolean showsItemPanel(AbstractClientPlayerEntity player) {
        if (!isEnabled() || !panel.get() || mc == null || mc.player == null || mc.world == null
                || player == null || player == mc.player || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        boolean friend = Friends.contains(player.getName().getString());
        if (!targetsPlayer(true, isHidden(player), invisible.get(), friend, onlyEnemies.get())) {
            return false;
        }
        return EspStyle.withinRange(mc.player.squaredDistanceTo(player), range.get());
    }

    public static List<ItemStack> equipment(AbstractClientPlayerEntity player) {
        return List.of(player.getOffHandStack(), player.getEquippedStack(EquipmentSlot.HEAD),
                player.getEquippedStack(EquipmentSlot.CHEST), player.getEquippedStack(EquipmentSlot.LEGS),
                player.getEquippedStack(EquipmentSlot.FEET), player.getMainHandStack());
    }

    /** Same invisibility test for the box and the ItemPanel (effect and spectator-aware). */
    private boolean isHidden(AbstractClientPlayerEntity player) {
        return player.isInvisible() || player.isInvisibleTo(mc.player);
    }

    /** Invisible Color wins over friend/rainbow/range tint; Only Enemies skips friends before this. */
    private int colorFor(AbstractClientPlayerEntity player, boolean hidden, boolean friend) {
        if (hidden) {
            return invisibleColor.get();
        }
        if (friend) {
            return friendColor.get();
        }
        if (rainbow.get()) {
            float hue = (System.currentTimeMillis() % 4000L) / 4000.0f;
            return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 1.0f, 1.0f) & 0xFFFFFF);
        }
        if (rangeTint.get()) {
            // Hard switch on the real hitbox reach: green means the next click lands,
            // red means it does not. A red-to-green gradient reads as "maybe".
            return reachTo(player) <= strikeRange.get() ? 0xFF3DFF6E : 0xFFFF3B30;
        }
        return enemyColor.get();
    }

    /** Eye-to-hitbox distance, the same measure the server uses to accept a hit. */
    private double reachTo(AbstractClientPlayerEntity player) {
        Box box = player.getBoundingBox();
        Vec3d eye = mc.player.getEyePos();
        double dx = Math.max(box.minX - eye.x, Math.max(0.0, eye.x - box.maxX));
        double dy = Math.max(box.minY - eye.y, Math.max(0.0, eye.y - box.maxY));
        double dz = Math.max(box.minZ - eye.z, Math.max(0.0, eye.z - box.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
