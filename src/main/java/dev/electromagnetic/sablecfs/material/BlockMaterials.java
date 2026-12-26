package dev.electromagnetic.sablecfs.material;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockMaterials {
    private BlockMaterials() {
    }

    public static String blockId(final BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    public static MaterialSpec resolve(final MaterialTable table, final BlockState state) {
        return table.resolve(blockId(state));
    }
}
