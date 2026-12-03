package net.tsurugi.suit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.tsurugi.item.TsurugiBladeItem;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tsurugi.net.Packets;

/**
 * Sword stances. Freestyle: no buffs. Jodan: +20 on downward strikes while flying. Gedan: +20 on upward strikes
 * while flying. Chudan: no normal swing at all; while boosting, a long narrow thrust hitbox in front of you hurts
 * whatever it runs into, continuously.
 */
public final class Stances {
    public static final int FREESTYLE = 0;
    public static final int JODAN = 1;
    public static final int CHUDAN = 2;
    public static final int GEDAN = 3;
    /** Extra damage of jodan (looking down) and gedan (looking up) strikes. */
    public static final float BONUS = 20.0F;
    /** The look direction (y component) beyond which a strike counts as downward / upward. */
    public static final double STRIKE_SLOPE = 0.3;
    /** The chudan thrust: long (blocks) and a lot narrower than the slash (which is 11 wide). */
    public static final double THRUST_REACH = 16.0;
    public static final double THRUST_RADIUS = 0.9;
    /** Ticks before the thrust can hurt the same target again. */
    public static final int THRUST_INTERVAL = 6;
    /** Jodan / gedan: how far above / below you the slash can reach, and how far ahead and to the side of you. */
    public static final double VERT_REACH = 8.0;
    public static final double VERT_HORIZ = 6.0;
    public static final double VERT_SIDE = 3.0;

    private static final Map<UUID, Integer> STANCE = new ConcurrentHashMap<>();
    private static final Map<Long, Long> HITS = new HashMap<>();

    private Stances() {}

    public static int get(Player p) {
        return STANCE.getOrDefault(p.getUUID(), FREESTYLE);
    }

    public static void set(ServerPlayer p, int id) {
        int v = Mth.clamp(id, FREESTYLE, GEDAN);
        Integer old = STANCE.put(p.getUUID(), v);
        if (old == null ? v != FREESTYLE : old != v) {
            PacketDistributor.sendToPlayersTrackingEntity(p, new Packets.StanceSync(p.getId(), v));
        }
    }

    /** Tells a player who has just started to see {@code target} which stance it is in. */
    public static void sendTo(ServerPlayer viewer, ServerPlayer target) {
        int s = get(target);
        if (s != FREESTYLE) {
            PacketDistributor.sendToPlayer(viewer, new Packets.StanceSync(target.getId(), s));
        }
    }

    /** Jodan reaches up, gedan reaches down: targets in a column in front of you, beyond the normal slash plane. */
    public static boolean inVerticalReach(Player p, LivingEntity t, Vec3 eye, double pad) {
        int s = get(p);
        if (s != JODAN && s != GEDAN) return false;
        Vec3 c = t.getBoundingBox().getCenter().subtract(eye);
        boolean inY = s == JODAN ? (c.y >= -pad && c.y <= VERT_REACH + pad) : (c.y <= pad && c.y >= -VERT_REACH - pad);
        if (!inY) return false;
        Vec3 look = p.getLookAngle();
        double lh = Math.sqrt(look.x * look.x + look.z * look.z);
        double fx = lh > 1.0E-4 ? look.x / lh : -Mth.sin(p.getYRot() * Mth.DEG_TO_RAD);
        double fz = lh > 1.0E-4 ? look.z / lh : Mth.cos(p.getYRot() * Mth.DEG_TO_RAD);
        double ahead = c.x * fx + c.z * fz;
        double side = c.x * fz - c.z * fx;
        return ahead >= -pad && ahead <= VERT_HORIZ + pad && Math.abs(side) <= VERT_SIDE + pad;
    }

    public static void forget(UUID id) {
        STANCE.remove(id);
    }

    /** Extra damage this stance adds to a strike made while flying, looking along {@code lookY}. */
    public static float bonus(Player p, double lookY) {
        int s = get(p);
        if (s == JODAN && lookY < -STRIKE_SLOPE) return BONUS;
        if (s == GEDAN && lookY > STRIKE_SLOPE) return BONUS;
        return 0.0F;
    }

    /** Every tick, from the suit tick. */
    public static void tick(ServerPlayer p) {
        if (get(p) != CHUDAN || !TsurugiSuit.isPiloting(p) || !TsurugiSuit.hasPower(p)) return;
        if (!(p.getMainHandItem().getItem() instanceof TsurugiBladeItem) || !SuitEvents.isBoosting(p)) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        float dmg = SlashHandler.speedDamage(p);
        AABB area = new AABB(eye, eye.add(look.scale(THRUST_REACH))).inflate(THRUST_RADIUS + 2.0);
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (t == p || !t.isAlive() || t.isSpectator() || t instanceof ArmorStand) continue;
            if (t.isAlliedTo(p) || (t instanceof TamableAnimal ta && ta.isOwnedBy(p))) continue;
            Vec3 c = t.getBoundingBox().getCenter().subtract(eye);
            double a = c.dot(look);
            double pad = Math.max(t.getBbWidth(), t.getBbHeight()) * 0.5 + 0.2;
            if (a < -pad || a > THRUST_REACH + pad) continue;
            if (c.subtract(look.scale(a)).length() > THRUST_RADIUS + pad) continue;
            long key = ((long) p.getId() << 32) | (t.getId() & 0xFFFFFFFFL);
            Long last = HITS.get(key);
            if (last != null && now - last < THRUST_INTERVAL) continue;
            HITS.put(key, now);
            if (t.hurt(level.damageSources().playerAttack(p), dmg)) {
                t.knockback(0.6, Mth.sin(p.getYRot() * Mth.DEG_TO_RAD), -Mth.cos(p.getYRot() * Mth.DEG_TO_RAD));
                level.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + t.getBbHeight() * 0.5, t.getZ(), 6, 0.2, 0.2, 0.2, 0.2);
            }
        }
        if (now % 2 == 0) {
            Vec3 tip = eye.add(look.scale(3.0));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 2, 0.1, 0.1, 0.1, 0.02);
        }
        if (now % 100 == 0) HITS.values().removeIf(v -> now - v > 100);
    }
}
