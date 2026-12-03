package net.tsurugi.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A briefcase that is not assigned to a Tsurugi yet: it does nothing until used on a vessel with a soul in it. */
public class UnassignedBriefcaseItem extends Item {
    public UnassignedBriefcaseItem(Properties props) {
        super(props);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tips, TooltipFlag flag) {
        tips.add(Component.translatable("tooltip.tsurugi.unassigned.1").withStyle(ChatFormatting.GRAY));
        tips.add(Component.translatable("tooltip.tsurugi.unassigned.2").withStyle(ChatFormatting.GRAY));
    }
}
