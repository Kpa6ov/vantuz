package com.he.vantuz.module.world;

import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.multi.MultiSessionManager;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.StringListSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Hides every block that is not on the list and lets the listed blocks render with
 * their normal model, culling, lighting and textures. No overlay boxes are drawn.
 */
public class XRay extends Module {
    public static XRay INSTANCE;

    private final StringListSetting blocks = add(new StringListSetting("Blocks", List.of(
            "minecraft:coal_ore",
            "minecraft:deepslate_coal_ore",
            "minecraft:iron_ore",
            "minecraft:deepslate_iron_ore",
            "minecraft:copper_ore",
            "minecraft:deepslate_copper_ore",
            "minecraft:gold_ore",
            "minecraft:deepslate_gold_ore",
            "minecraft:nether_gold_ore",
            "minecraft:redstone_ore",
            "minecraft:deepslate_redstone_ore",
            "minecraft:lapis_ore",
            "minecraft:deepslate_lapis_ore",
            "minecraft:diamond_ore",
            "minecraft:deepslate_diamond_ore",
            "minecraft:emerald_ore",
            "minecraft:deepslate_emerald_ore",
            "minecraft:nether_quartz_ore",
            "minecraft:ancient_debris",
            "minecraft:amethyst_cluster",
            "minecraft:budding_amethyst",
            "minecraft:chest",
            "minecraft:trapped_chest",
            "minecraft:spawner")));
    private final BoolSetting fullbright = add(new BoolSetting("Fullbright", true));

    /** Immutable snapshot swapped as a whole: chunk builder threads read it without locks. */
    private volatile Set<Block> visibleBlocks = Set.of();
    private List<String> appliedBlocks = List.of();
    private boolean chunksDirty;
    private long chunkReloadAt;

    public XRay() {
        super("XRay", "Only renders selected blocks", Category.WORLD);
        INSTANCE = this;
        applyBlocks();
    }

    /** Active only in the visible client; background sessions keep vanilla rendering. */
    public boolean isActive() {
        return isEnabled() && !MultiSessionManager.isBackground();
    }

    public boolean isVisible(Block block) {
        return !isActive() || visibleBlocks.contains(block);
    }

    /** Selected blocks draw all faces even when a hidden neighbour would cull them. */
    public boolean drawsFullFaces(BlockState state) {
        return isActive() && visibleBlocks.contains(state.getBlock());
    }

    public boolean isFullbrightActive() {
        return isActive() && fullbright.get();
    }

    @Override
    public void onTick() {
        if (!isActive()) {
            return;
        }
        syncBlocks();
        if (chunksDirty && System.currentTimeMillis() >= chunkReloadAt) {
            chunksDirty = false;
            reloadChunks();
        }
    }

    /**
     * The Blocks list can be edited in the ClickGUI or loaded from a profile while
     * the module is already on. Compare the list each tick and re-mesh the chunks
     * only after edits settle (a short debounce), not on every key stroke.
     */
    private void syncBlocks() {
        if (blocks.get().equals(appliedBlocks)) {
            return;
        }
        applyBlocks();
        chunksDirty = true;
        chunkReloadAt = System.currentTimeMillis() + 150;
    }

    private void applyBlocks() {
        appliedBlocks = List.copyOf(blocks.get());
        Set<Block> resolved = new HashSet<>();
        for (String entry : appliedBlocks) {
            Identifier id = Identifier.tryParse(entry.trim());
            if (id != null && Registries.BLOCK.containsId(id)) {
                resolved.add(Registries.BLOCK.get(id));
            }
        }
        visibleBlocks = Set.copyOf(resolved);
    }

    @Override
    public void onEnable() {
        // Apply a list loaded or edited while the module was off, then re-mesh once.
        applyBlocks();
        chunksDirty = false;
        reloadChunks();
    }

    @Override
    public void onDisable() {
        chunksDirty = false;
        reloadChunks();
    }

    private void reloadChunks() {
        if (mc.worldRenderer != null) {
            mc.worldRenderer.reload();
        }
    }
}
