package com.he.vantuz.module.render;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.ColorSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.util.BlockEntityScan;
import com.he.vantuz.util.EspStyle;
import com.he.vantuz.util.TimerUtil;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.ItemEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.VisibilityConfigurable;

import java.util.ArrayList;
import java.util.List;

public class ChestESP extends Module {
    private final NumberSetting range = add(new NumberSetting("Range", 48, 0, 128, 4));
    private final BoolSetting chests = add(new BoolSetting("Chests", true));
    private final BoolSetting barrels = add(new BoolSetting("Barrels", true));
    private final BoolSetting shulkers = add(new BoolSetting("Shulkers", true));
    private final BoolSetting items = add(new BoolSetting("Items", false));
    private final ColorSetting color = add(new ColorSetting("Color", 0x60FFAA00));
    private final NumberSetting fill = add(new NumberSetting("Fill", 25, 0, 100, 5));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.0, 0.5, 5.0, 0.1));
    private final BoolSetting throughWalls = add(new BoolSetting("Through Walls", true));
    private final BoolSetting outline = add(new BoolSetting("Outline", true));

    private final TimerUtil timer = new TimerUtil();
    private List<BlockEntity> containers = new ArrayList<>();

    public ChestESP() {
        super("ChestESP", "Highlights containers and dropped items", Category.RENDER);
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            return;
        }
        if (timer.hasElapsed(500)) {
            containers = scan();
        }
    }

    @Override
    public void onDisable() {
        containers = new ArrayList<>();
    }

    @Override
    public void onRender(WorldRenderContext context) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        DrawStyle style = EspStyle.style(color.get(), lineWidth.get(), fill.get(), outline.get());
        if (style == null) {
            return;
        }
        double search = EspStyle.effectiveRange(range.get());

        try (GizmoDrawing.CollectorScope scope = context.worldRenderer().startDrawingGizmos()) {
            for (BlockEntity entity : containers) {
                drawBox(new Box(entity.getPos()), style);
            }

            if (items.get()) {
                Box area = mc.player.getBoundingBox().expand(search);
                for (ItemEntity item : mc.world.getEntitiesByClass(ItemEntity.class, area, this::itemInRange)) {
                    drawBox(item.getBoundingBox(), style);
                }
            }
        }
    }

    private boolean itemInRange(ItemEntity item) {
        return EspStyle.withinRange(mc.player.squaredDistanceTo(item), range.get());
    }

    private void drawBox(Box box, DrawStyle style) {
        VisibilityConfigurable gizmo = GizmoDrawing.box(box, style);
        if (throughWalls.get()) {
            gizmo.ignoreOcclusion();
        }
    }

    private List<BlockEntity> scan() {
        double scanRange = EspStyle.effectiveRange(range.get());
        return BlockEntityScan.inRange(mc.player.getBlockPos(), (int) scanRange, entity ->
                (chests.get() && entity instanceof ChestBlockEntity)
                        || (barrels.get() && entity instanceof BarrelBlockEntity)
                        || (shulkers.get() && entity instanceof ShulkerBoxBlockEntity));
    }
}
