package net.tsurugi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.tsurugi.suit.TsurugiSuit;

/**
 * Lock-on. L locks the entity (or player) closest to the crosshair, if one is within about 30 degrees of it;
 * L with nothing in that cone drops the lock. The locked entity's ESP box turns white, the middle of the HUD points
 * at it, and chasing it as it flies away no longer needs the crosshair on it, only for it to be on screen.
 */
public final class LockOn {
    /** cos of 30 degrees. */
    public static final double CONE_COS = 0.866;
    public static final double RANGE = 160.0;
    private static final double DROP_RANGE = 300.0;
    private static int targetId = -1;

    private LockOn() {}

    /** The locked entity, or null (also when it died, left, or the lock was dropped). */
    public static Entity target() {
        if (targetId < 0) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Entity e = mc.level.getEntity(targetId);
        return e != null && e.isAlive() ? e : null;
    }

    public static void clear() {
        targetId = -1;
    }

    /** The L key. */
    public static void press(LocalPlayer p) {
        Entity best = pick(p);
        if (best == null) {
            if (targetId >= 0) {
                targetId = -1;
                p.displayClientMessage(Component.translatable("msg.tsurugi.lock.off"), true);
            } else {
                p.displayClientMessage(Component.translatable("msg.tsurugi.lock.none"), true);
            }
        } else {
            targetId = best.getId();
            p.displayClientMessage(Component.translatable("msg.tsurugi.lock.on", best.getName()), true);
        }
    }

    private static Entity pick(LocalPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Entity best = null;
        double bestCos = CONE_COS;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == p || !(e instanceof LivingEntity) || !e.isAlive() || e.isSpectator()) continue;
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d < 1.0 || d > RANGE) continue;
            double c = to.dot(look) / d;
            if (c > bestCos) {
                bestCos = c;
                best = e;
            }
        }
        return best;
    }

    /** Once per client tick: drop the lock when it can no longer hold. */
    public static void tick(LocalPlayer p) {
        if (targetId < 0) return;
        Entity t = target();
        if (!TsurugiSuit.isPiloting(p) || t == null || t.distanceTo(p) > DROP_RANGE) targetId = -1;
    }
}
