package com.he.vantuz.module.extras;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;

/**`n * Movement keys keep working while an inventory or container screen is open.`n *`n * <p>Shift is deliberately NOT forwarded: vanilla reads it straight from the keyboard`n * for shift-click, and forwarding it here made the client send container clicks with a`n * stale shift state, so the server rolled the moved stack back.`n */
public class InventoryMove extends Module {
    public InventoryMove() {
        super("InventoryMove", "Walk, jump and sneak with a container open", Category.MOVEMENT);
        // Vanilla calls KeyBinding.unpressAll() right before Screen.init; AFTER_INIT
        // runs inside init, so a held movement key is restored in the same tick.
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> resync());
    }

    /**
     * Vanilla drops every key when a screen opens. Re-read the physical state of
     * the six movement keys so a key held before/while the container opened keeps
     * working without a release + press. Mouse-bound keys are left to onKey().
     */
    @Override
    public void onTick() {
        resync();
    }

    public void resync() {
        if (!isEnabled() || !(mc.currentScreen instanceof HandledScreen<?> screen)) {
            return;
        }
        if (screen.getFocused() instanceof TextFieldWidget field && field.isActive()) {
            releaseMovementKeys();
            return;
        }
        Window window = mc.getWindow();
        resync(window, mc.options.forwardKey);
        resync(window, mc.options.backKey);
        resync(window, mc.options.leftKey);
        resync(window, mc.options.rightKey);
        resync(window, mc.options.jumpKey);
        resync(window, mc.options.sprintKey);
    }

    private static void resync(Window window, KeyBinding binding) {
        InputUtil.Key key = binding.getDefaultKey();
        if (key.getCategory() != InputUtil.Type.KEYSYM || key.getCode() < 0) {
            return;
        }
        binding.setPressed(InputUtil.isKeyPressed(window, key.getCode()));
    }

    /** Called before vanilla handles the key, while the screen still exists. */
    public void onKey(KeyInput input, int action) {
        if (!(mc.currentScreen instanceof HandledScreen<?>)) {
            return;
        }
        if (action == GLFW.GLFW_REPEAT) {
            return;
        }
        if (mc.currentScreen.getFocused() instanceof TextFieldWidget field && field.isActive()) {
            return;
        }

        boolean pressed = action != GLFW.GLFW_RELEASE;
        setIfMatches(mc.options.forwardKey, input, pressed);
        setIfMatches(mc.options.backKey, input, pressed);
        setIfMatches(mc.options.leftKey, input, pressed);
        setIfMatches(mc.options.rightKey, input, pressed);
        setIfMatches(mc.options.jumpKey, input, pressed);
        setIfMatches(mc.options.sprintKey, input, pressed);
    }

    @Override
    public void onDisable() {
        if (!(mc.currentScreen instanceof HandledScreen<?>)) {
            return;
        }
        releaseMovementKeys();
    }

    private void releaseMovementKeys() {
        release(mc.options.forwardKey);
        release(mc.options.backKey);
        release(mc.options.leftKey);
        release(mc.options.rightKey);
        release(mc.options.jumpKey);
        release(mc.options.sprintKey);
    }

    private static void setIfMatches(KeyBinding binding, KeyInput input, boolean pressed) {
        if (binding.matchesKey(input)) {
            binding.setPressed(pressed);
        }
    }

    private static void release(KeyBinding binding) {
        if (binding.isPressed()) {
            binding.setPressed(false);
        }
    }
}
