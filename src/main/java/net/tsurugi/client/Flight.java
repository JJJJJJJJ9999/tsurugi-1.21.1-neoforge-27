package net.tsurugi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.player.Input;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tsurugi.TsurugiMod;
import net.tsurugi.net.Packets;
import net.tsurugi.suit.TsurugiSuit;

/**
 * The Tsurugi's own flight. It does NOT use the vanilla elytra / fall-flying state at all (no elytra pose, no
 * hitbox change, no vanilla glide checks), so nothing in vanilla can fight it. It only borrows the elytra's
 * physics: dive to gain speed, pull up to turn speed into height, drag, gravity.
 *
 * The client runs the physics (like normal player movement) and tells the server when flight starts; the server
 * ends it again on landing / water / no power.
 */
@EventBusSubscriber(modid = TsurugiMod.MOD_ID, value = Dist.CLIENT)
public final class Flight {
    private static final double BOOST_ACCEL = 0.1;
    /** Thruster cruising speed, blocks per tick (1.4 = 28 blocks/s, about 1.75 chunks/s). */
    private static final double BOOST_SPEED = 1.4;
    /** Top speed in any dive, blocks per tick (2.5 = 50 blocks/s). Lower these if chunks still can't keep up. */
    private static final double MAX_SPEED = 2.5;
    /** Straight-into-the-ground speed (blocks/tick) from which touching down is a crash. */
    private static final double CRASH_SPEED = 1.0;
    /** Boosting straight up is this much slower (0.5 = half speed): you are fighting gravity. Scales with the angle. */
    private static final double ASCENT_PENALTY = 0.5;
    /** Boosting straight down is this much faster (0.75 = 1.75x, which is about the dive top speed). */
    private static final double DESCENT_BONUS = 0.75;

    /**
     * While flying the suit uses the small 0.6 x 0.6 hitbox (vanilla's FALL_FLYING pose, set on its own without the
     * elytra flag), so you fit through 1-wide shafts. The server sets the same pose, so both sides agree.
     */
    public static final double BOX_CENTER = 0.3 * TsurugiSuit.MODEL_SCALE;
    /** Height of the middle of the drawn (1.2x) player model above its feet. */
    public static final double MODEL_CENTER = 0.9 * TsurugiSuit.MODEL_SCALE;

    /** Where the head (camera) is above the entity's origin while flying. */
    public static final double EYE = 0.4 * TsurugiSuit.MODEL_SCALE;
    /** The only part of you that collides while flying: a head-sized box around the camera. */
    private static final double HEAD_HALF_WIDTH = 0.38;
    private static final double HEAD_HALF_HEIGHT = 0.25;

    /** Chase assist: how far away a target can be and still count as "under the crosshair" (blocks). */
    private static final double CHASE_RANGE = 200.0;
    /** cos of the largest angle between your view and the target for the crosshair to count as near it (about 30 degrees). */
    private static final double CHASE_COS = 0.866;
    /** While chasing, thruster and top speed are this many times the normal ones. */
    private static final double CHASE_MULTIPLIER = 1.75;
    /** Stays on for a few ticks after the target drifts out of the crosshair or stops moving away (no flicker). */
    private static final int CHASE_HOLD = 10;
    private static int chaseHold = 0;

    private static boolean flying = false;
    /** the head box was stopped vertically last tick */
    private static boolean yHit = false;
    /** the head box landed on something below while moving down */
    private static boolean grounded = false;
    private static boolean fresh = false;
    private static boolean boosting = false;
    private static int cooldown = 0;

    private Flight() {}

    public static boolean isFlying() {
        return flying;
    }

    /** Is this player flying, as seen from this client? */
    public static boolean isFlying(Entity e) {
        if (e == Minecraft.getInstance().player) return flying;
        return ClientOrient.isFlying(e.getId());
    }

    public static void setBoosting(boolean on) {
        boosting = on;
    }

    private static boolean canFly(LocalPlayer p) {
        return TsurugiSuit.isPiloting(p) && TsurugiSuit.hasPower(p) && (!p.onGround() || boosting) && !p.isInWater()
                && !p.isPassenger() && !p.onClimbable() && !p.getAbilities().flying
                && !p.hasEffect(MobEffects.LEVITATION);
    }

    /** Once per client tick: start flight on a second jump or the boost key while airborne; end it on landing etc. */
    public static void update(LocalPlayer p, boolean jumpEdge, boolean wantBoost) {
        if (cooldown > 0) cooldown--;
        boolean can = canFly(p);
        if (flying && (!can || (grounded && !boosting))) {
            flying = false; // landed (touching down while boosting does not end flight: you skim along the ground)
        } else if (flying && p.tickCount % 10 == 0) {
            PacketDistributor.sendToServer(new Packets.Glide()); // keeps the server's copy of the state alive
        } else if (!flying && can && cooldown == 0 && (jumpEdge || wantBoost)) {
            flying = true;
            fresh = true;
            grounded = false;
            yHit = false;
            cooldown = 5;
            PacketDistributor.sendToServer(new Packets.Glide());
        }
    }

    /**
     * Chase assist: true while a target is moving away from you and you are aiming at it. With a lock-on that is
     * the locked entity, and it only has to be on screen; without one it is a player near the crosshair. Then you fly
     * CHASE_MULTIPLIER times faster so you can catch up; otherwise your speed is the normal one.
     */
    private static boolean chasing(LocalPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        boolean on = false;
        Entity lk = LockOn.target();
        if (lk != null) {
            Vec3 c = lk.getBoundingBox().getCenter();
            Vec3 to = c.subtract(eye);
            if (to.length() > 2.0 && ThreatOverlay.onScreen(c)) {
                Vec3 vel = new Vec3(lk.getX() - lk.xo, lk.getY() - lk.yo, lk.getZ() - lk.zo);
                on = vel.dot(to.normalize()) > 0.05;
            }
        } else {
            for (net.minecraft.world.entity.player.Player o : p.level().players()) {
                if (o == p || o.isSpectator() || !o.isAlive()) continue;
                Vec3 to = o.getBoundingBox().getCenter().subtract(eye);
                double d = to.length();
                if (d < 2.0 || d > CHASE_RANGE) continue;
                if (to.dot(look) / d < CHASE_COS) continue;
                Vec3 vel = new Vec3(o.getX() - o.xo, o.getY() - o.yo, o.getZ() - o.zo);
                if (vel.dot(to.normalize()) > 0.05) {
                    on = true;
                    break;
                }
            }
        }
        if (on) chaseHold = CHASE_HOLD;
        else if (chaseHold > 0) chaseHold--;
        return chaseHold > 0;
    }

    public static void reset() {
        chaseHold = 0;
        flying = false;
        boosting = false;
    }

    /** Start of the local player's tick: set the velocity vanilla will then move us by. */
    private static void step(LocalPlayer p) {
        if (!flying) return;
        double mult = chasing(p) ? CHASE_MULTIPLIER : 1.0;
        double boostSpeed = BOOST_SPEED * mult;
        double maxSpeed = MAX_SPEED * mult;
        Vec3 act = p.getDeltaMovement();
        double vx;
        double vy;
        double vz;
        if (fresh) {
            vx = act.x;
            vy = act.y;
            vz = act.z;
            fresh = false;
        } else {
            // undo what vanilla's own air friction and gravity did to last tick's velocity (collisions stay zeroed)
            vx = act.x / 0.91;
            vz = act.z / 0.91;
            vy = yHit ? 0.0 : act.y / 0.98 + 0.08;
        }
        // elytra drag
        vx *= 0.99;
        vy *= 0.98;
        vz *= 0.99;

        // elytra lift / dive physics
        Vec3 look = p.getLookAngle();
        double pitch = p.getXRot() * Mth.DEG_TO_RAD;
        double hLook = Math.sqrt(look.x * look.x + look.z * look.z);
        double hSpeed = Math.sqrt(vx * vx + vz * vz);
        double cos2 = Mth.square(Math.cos(pitch));
        vy += 0.08 * (-1.0 + cos2 * 0.75);
        if (vy < 0.0 && hLook > 0.0) {
            double d = vy * -0.1 * cos2;
            vx += look.x * d / hLook;
            vy += d;
            vz += look.z * d / hLook;
        }
        // (no free elytra zoom-climb while the thrusters are on: climbing is then paced by the thrusters below)
        if (pitch < 0.0 && hLook > 0.0 && !(boosting && TsurugiSuit.hasPower(p))) {
            double d = hSpeed * -Math.sin(pitch) * 0.04;
            vx += -look.x * d / hLook;
            vy += d * 3.2;
            vz += -look.z * d / hLook;
        }
        if (hLook > 0.0) {
            vx += (look.x / hLook * hSpeed - vx) * 0.1;
            vz += (look.z / hLook * hSpeed - vz) * 0.1;
        }

        // thrusters: push along the view until you are doing BOOST_SPEED that way (a dive can already be faster)
        if (boosting && TsurugiSuit.hasPower(p)) {
            // level flight is the normal speed; climbing is slower the steeper it is, diving is faster
            double sinP = look.y;
            double dirFactor = sinP >= 0.0 ? 1.0 - ASCENT_PENALTY * sinP : 1.0 - DESCENT_BONUS * sinP;
            double target = boostSpeed * dirFactor;
            double along = vx * look.x + vy * look.y + vz * look.z;
            double before = Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (along < target) {
                double a = Math.min(BOOST_ACCEL, target - along);
                vx += look.x * a;
                vy += look.y * a;
                vz += look.z * a;
                // the thrusters only steer/add speed, they never take away speed you already had (e.g. from a dive)
                double now = Math.sqrt(vx * vx + vy * vy + vz * vz);
                if (now < before && now > 1.0E-6) {
                    double k = before / now;
                    vx *= k;
                    vy *= k;
                    vz *= k;
                }
            } else if (before > target * 1.05) {
                // already carrying more than the thrusters' own speed (a dive): keep adding thrust on top of it, up to the max speed
                // looking up that is only the slow climbing thrust, so a dive's speed is kept and the climb stays gentle
                double t = BOOST_ACCEL * (sinP > 0.0 ? dirFactor * 0.5 : 1.0);
                vx += look.x * t;
                vy += look.y * t;
                vz += look.z * t;
            }
        }

        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (len > maxSpeed) {
            double s = maxSpeed / len;
            vx *= s;
            vy *= s;
            vz *= s;
        }

        // Only the head collides. The rest of the body passes through blocks (noPhysics), so uneven walls can't
        // snag you; the server skips its own collision check for you too while you fly.
        p.noPhysics = true;
        p.setOnGround(false);
        Vec3 want = new Vec3(vx, vy, vz);
        double ex = p.getX();
        double ez = p.getZ();
        // from the entity's origin up to just above the camera, so landing never leaves your feet inside the floor
        AABB head = new AABB(ex - HEAD_HALF_WIDTH, p.getY(), ez - HEAD_HALF_WIDTH,
                ex + HEAD_HALF_WIDTH, p.getY() + EYE + HEAD_HALF_HEIGHT, ez + HEAD_HALF_WIDTH);
        Vec3 allowed = Entity.collideBoundingBox(p, want, head, p.level(), List.of());
        yHit = Math.abs(allowed.y - want.y) > 1.0E-7;
        grounded = yHit && want.y < 0.0;
        if (grounded && -want.y >= CRASH_SPEED) {
            // crash landing: stop dead, end flight, and let the server do the damage and the dust
            PacketDistributor.sendToServer(new Packets.Crash((float) -want.y));
            flying = false;
            cooldown = 25;
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0.0F;
            return;
        }
        p.setDeltaMovement(allowed);
        p.fallDistance = 0.0F;
    }

    /** After vanilla has picked this tick's pose, keep the small flight hitbox. */
    @SubscribeEvent
    public static void onPlayerTickPost(PlayerTickEvent.Post e) {
        if (flying && e.getEntity() instanceof LocalPlayer p && p == Minecraft.getInstance().player) {
            p.setPose(Pose.FALL_FLYING);
        }
    }

    /** No air steering with WASD while flying (like an elytra); the view steers. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent e) {
        if (!flying) return;
        Input in = e.getInput();
        in.forwardImpulse = 0.0F;
        in.leftImpulse = 0.0F;
        in.up = false;
        in.down = false;
        in.left = false;
        in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
        // runs after vanilla reset noPhysics for this tick and before it moves us
        if (e.getEntity() instanceof LocalPlayer p && p == Minecraft.getInstance().player) step(p);
    }
}
