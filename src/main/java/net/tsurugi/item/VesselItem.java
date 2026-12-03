package net.tsurugi.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** The Tsurugi vessel. Two items share one block: the empty one and the one with a soul inside it. */
public class VesselItem extends BlockItem {
    private final boolean soul;

    public VesselItem(Block block, Properties props, boolean soul) {
        super(block, props);
        this.soul = soul;
    }

    public boolean hasSoul() {
        return soul;
    }

    @Override
    public String getDescriptionId() {
        return soul ? "item.tsurugi.tsurugi_vessel_soul" : "item.tsurugi.tsurugi_vessel";
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return soul;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tips, TooltipFlag flag) {
        if (soul) {
            tips.add(Component.translatable("tooltip.tsurugi.vessel_soul.1").withStyle(ChatFormatting.AQUA));
            tips.add(Component.translatable("tooltip.tsurugi.vessel_soul.2").withStyle(ChatFormatting.GRAY));
            tips.add(Component.translatable("tooltip.tsurugi.vessel_soul.3").withStyle(ChatFormatting.GRAY));
        } else {
            tips.add(Component.translatable("tooltip.tsurugi.vessel.1").withStyle(ChatFormatting.GRAY));
            tips.add(Component.translatable("tooltip.tsurugi.vessel.2").withStyle(ChatFormatting.GRAY));
        }
    }
}
