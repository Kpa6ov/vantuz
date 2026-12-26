package com.he.vantuz.module.extras;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.multi.MultiSessionManager;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screen.ingame.Generic3x3ContainerScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HopperScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.Generic3x3ContainerScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.ShulkerBoxSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Adds a brush only after vanilla has dispatched the original slot click. */
public final class InventoryHelper extends Module {
    private final TransferDrag gesture = new TransferDrag();
    private Prepared active;
    private boolean brushing;
    private long generation;

    public static final class Prepared {
        private final TransferDrag.Frame frame;
        private final HandledScreen<?> screen;
        private final Slot first;
        private final int button;
        private final boolean shifted;
        private final List<TransferDrag.Cell> cells;
        private final Map<Integer, Slot> slots;
        private final long generation;

        private Prepared(HandledScreen<?> screen, TransferDrag.Frame frame, Slot first, int button, boolean shifted,
                         List<TransferDrag.Cell> cells, Map<Integer, Slot> slots, long generation) {
            this.screen = screen;
            this.frame = frame;
            this.first = first;
            this.button = button;
            this.shifted = shifted;
            this.cells = cells;
            this.slots = slots;
            this.generation = generation;
        }
    }

    public InventoryHelper() {
        super("InventoryHelper", "Hold Shift and drag either mouse button across stacks or armor", Category.EXTRAS);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof HandledScreen<?> handled) || !supported(handled)) return;
            if (active != null && active.screen == screen) end();
            // Includes recipe-book/widget presses that never reach HandledScreen.mouseClicked.
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> { end(); return true; });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
                if (active != null && active.button == click.button()) end();
                return true;
            });
            ScreenKeyboardEvents.beforeKeyPress(screen).register((s, key) -> {
                if (isShift(key.key())) shiftPressed(handled);
            });
            ScreenKeyboardEvents.beforeKeyRelease(screen).register((s, key) -> {
                if (active != null && active.screen == screen && isShift(key.key())) end();
            });
        });
    }

    public static InventoryHelper instance() {
        return VantuzClient.MODULES == null ? null : VantuzClient.MODULES.get(InventoryHelper.class);
    }

    private static boolean isShift(int key) {
        return key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT;
    }

    private boolean shiftHeld() {
        return InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputUtil.isKeyPressed(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    private boolean valid(HandledScreen<?> screen, int button) {
        return isEnabled() && !MultiSessionManager.isBackground() && mc.currentScreen == screen
                && mc.getOverlay() == null && mc.world != null && mc.player != null && mc.interactionManager != null
                && mc.player.isAlive() && !mc.player.isSpectator() && mc.isWindowFocused()
                && mc.player.currentScreenHandler == screen.getScreenHandler()
                && screen.getScreenHandler().getCursorStack().isEmpty() && !mc.options.getTouchscreen().getValue()
                && GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), button) == GLFW.GLFW_PRESS;
    }

    private static boolean supported(HandledScreen<?> s) {
        Class<?> screen = s.getClass(), handler = s.getScreenHandler().getClass();
        return screen == InventoryScreen.class && handler == PlayerScreenHandler.class
                || screen == GenericContainerScreen.class && handler == GenericContainerScreenHandler.class
                || screen == ShulkerBoxScreen.class && handler == ShulkerBoxScreenHandler.class
                || screen == Generic3x3ContainerScreen.class && handler == Generic3x3ContainerScreenHandler.class
                || screen == HopperScreen.class && handler == HopperScreenHandler.class;
    }

    // Only the two ordinary storage areas of E are brush sources. Vanilla is still free to
    // use equipment/offhand as destinations. In a chest the player's entire side is one source.
    private int area(HandledScreen<?> s, Slot slot) {
        if (slot.getClass() != Slot.class && !(s instanceof ShulkerBoxScreen && slot.getClass() == ShulkerBoxSlot.class)) return -1;
        if (slot.inventory == mc.player.getInventory()) {
            return playerArea(slot.getIndex(), s instanceof InventoryScreen);
        }
        return s instanceof InventoryScreen ? -1 : 2;
    }

    static int playerArea(int index, boolean personal) {
        if (index < 0 || index >= PlayerInventory.MAIN_SIZE) return -1;
        return personal && index < PlayerInventory.HOTBAR_SIZE ? 1 : 0;
    }

    static boolean allowsPress(int button, boolean doubled, SlotActionType type, boolean occupied, boolean shift) {
        if (doubled || (button != 0 && button != 1)) return false;
        // A no-Shift press is always vanilla. Only an empty-cell PICKUP can wait for Shift;
        // picking up a stack, even temporarily, must never turn into a transfer gesture.
        return type == SlotActionType.QUICK_MOVE ? shift : type == SlotActionType.PICKUP && !occupied && !shift;
    }

    private static boolean canonical(HandledScreen<?> s, Slot slot) {
        var slots = s.getScreenHandler().slots;
        return slot != null && slot.id >= 0 && slot.id < slots.size() && slots.get(slot.id) == slot;
    }

    private TransferDrag.Frame frame(HandledScreen<?> screen, int ox, int oy) {
        return new TransferDrag.Frame(screen, screen.getScreenHandler(), mc.player, mc.world, ox, oy, screen.width, screen.height);
    }

    public Prepared prepare(HandledScreen<?> screen, Slot first, int id, int button, SlotActionType type,
                            boolean doubleClicking, int ox, int oy) {
        if (!supported(screen) || !canonical(screen, first) || first.id != id
                || !allowsPress(button, doubleClicking, type, first.hasStack(), shiftHeld()) || !valid(screen, button)
                || !first.isEnabled() || !first.canTakeItems(mc.player)) return null;
        boolean shifted = type == SlotActionType.QUICK_MOVE;
        int source = area(screen, first);
        if (source < 0) return null;
        var cells = new ArrayList<TransferDrag.Cell>();
        var slots = new HashMap<Integer, Slot>();
        for (Slot slot : screen.getScreenHandler().slots) {
            if (slot.inventory != first.inventory || !canonical(screen, slot) || area(screen, slot) != source) continue;
            cells.add(new TransferDrag.Cell(slot.id, ox + slot.x - 1, oy + slot.y - 1));
            slots.put(slot.id, slot);
        }
        return new Prepared(screen, frame(screen, ox, oy), first, button, shifted, cells, slots, generation);
    }

    public void begin(Prepared before, double x, double y, int ox, int oy) {
        if (before == null || before.generation != generation || !valid(before.screen, before.button)
                || before.shifted && !shiftHeld() || !before.frame.matches(frame(before.screen, ox, oy))
                || !Double.isFinite(x) || !Double.isFinite(y)) return;
        active = before;
        if (before.shifted) startBrush(x, y);
    }

    private void startBrush(double x, double y) {
        brushing = true;
        gesture.start(active.first.inventory, active.first.id, x, y, active.cells);
    }

    private void shiftPressed(HandledScreen<?> screen) {
        if (active == null || active.screen != screen || brushing) return;
        if (!valid(screen, active.button)) { end(); return; }
        // Mouse.mouseDragged reuses the original (button-down) modifiers. Anchor at the
        // live Shift edge, not the press or the previous drag: no retroactive sweep.
        startBrush(mc.mouse.getScaledX(mc.getWindow()), mc.mouse.getScaledY(mc.getWindow()));
    }

    public boolean drag(HandledScreen<?> screen, int button, int ox, int oy, double x, double y,
                        BiFunction<Double, Double, Slot> lookup, Consumer<Slot> move) {
        Prepared held = active;
        if (held == null) return false;
        if (button != held.button || !valid(screen, button) || !held.frame.matches(frame(screen, ox, oy))) {
            end();
            return false;
        }
        if (!brushing) return false;
        if (!shiftHeld()) { end(); return false; }
        boolean ok = gesture.visit(x, y, (id, px, py) -> {
            if (active != held) return;
            if (!valid(screen, button) || !shiftHeld() || !held.frame.matches(frame(screen, ox, oy))) { end(); return; }
            Slot slot = lookup.apply(px, py);
            if (slot == null || held.slots.get(id) != slot || !canonical(screen, slot) || !slot.isEnabled()
                    || !slot.hasStack() || !slot.canTakeItems(mc.player) || !gesture.claim(slot.inventory, id)) return;
            move.accept(slot);
        });
        if (!ok && active == held) end();
        return ok;
    }

    public void end() {
        generation++;
        active = null;
        brushing = false;
        gesture.clear();
    }

    @Override public void onTickStart() {
        if (active != null && (!valid(active.screen, active.button) || brushing && !shiftHeld()
                || !active.frame.matches(frame(active.screen, active.frame.originX(), active.frame.originY())))) end();
    }

    @Override public void onDisable() { end(); }
}
