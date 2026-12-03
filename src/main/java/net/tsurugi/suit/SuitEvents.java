package net.tsurugi.suit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffects;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public class SuitEvents {
    /** player -> game time until which the thruster key is considered held (refreshed by packets). */
    private static final Map<UUID, Long> BOOST_UNTIL = new HashMap<>();
    /** player -> game time until which the arm cannon trigger is considered held. */
    private static final Map<UUID, Long> CANNON_UNTIL = new HashMap<>();
    /** Players the suit is holding in glide. The suit is no longer an elytra in the chest slot, so vanilla would end it. */
    private static final Set<UUID> FLYING = new HashSet<>();

    public static void setBoost(ServerPlayer p, boolean on) {
        if (on) {
            BOOST_UNTIL.put(p.getUUID(), p.level().getGameTime() + 8);
        } else {
            BOOST_UNTIL.remove(p.getUUID());
        }
    }

    /** True while the thruster key is held (server view). */
    public static boolean isBoosting(ServerPlayer p) {
        Long until = BOOST_UNTIL.get(p.getUUID());
        return until != null && until >= p.level().getGameTime();
    }

    public static void clearBoost(ServerPlayer p) {
        BOOST_UNTIL.remove(p.getUUID());
        CANNON_UNTIL.remove(p.getUUID());
    }

    public static void setCannon(ServerPlayer p, boolean on) {
        if (on) {
            CANNON_UNTIL.put(p.getUUID(), p.level().getGameTime() + 8);
        } else {
            CANNON_UNTIL.remove(p.getUUID());
        }
    }

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        TsurugiSuit.applyAttributes(p);

        if (TsurugiSuit.isPiloting(p)) {
            if (!TsurugiSuit.hasBriefcase(p)) {
                TsurugiSuit.disengage(p, true);
            } else {
                suitTick(p);
            }
        } else if (p.tickCount % 10 == 0) {
            TsurugiSuit.purge(p);
            NightVision.release(p);
        }
        ThreatScanner.tick(p);
        Diagnosis.tick(p);
        NightVision.tick(p);
        Locator.tick(p);
        BlockWhitelist.tick(p);
        Stances.tick(p);
    }

    /** Glide request from the client (jump again in the air, or the thruster key while airborne). */
    /** True while the suit is flying (set by the client's flight request, ended on landing / water / no power). */
    public static boolean isFlying(ServerPlayer p) {
        return FLYING.contains(p.getUUID());
    }

    public static void startGlide(ServerPlayer p) {
        if (!TsurugiSuit.isPiloting(p) || !TsurugiSuit.hasPower(p) || !canGlideNow(p)) return;
        FLYING.add(p.getUUID()); // the client runs the flight physics; the server only tracks the state
    }

    public static void stopGlide(ServerPlayer p) {
        FLYING.remove(p.getUUID());
    }

    private static boolean canGlideNow(ServerPlayer p) {
        return (!p.onGround() || isBoosting(p)) && !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying
                && !p.hasEffect(MobEffects.LEVITATION);
    }

    /** Keeps glide alive past vanilla's elytra check, drains power, ends it on landing / water / no power. */
    private static void glideTick(ServerPlayer p, boolean powered) {
        if (!FLYING.contains(p.getUUID())) return;
        if (powered && canGlideNow(p)) {
            if (p.tickCount % 20 == 0) TsurugiSuit.drain(p, TsurugiSuit.GLIDE_DRAIN_PER_SECOND);
        } else {
            stopGlide(p);
        }
    }

    private void suitTick(ServerPlayer p) {
        boolean powered = TsurugiSuit.hasPower(p);
        Long cannon = CANNON_UNTIL.get(p.getUUID());
        if (cannon != null && cannon >= p.level().getGameTime() && powered
                && p.tickCount % CannonHandler.INTERVAL == 0) {
            CannonHandler.fire(p, (p.tickCount / CannonHandler.INTERVAL) % 2 == 0);
        }
        if (powered) {
            TsurugiSuit.drain(p, TsurugiSuit.PASSIVE_DRAIN_PER_TICK);
        } else if (p.tickCount % 100 == 0) {
            p.displayClientMessage(Component.translatable("msg.tsurugi.low_power"), true);
        }

        // fire immunity: no burning (the damage itself is cancelled in the damage handler)
        if (p.getRemainingFireTicks() > 0) p.setRemainingFireTicks(0);
        glideTick(p, powered);
        // small flight hitbox (same pose the client uses), re-applied after vanilla picks the pose each tick
        if (FLYING.contains(p.getUUID())) {
            p.setPose(net.minecraft.world.entity.Pose.FALL_FLYING);
            // only the head collides while flying (the client does the collision): skip the server's rollback check
            p.noPhysics = true;
        }
        if (p.tickCount % 10 == 0) TsurugiSuit.purgeArmorPieces(p);
        NightVision.apply(p);
        Diagnosis.auto(p);

        Long until = BOOST_UNTIL.get(p.getUUID());
        if (until != null && until >= p.level().getGameTime() && powered) {
            TsurugiSuit.drain(p, TsurugiSuit.BOOST_DRAIN_PER_TICK);
            p.fallDistance = 0;
            if (p.tickCount % 3 == 0) {
                p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                        SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.35F, 1.8F);
            }
        }
    }

    /** Heavy plating soaks up fall damage. */
    @SubscribeEvent
    public void onFall(LivingFallEvent e) {
        if (TsurugiSuit.isPiloting(e.getEntity())) {
            e.setDistance(Math.max(0.0F, e.getDistance() - 20.0F));
            e.setDamageMultiplier(e.getDamageMultiplier() * 0.25F);
        }
    }

    /** ...and crashing into walls while gliding. */
    @SubscribeEvent
    public void onIncomingDamage(LivingIncomingDamageEvent e) {
        if (!TsurugiSuit.isPiloting(e.getEntity())) return;
        if (e.getSource().is(DamageTypeTags.IS_FIRE)) { // fire immunity: fire, lava, hot floors, fireballs
            e.setCanceled(true);
            return;
        }
        if (e.getSource().is(DamageTypes.FLY_INTO_WALL)) {
            e.setAmount(e.getAmount() * 0.25F);
        }
    }

    /** Suit pieces can't exist as dropped items (they dissolve). */
    @SubscribeEvent
    public void onItemJoin(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && e.getEntity() instanceof ItemEntity ie
                && TsurugiSuit.isSuitPiece(ie.getItem())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent e) {
        ThreatScanner.markMining(e.getPlayer(), e.getPlayer().level().getGameTime());
    }

    /** Advance the arm cannon rounds in flight. */
    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post e) {
        CannonHandler.tickBullets();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent e) {
        CannonHandler.clearBullets();
        Locator.clearCache();
    }

    /** Chat commands ("run diagnosis on", "run nightvision on", "locate ..."). Never cancels the message; the reply follows it. */
    @SubscribeEvent
    public void onChat(ServerChatEvent e) {
        Diagnosis.chat(e.getPlayer(), e.getRawText());
        NightVision.chat(e.getPlayer(), e.getRawText());
        Locator.request(e.getPlayer(), e.getRawText());
        BlockWhitelist.chat(e.getPlayer(), e.getRawText());
    }

    /** Storage contents join the death drops (unless keepInventory). */
    @SubscribeEvent
    public void onDrops(LivingDropsEvent e) {
        TsurugiStorage.onDrops(e);
    }

    /** Storage follows the player through respawns. */
    @SubscribeEvent
    public void onClone(PlayerEvent.Clone e) {
        TsurugiStorage.copyOnClone(e.getOriginal(), e.getEntity());
        TsurugiOptions.copyOnClone(e.getOriginal(), e.getEntity(), e.isWasDeath());
        BlockWhitelist.copyOnClone(e.getOriginal(), e.getEntity());
    }

    /** Someone who starts tracking a player learns which stance they are in. */
    @SubscribeEvent
    public void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer t && e.getEntity() instanceof ServerPlayer viewer) {
            Stances.sendTo(viewer, t);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        BOOST_UNTIL.remove(e.getEntity().getUUID());
        CANNON_UNTIL.remove(e.getEntity().getUUID());
        ThreatScanner.forget(e.getEntity().getUUID());
        Diagnosis.forget(e.getEntity().getUUID());
        NightVision.forget(e.getEntity().getUUID());
        FLYING.remove(e.getEntity().getUUID());
        Locator.forget(e.getEntity().getUUID());
        BlockWhitelist.forget(e.getEntity().getUUID());
        Stances.forget(e.getEntity().getUUID());
    }

    // ------------------------------------------------------------------ crash landing

    /** Impact speed (blocks/tick, straight into the ground) from which a landing is a crash. */
    public static final float CRASH_MIN_SPEED = 1.0F;
    public static final float CRASH_DAMAGE_PER_SPEED = 10.0F;
    private static final Map<UUID, Long> LAST_CRASH = new HashMap<>();

    /** The client hit the ground while flying at {@code speed}: hurt the pilot and throw up the ground as dust. */
    public static void crash(ServerPlayer p, float speed) {
        if (!TsurugiSuit.isPiloting(p) || !Float.isFinite(speed)) return;
        if (!isFlying(p) && !isBoosting(p)) return;
        speed = Math.min(speed, 6.0F);
        if (speed < CRASH_MIN_SPEED) return;
        long now = p.level().getGameTime();
        Long last = LAST_CRASH.get(p.getUUID());
        if (last != null && now - last < 10) return;
        LAST_CRASH.put(p.getUUID(), now);
        stopGlide(p);
        p.fallDistance = 0;
        if (!(p.level() instanceof ServerLevel level)) return;

        net.minecraft.world.level.block.state.BlockState ground = groundBelow(level, p);
        dustExplosion(level, p, ground, speed);
        p.hurt(p.damageSources().fall(), (speed - CRASH_MIN_SPEED) * CRASH_DAMAGE_PER_SPEED);
    }

    private static net.minecraft.world.level.block.state.BlockState groundBelow(ServerLevel level, ServerPlayer p) {
        net.minecraft.core.BlockPos base = net.minecraft.core.BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        for (int i = 0; i < 3; i++) {
            net.minecraft.core.BlockPos pos = base.below(i);
            net.minecraft.world.level.block.state.BlockState st = level.getBlockState(pos);
            if (!st.isAir() && !st.getCollisionShape(level, pos).isEmpty()) return st;
        }
        return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
    }

    /** Bits of the block you hit fly out in a ring and a burst, with a puff of dust; bigger when you hit harder. */
    private static void dustExplosion(ServerLevel level, ServerPlayer p,
                                      net.minecraft.world.level.block.state.BlockState ground, float speed) {
        var bits = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground);
        double x = p.getX();
        double y = p.getY() + 0.1;
        double z = p.getZ();
        int burst = (int) (30 + speed * 25);
        double k = 0.25 + 0.12 * speed;
        for (ServerPlayer sp : level.players()) {
            if (sp.distanceToSqr(p) > 64.0 * 64.0) continue;
            level.sendParticles(sp, bits, true, x, y, z, burst, 0.6, 0.15, 0.6, 0.25);
            level.sendParticles(sp, ParticleTypes.POOF, true, x, y, z, 12 + (int) (speed * 6), 0.6, 0.1, 0.6, 0.05);
            for (int i = 0; i < 12; i++) { // ring shooting outwards
                double a = Math.PI * 2.0 * i / 12.0;
                double dx = Math.cos(a);
                double dz = Math.sin(a);
                level.sendParticles(sp, bits, true, x + dx * 0.5, y, z + dz * 0.5, 0, dx * k, 0.18, dz * k, 1.0);
                level.sendParticles(sp, ParticleTypes.POOF, true, x + dx * 0.5, y, z + dz * 0.5, 0, dx * k * 0.6, 0.08, dz * k * 0.6, 1.0);
            }
        }
        var sound = ground.getSoundType();
        level.playSound(null, x, y, z, sound.getBreakSound(), SoundSource.PLAYERS, 1.6F, 0.55F);
        level.playSound(null, x, y, z, sound.getFallSound(), SoundSource.PLAYERS, 1.6F, 0.6F);
    }
}
