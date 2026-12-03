package net.tsurugi.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ItemInteractionResult;
import net.tsurugi.ModItems;
import net.tsurugi.item.VesselItem;

/**
 * The Tsurugi vessel as a placed block. SOUL=true when it was placed from a vessel that has a soul in it.
 * Right-click a soul vessel while holding a briefcase: the soul moves into the briefcase and the block vanishes.
 */
public class VesselBlock extends Block {
    public static final BooleanProperty SOUL = BooleanProperty.create("soul");
    private static final VoxelShape SHAPE = Block.box(4.0, 0.0, 4.0, 12.0, 14.0, 12.0);

    public VesselBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(SOUL, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(SOUL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        boolean soul = c.getItemInHand().getItem() instanceof VesselItem v && v.hasSoul();
        return defaultBlockState().setValue(SOUL, soul);
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter g, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack st, BlockState s, Level l, BlockPos pos, Player p, InteractionHand h, BlockHitResult hit) {
        InteractionResult r = bind(s, l, pos, p);
        return r == InteractionResult.PASS ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos pos, Player p, BlockHitResult hit) {
        return bind(s, l, pos, p);
    }

    /** Only an unassigned briefcase works here, in either hand, and only on a vessel with a soul in it. */
    private InteractionResult bind(BlockState s, Level l, BlockPos pos, Player p) {
        InteractionHand hand = p.getMainHandItem().is(ModItems.BRIEFCASE_UNASSIGNED.get()) ? InteractionHand.MAIN_HAND
                : p.getOffhandItem().is(ModItems.BRIEFCASE_UNASSIGNED.get()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return InteractionResult.PASS;
        if (l.isClientSide) return InteractionResult.sidedSuccess(true);
        if (!s.getValue(SOUL)) {
            p.displayClientMessage(Component.translatable("msg.tsurugi.vessel.empty").withStyle(ChatFormatting.YELLOW), true);
        } else {
            p.setItemInHand(hand, new ItemStack(ModItems.BRIEFCASE.get()));
            ServerLevel sl = (ServerLevel) l;
            sl.removeBlock(pos, false);
            sl.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 30, 0.2, 0.5, 0.2, 0.06);
            sl.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 1.2F, 1.0F);
            p.displayClientMessage(Component.translatable("msg.tsurugi.vessel.bound").withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.sidedSuccess(false);
    }
}
