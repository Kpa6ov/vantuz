package com.he.vantuz.module.combat;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.mixin.MinecraftClientAccessor;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.setting.SpearItemsSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;

/** Slot changes belong only to the original click, world, player and selected hotbar item. */
public class SpearSwap extends Module {
    private static SpearSwap INSTANCE;
    private final SpearItemsSetting item = add(new SpearItemsSetting());
    private final BoolSetting airSwing = add(new BoolSetting("Air Swing", true));
    private final NumberSetting delay = add(new NumberSetting("Delay", 0, 0, 3, 1));
    private final BoolSetting restore = add(new BoolSetting("Restore Slot", true));
    private final NumberSetting restoreAfter = add(new NumberSetting("Restore After", 1, 1, 6, 1));
    private final BoolSetting diagnostics = add(new BoolSetting("Diagnostics", false));

    private int restoreSlot = -1;
    private int restoreTicks;
    private int pendingTicks;
    private ClientWorld world;
    private ClientPlayerEntity player;
    private int expectedSlot = -1;
    private Item expectedItem;

    public SpearSwap() {
        super("SpearSwap", "Переключение между копьём и выбранными предметами по атаке", Category.COMBAT);
        INSTANCE = this;
    }

    private boolean ready() {
        return mc.player != null && mc.world != null && mc.interactionManager != null
                && mc.player.isAlive() && !mc.player.isSpectator() && mc.currentScreen == null && mc.getOverlay() == null;
    }

    private void rememberHand() {
        world = mc.world;
        player = mc.player;
        expectedSlot = player.getInventory().getSelectedSlot();
        expectedItem = player.getMainHandStack().getItem();
    }

    private boolean sameHand() {
        return world == mc.world && player == mc.player && expectedSlot == player.getInventory().getSelectedSlot()
                && expectedItem == player.getMainHandStack().getItem();
    }

    private void cancel() {
        world = null;
        player = null;
        expectedSlot = -1;
        expectedItem = null;
        restoreSlot = -1;
        restoreTicks = pendingTicks = 0;
    }

    /** Our own swaps run before arming a return, and after disarming a pending click. */
    public static void selectedSlotChanged(PlayerInventory inventory) {
        SpearSwap module = INSTANCE;
        if (module == null) return;
        var owner = module.player;
        if (owner != null && owner.getInventory() == inventory) module.cancel();
    }

    @Override public void onTickStart() {
        if (world != null && (!ready() || !sameHand())) cancel();
        if (holdActive()) {
            int back = restoreSlot;
            cancel();
            var inv = mc.player.getInventory();
            if (back >= 0 && restore.get() && inv.getSelectedSlot() != back) inv.setSelectedSlot(back);
            // Own the press edge too, so vanilla cannot land a second doAttack in this tick.
            while (mc.options.attackKey.wasPressed()) { }
            holdAttack();
            return;
        }
        if (world == null) return;
        if (restoreSlot >= 0) {
            if (--restoreTicks == 0) {
                int slot = restoreSlot;
                cancel();
                if (restore.get() && mc.player.getInventory().getSelectedSlot() != slot)
                    mc.player.getInventory().setSelectedSlot(slot);
            }
        } else if (pendingTicks > 0 && --pendingTicks == 0) {
            cancel();
            perform();
        }
    }

    /** LMB is held with a configured trigger item (possibly already swapped to the spear by a click). */
    private boolean holdActive() {
        if (!isEnabled() || !ready() || mc.options == null || !mc.options.attackKey.isPressed()
                || !mc.isWindowFocused() || item.get().isEmpty() || mc.player.isUsingItem()) return false;
        if (!airSwing.get() && !(mc.crosshairTarget instanceof EntityHitResult)) return false;
        // Nothing to swap to: stay out of vanilla's way instead of eating the click and the mining.
        if (findSpear(mc.player.getInventory()) < 0) return false;
        if (matchesTrigger(mc.player.getMainHandStack())) return true;
        // A click with Delay/Restore After left the spear selected. While LMB is held, return to the
        // remembered trigger slot at once instead of waiting those ticks out.
        return restoreSlot >= 0 && restoreSlot < 9
                && matchesTrigger(mc.player.getInventory().getStack(restoreSlot));
    }

    /** True while the held attack belongs to SpearSwap, so vanilla must neither click nor mine. */
    public static boolean ownsHold(MinecraftClient client) {
        SpearSwap module = INSTANCE;
        return module != null && module.mc == client && module.holdActive();
    }

    /** One held tick: swap to the spear, let vanilla doAttack decide, put the slot back at once. */
    private void holdAttack() {
        var inv = mc.player.getInventory();
        if (!matchesTrigger(mc.player.getMainHandStack())) return;
        // Same cheap gates vanilla doAttack starts with, to avoid useless swaps and click records.
        if (mc.attackCooldown > 0 || mc.crosshairTarget == null || mc.player.isRiding() || mc.player.isUsingItem()) return;
        int spear = findSpear(inv);
        if (spear < 0) {
            log("skip: no matching item or spear");
            return;
        }
        ItemStack spearStack = inv.getStack(spear);
        if (!spearStack.isItemEnabled(mc.world.getEnabledFeatures())
                || mc.player.isBelowMinimumAttackCharge(spearStack, 0)) return;
        int original = inv.getSelectedSlot();
        inv.setSelectedSlot(spear);
        try {
            boolean attacked = ((MinecraftClientAccessor) mc).vantuz$doAttack();
            if (diagnostics.get()) log("hold attack slot=" + spear + " result=" + attacked);
        } finally {
            // Restore Slot keeps its meaning: off means the module leaves the spear selected.
            if (restore.get() && inv.getSelectedSlot() != original) inv.setSelectedSlot(original);
        }
    }

    private static int findSpear(PlayerInventory inv) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getStack(slot);
            if (!stack.isEmpty() && stack.isIn(ItemTags.SPEARS)) return slot;
        }
        return -1;
    }

    public static void onClick() {
        SpearSwap module = INSTANCE;
        if (module == null || !module.isEnabled() || !module.ready()) return;
        if (module.world != null) {
            if (module.sameHand()) return;
            module.cancel();
        }
        if (!module.airSwing.get() && !(module.mc.crosshairTarget instanceof EntityHitResult)) return;
        var held = module.mc.player.getMainHandStack();
        if (module.item.get().isEmpty() || (!held.isIn(ItemTags.SPEARS) && !module.matchesTrigger(held))) return;

        int ticks = module.delay.get().intValue();
        if (ticks == 0) {
            module.perform();
        } else {
            module.rememberHand();
            module.pendingTicks = ticks;
            module.log("queued: " + ticks);
        }
    }

    /** Attack animation only. Never borrows the player's Use binding. */
    private void perform() {
        var inv = mc.player.getInventory();
        var held = mc.player.getMainHandStack();
        if (item.get().isEmpty() || (!airSwing.get() && !(mc.crosshairTarget instanceof EntityHitResult))) return;
        boolean holdingSpear = !held.isEmpty() && held.isIn(ItemTags.SPEARS);
        if (!holdingSpear && !matchesTrigger(held)) return;
        int original = inv.getSelectedSlot();
        int spear = -1;
        int other = -1;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getStack(slot);
            if (stack.isEmpty()) continue;
            if (stack.isIn(ItemTags.SPEARS)) {
                if (spear < 0) spear = slot;
            } else if (other < 0 && matchesTrigger(stack)) {
                other = slot;
            }
        }
        if (spear < 0 || (holdingSpear && other < 0)) {
            log("skip: no matching item or spear");
            return;
        }
        if (holdingSpear) {
            inv.setSelectedSlot(other);
            mc.player.swingHand(Hand.MAIN_HAND);
        }
        inv.setSelectedSlot(spear);
        if (diagnostics.get()) log("attack slot=" + spear);
        mc.player.swingHand(Hand.MAIN_HAND);
        // Keep the original quiet period even when no return movement is necessary.
        if (restore.get()) {
            restoreSlot = original;
            restoreTicks = restoreAfter.get().intValue();
            rememberHand();
        }
    }

    private boolean matchesTrigger(ItemStack stack) {
        return !stack.isEmpty() && item.get().contains(Registries.ITEM.getId(stack.getItem()).toString());
    }

    private void log(String message) {
        if (diagnostics.get()) com.he.vantuz.VantuzClient.LOGGER.info("[spear] " + message);
    }

    @Override public void onDisable() {
        cancel();
    }
}
