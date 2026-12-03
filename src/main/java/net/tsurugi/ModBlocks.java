package net.tsurugi;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.tsurugi.block.VesselBlock;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TsurugiMod.MOD_ID);

    public static final DeferredBlock<Block> VESSEL = BLOCKS.register("tsurugi_vessel",
            () -> new VesselBlock(BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.METAL)
                    .noOcclusion().lightLevel(s -> s.getValue(VesselBlock.SOUL) ? 7 : 0)));

    private ModBlocks() {}
}
