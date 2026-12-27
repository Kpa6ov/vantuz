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
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.DropperBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.Box;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.VisibilityConfigurable;

import java.util.ArrayList;
import java.util.List;

public class StorageESP extends Module {
    private final NumberSetting range = add(new NumberSetting("Range", 48, 0, 128, 4));
    private final BoolSetting hoppers = add(new BoolSetting("Hoppers", true));
    private final BoolSetting furnaces = add(new BoolSetting("Furnaces", true));
    private final BoolSetting dispensers = add(new BoolSetting("Dispensers", true));
    private final BoolSetting droppers = add(new BoolSetting("Droppers", true));
    private final ColorSetting color = add(new ColorSetting("Color", 0x60AA55FF));
    private final NumberSetting fill = add(new NumberSetting("Fill", 25, 0, 100, 5));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.0, 0.5, 5.0, 0.1));
    private final BoolSetting throughWalls = add(new BoolSetting("Through Walls", true));
    private final BoolSetting outline = add(new BoolSetting("Outline", true));

    private final TimerUtil timer = new TimerUtil();
    private List<BlockEntity> containers = new ArrayList<>();

    public StorageESP() {
        super("StorageESP", "Highlights hoppers, furnaces, dispensers and droppers", Category.RENDER);
    }

    /**
     * Pure type filter. DropperBlockEntity extends DispenserBlockEntity, so the
     * dropper flag is checked first and excluded from the Dispensers switch.
     */
    public static boolean accepted(boolean hopper, boolean furnace, boolean dispenser, boolean dropper,
                                   boolean hoppers, boolean furnaces, boolean dispensers, boolean droppers) {
        return (hopper && hoppers)
                || (furnace && furnaces)
                || (dropper && droppers)
                || (dispenser && !dropper && dispensers);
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

        try (GizmoDrawing.CollectorScope scope = context.worldRenderer().startDrawingGizmos()) {
            for (BlockEntity entity : containers) {
                VisibilityConfigurable gizmo = GizmoDrawing.box(new Box(entity.getPos()), style);
                if (throughWalls.get()) {
                    gizmo.ignoreOcclusion();
                }
            }
        }
    }

    private List<BlockEntity> scan() {
        double scanRange = EspStyle.effectiveRange(range.get());
        return BlockEntityScan.inRange(mc.player.getBlockPos(), (int) scanRange, entity ->
                accepted(entity instanceof HopperBlockEntity,
                        entity instanceof AbstractFurnaceBlockEntity,
                        entity instanceof DispenserBlockEntity,
                        entity instanceof DropperBlockEntity,
                        hoppers.get(), furnaces.get(), dispensers.get(), droppers.get()));
    }
}
