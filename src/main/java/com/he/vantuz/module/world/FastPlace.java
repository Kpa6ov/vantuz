package com.he.vantuz.module.world;

import com.he.vantuz.mixin.MinecraftClientAccessor;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;

public class FastPlace extends Module {
    public FastPlace() {
        super("FastPlace", "Removes the item use cooldown", Category.WORLD);
    }

    @Override
    public void onTick() {
        ((MinecraftClientAccessor) mc).vantuz$setItemUseCooldown(0);
    }
}
