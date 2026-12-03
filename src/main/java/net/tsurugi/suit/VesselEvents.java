package net.tsurugi.suit;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.tsurugi.ModItems;

/**
 * The vessel chain: an empty Tsurugi vessel used on a villager makes it don the Tsurugi; a lead can then take it
 * (armed villagers, unlike normal ones, can be leashed); standing in a 5x5 pool of water with magma under every
 * block for 30 seconds boils the villager into a soul vessel. Also holds the block pickup whitelist filter.
 */
public class VesselEvents {
    static final String ARMED = "TsurugiArmed";
    static final String BOIL = "TsurugiBoil";
    /** 30 seconds. */
    static final int BOIL_TICKS = 600;
    /** How often boiling is checked. */
    static final int STEP = 10;

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (interact(e.getEntity(), e.getTarget(), e.getItemStack())) {
            e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onLevelTick(LevelTickEvent.Post e) {
        if (e.getLevel() instanceof ServerLevel sl) tickLevel(sl);
    }

    @SubscribeEvent
    public void onIncoming(LivingIncomingDamageEvent e) {
        if (immune(e.getEntity(), e.getSource())) e.setCanceled(true);
    }

    @SubscribeEvent
    public void onPickup(ItemEntityPickupEvent.Pre e) {
        if (blocked(e.getPlayer(), e.getItemEntity().getItem())) e.setCanPickup(TriState.FALSE);
    }

    public static boolean armed(Entity e) {
        return e.getPersistentData().getBoolean(ARMED);
    }

    /** Fire, lava, hot floors and drowning cannot hurt a villager in the Tsurugi (it has to survive the pool). */
    static boolean immune(Entity e, DamageSource src) {
        return e instanceof Villager v && armed(v) && (src.is(DamageTypeTags.IS_FIRE) || src.is(DamageTypes.DROWN));
    }

    /** Pickup filter: with the suit on, block items that are not on the whitelist stay on the ground. */
    static boolean blocked(Player p, ItemStack st) {
        return TsurugiSuit.isPiloting(p) && !BlockWhitelist.allows(p, st);
    }

    /** True when the interaction is ours (the caller cancels vanilla's trade screen etc.). */
    static boolean interact(Player p, Entity target, ItemStack st) {
        if (!(target instanceof Villager v)) return false;
        boolean client = p.level().isClientSide;
        if (st.is(ModItems.VESSEL.get())) {
            if (!client) {
                if (v.isBaby()) {
                    p.displayClientMessage(Component.translatable("msg.tsurugi.vessel.baby").withStyle(ChatFormatting.YELLOW), true);
                } else if (armed(v)) {
                    p.displayClientMessage(Component.translatable("msg.tsurugi.vessel.armed").withStyle(ChatFormatting.YELLOW), true);
                } else {
                    v.getPersistentData().putBoolean(ARMED, true);
                    v.getPersistentData().putInt(BOIL, 0);
                    v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(ModItems.HELMET.get()));
                    v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(ModItems.CHESTPLATE.get()));
                    v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(ModItems.LEGGINGS.get()));
                    v.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new ItemStack(ModItems.BOOTS.get()));
                    for (net.minecraft.world.entity.EquipmentSlot es : new net.minecraft.world.entity.EquipmentSlot[] {
                            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                        v.setDropChance(es, 0.0F);
                    }
                    if (!p.getAbilities().instabuild) st.shrink(1);
                    ServerLevel sl = (ServerLevel) p.level();
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.getX(), v.getY() + 1.0, v.getZ(), 30, 0.4, 0.7, 0.4, 0.2);
                    sl.playSound(null, v.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 1.0F, 0.7F);
                    p.displayClientMessage(Component.translatable("msg.tsurugi.vessel.donned").withStyle(ChatFormatting.AQUA), true);
                }
            }
            return true;
        }
        if (st.is(Items.LEAD) && armed(v) && !v.isLeashed()) {
            if (!client) {
                v.setLeashedTo(p, true);
                if (!p.getAbilities().instabuild) st.shrink(1);
            }
            return true;
        }
        return false;
    }

    static void tickLevel(ServerLevel sl) {
        if (sl.getGameTime() % STEP != 0) return;
        List<Villager> list = new ArrayList<>();
        for (Entity en : sl.getAllEntities()) {
            if (en instanceof Villager v && v.isAlive() && armed(v)) list.add(v);
        }
        for (Villager v : list) boil(sl, v);
    }

    private static void boil(ServerLevel sl, Villager v) {
        if (sl.random.nextInt(3) == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.getX(), v.getY() + 1.0, v.getZ(), 2, 0.3, 0.5, 0.3, 0.05);
        }
        int t = v.getPersistentData().getInt(BOIL);
        if (!inBoilingPool(sl, v.blockPosition())) {
            if (t > 0) v.getPersistentData().putInt(BOIL, Math.max(0, t - STEP));
            return;
        }
        t += STEP;
        v.getPersistentData().putInt(BOIL, t);
        sl.sendParticles(ParticleTypes.BUBBLE_POP, v.getX(), v.getY() + 0.8, v.getZ(), 10, 1.8, 0.6, 1.8, 0.02);
        sl.sendParticles(ParticleTypes.CLOUD, v.getX(), v.getY() + 1.4, v.getZ(), 3, 1.8, 0.3, 1.8, 0.02);
        if (t % 40 == 0) {
            sl.playSound(null, v.blockPosition(), SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        if (t >= BOIL_TICKS) merge(sl, v);
    }

    /** The villager is lost to the Tsurugi and a vessel with a soul in it floats up. */
    private static void merge(ServerLevel sl, Villager v) {
        Vec3 pos = v.position();
        if (v.isLeashed()) v.dropLeash(true, true);
        ItemEntity ie = new ItemEntity(sl, pos.x, pos.y + 0.5, pos.z, new ItemStack(ModItems.SOUL_VESSEL.get()));
        ie.setDeltaMovement(0.0, 0.25, 0.0);
        sl.addFreshEntity(ie);
        sl.sendParticles(ParticleTypes.SOUL, pos.x, pos.y + 1.0, pos.z, 40, 0.5, 0.8, 0.5, 0.05);
        sl.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 1.0, pos.z, 25, 0.6, 0.6, 0.6, 0.08);
        sl.playSound(null, v.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 1.5F, 0.8F);
        sl.playSound(null, v.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.NEUTRAL, 0.6F, 0.6F);
        v.discard();
    }

    /** Is this block part of a 5x5 square of water with a magma block under every block of it? */
    private static boolean inBoilingPool(ServerLevel sl, BlockPos feet) {
        for (int dy = 0; dy >= -1; dy--) {
            int y = feet.getY() + dy;
            for (int ox = -4; ox <= 0; ox++) {
                for (int oz = -4; oz <= 0; oz++) {
                    if (poolAt(sl, feet.getX() + ox, y, feet.getZ() + oz)) return true;
                }
            }
        }
        return false;
    }

    private static boolean poolAt(ServerLevel sl, int x0, int y, int z0) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                pos.set(x0 + i, y, z0 + j);
                if (!sl.getFluidState(pos).is(FluidTags.WATER)) return false;
                pos.set(x0 + i, y - 1, z0 + j);
                if (!sl.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) return false;
            }
        }
        return true;
    }
}
