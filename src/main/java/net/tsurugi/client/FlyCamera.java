package net.tsurugi.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.tsurugi.TsurugiMod;
import net.tsurugi.suit.TsurugiSuit;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tsurugi.net.Packets;

/**
 * Free flight camera. While flying, mouse up/down turns the camera through a full 360 degrees (loops), and the
 * Outside flight nothing changes. (The scroll wheel used to roll the camera; it now switches sword stance.)
 *
 * The player entity keeps a normal, clamped look (so aiming, thrust, bullets and slashes still point where the
 * camera points): past straight up/down the entity holds the mirrored look (yaw + 180, pitch 180 - p) and the
 * camera/body are drawn with the true values.
 */
@EventBusSubscriber(modid = TsurugiMod.MOD_ID, value = Dist.CLIENT)
public final class FlyCamera {
    private static final float ROLL_PER_NOTCH = 15.0F;
    private static final float ROLL_RETURN_PER_TICK = 2.5F;
    private static final int ROLL_IDLE_TICKS = 8;

    private static boolean active = false;
    /** true pitch, wrapped to (-180, 180]; positive = looking down */
    private static double pitch = 0;
    /** |pitch| > 90: the entity holds the mirrored look */
    private static boolean flipped = false;
    private static float lastFolded = 0;
    private static float roll = 0;
    private static float rollO = 0;
    private static int idle = 0;
    private static boolean posed = false;
    private static boolean posedLocal = false;

    private FlyCamera() {}

    public static boolean isActive() {
        return active;
    }

    /** Camera roll in degrees for the current frame (0 when not flying). */
    public static float rollDegrees(float partial) {
        return active ? Mth.lerp(partial, rollO, roll) : 0.0F;
    }

    /** Once per client tick. {@code fly} = suited, powered, airborne and boosting or gliding. */
    public static void tick(LocalPlayer p, boolean fly) {
        if (fly && !active) {
            active = true;
            pitch = p.getXRot();
            flipped = false;
            lastFolded = p.getXRot();
            roll = 0;
            rollO = 0;
            idle = 0;
            return;
        }
        if (!fly) {
            if (active) {
                p.setXRot(lastFolded);
                p.xRotO = lastFolded;
                PacketDistributor.sendToServer(new Packets.Orient(0.0F, 0.0F, false));
            }
            active = false;
            flipped = false;
            roll = 0;
            rollO = 0;
            return;
        }
        rollO = roll;
        if (p.tickCount % 2 == 0) PacketDistributor.sendToServer(new Packets.Orient((float) pitch, wrapRoll(), true));
        p.setXRot(lastFolded); // game logic (aiming, thrust, packets) sees the real look; zeroed again below
        p.xRotO = lastFolded;
        if (++idle > ROLL_IDLE_TICKS) {
            float target = Math.round(roll / 360.0F) * 360.0F;
            roll += Mth.clamp(target - roll, -ROLL_RETURN_PER_TICK, ROLL_RETURN_PER_TICK);
            if (Math.abs(target - roll) < 0.001F) { // arrived: wrap so the numbers never grow
                roll -= target;
                rollO -= target;
            }
        }
    }

    /** Called at the very end of the tick: park the pitch at 0 so the next frame's mouse input is never clamped. */
    public static void endTick(LocalPlayer p) {
        if (!active) return;
        p.setXRot(0.0F);
        p.xRotO = 0.0F;
    }

    private static float wrapRoll() {
        return Mth.wrapDegrees(roll);
    }

    private static double wrap(double d) {
        d = d % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d <= -180.0) d += 360.0;
        return d;
    }

    /** Start of a tick: game logic must see the real (folded) look. */
    @SubscribeEvent
    public static void onTickPre(ClientTickEvent.Pre e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (active && p != null) {
            p.setXRot(lastFolded);
            p.xRotO = lastFolded;
        }
    }

    /** After everything else has run this tick: park the pitch at 0 again. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTickPost(ClientTickEvent.Post e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) endTick(p);
    }

    /** Last in line, so no other camera change (mods, vanilla effects) can override the flight camera. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!active || p == null) return;
        boolean was = flipped;
        // between ticks the entity pitch rests at 0, so this is exactly the mouse movement of this frame
        double delta = p.getXRot();
        // A server correction (hitting a ceiling or floor at speed) sets the entity pitch to the server's copy of
        // the last look we sent, which is exactly lastFolded. That is not mouse movement: ignore it.
        // The server's copy can be a tick or two stale (it rolls you back every tick while you are jammed against a
        // ceiling), so allow a few degrees of slack. Real mouse movement in one frame is never that close to the
        // exact pitch we are holding.
        if (Math.abs(lastFolded) > 30.0F && Math.abs(delta - lastFolded) < 6.0) delta = 0.0;
        p.setXRot(0.0F);
        p.xRotO = 0.0F;
        if (delta != 0.0) {
            pitch = wrap(pitch + delta);
            boolean f = Math.abs(pitch) > 90.0;
            float folded = f ? (float) (Math.signum(pitch) * 180.0 - pitch) : (float) pitch;
            if (f != flipped) {
                flipped = f;
                p.setYRot(p.getYRot() + 180.0F);
                p.yRotO += 180.0F;
                p.yBodyRot += 180.0F;
                p.yBodyRotO += 180.0F;
                p.yHeadRot += 180.0F;
                p.yHeadRotO += 180.0F;
            }
            lastFolded = folded;
        }
        // the camera was set up from the entity before this flip, so undo the old mirror yaw
        e.setYaw(e.getYaw() - (was ? 180.0F : 0.0F));
        e.setPitch(mc.options.getCameraType().isMirrored() ? (float) -pitch : (float) pitch);
        e.setRoll(rollDegrees((float) e.getPartialTick()));
    }

    /** The body leans and rolls with the camera (own player from local state, other players from the server). */
    @SubscribeEvent
    public static void onPlayerPre(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        float partial = (float) e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        if (p == Minecraft.getInstance().player) {
            if (!active) return;
            p.setXRot(lastFolded); // head follows the look while the body is drawn
            p.xRotO = lastFolded;
            calm(p);
            pose(ps, p, partial, p.getYRot(), lastFolded, Mth.lerp(partial, rollO, roll) + (flipped ? 180.0F : 0.0F));
            posed = true;
            posedLocal = true;
        } else {
            ClientOrient.State st = ClientOrient.get(p.getId());
            if (st == null) return;
            calm(p);
            float pf = Mth.lerp(partial, p.xRotO, p.getXRot());
            float yaw = Mth.rotLerp(partial, p.yRotO, p.getYRot());
            pose(ps, p, partial, yaw, pf, st.shownRoll + (Math.abs(st.pitch) > 90.0F ? 180.0F : 0.0F));
            posed = true;
            posedLocal = false;
        }
    }

    /**
     * While flying the body always faces where the camera looks (vanilla turns it towards the movement direction,
     * which can be 90 degrees off), and the limbs don't swing like a swimmer or runner.
     */
    private static void calm(Player p) {
        p.yBodyRot = p.getYRot();
        p.yBodyRotO = p.yRotO;
        p.yHeadRot = p.getYRot();
        p.yHeadRotO = p.yRotO;
        p.walkAnimation.update(0.0F, 1.0F);
        p.walkAnimation.update(0.0F, 1.0F);
        clearSwim(p);
    }

    private static java.lang.reflect.Field swimNow;
    private static java.lang.reflect.Field swimOld;

    /**
     * Vanilla draws the swim pose (stroking arms, face-down lean) while its "swim amount" is above zero. Something
     * keeps nudging that up during flight, so it is zeroed each frame before the model is set up. The two fields are
     * found by name, or (names differ between mappings) by matching their current values.
     */
    private static void clearSwim(Player p) {
        float now = p.getSwimAmount(1.0F);
        float old = p.getSwimAmount(0.0F);
        if (now == 0.0F && old == 0.0F) return;
        try {
            if (swimNow == null) {
                for (java.lang.reflect.Field f : net.minecraft.world.entity.LivingEntity.class.getDeclaredFields()) {
                    if (f.getType() != float.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    float v = f.getFloat(p);
                    if (f.getName().equals("swimAmount")) swimNow = f;
                    else if (f.getName().equals("swimAmountO")) swimOld = f;
                    else if (swimNow == null && swimOld == null && now > 0.0F && now < 1.0F && old != now && v == now) {
                        swimNow = f; // value match; the old value sits in the field declared next to it
                    }
                }
                if (swimNow != null && swimOld == null) {
                    java.lang.reflect.Field[] all = net.minecraft.world.entity.LivingEntity.class.getDeclaredFields();
                    for (int i = 0; i < all.length; i++) {
                        if (all[i] == swimNow && i > 0 && all[i - 1].getType() == float.class) {
                            all[i - 1].setAccessible(true);
                            if (all[i - 1].getFloat(p) == old) swimOld = all[i - 1];
                        }
                    }
                }
            }
            if (swimNow != null) swimNow.setFloat(p, 0.0F);
            if (swimOld != null) swimOld.setFloat(p, 0.0F);
        } catch (Exception | LinkageError ex) {
            // cannot reach the fields: the swim pose cannot be removed on this setup
        }
    }

    private static void pose(PoseStack ps, Player p, float partial, float yaw, float pf, float rollDeg) {
        ps.pushPose();
        double yr = Math.toRadians(yaw);
        double pr = Math.toRadians(pf);
        float lx = (float) (-Math.sin(yr) * Math.cos(pr));
        float ly = (float) -Math.sin(pr);
        float lz = (float) (Math.cos(yr) * Math.cos(pr));
        // the drawn body's middle sits on the middle of the small flight hitbox
        ps.translate(0.0, Flight.BOX_CENTER, 0.0);
        ps.mulPose(new Quaternionf().rotationAxis((float) Math.toRadians(rollDeg), lx, ly, lz));
        // lean the body towards where you look (the suit's own flight pose; vanilla's elytra pose is not used)
        ps.mulPose(new Quaternionf().rotationAxis((float) Math.toRadians(90.0F + pf),
                (float) Math.cos(yr), 0.0F, (float) Math.sin(yr)));
        ps.translate(0.0, -Flight.MODEL_CENTER, 0.0);
        // Vanilla's own swim pose (a fixed face-down lean, whatever the pitch) is drawn after this and would be
        // added on top of the lean above. Undo exactly that rotation, so only the suit's lean remains.
        float swim = p.getSwimAmount(partial);
        if (swim > 0.0F) {
            float bodyYaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot);
            Quaternionf qy = new Quaternionf().rotationY((float) Math.toRadians(180.0F - bodyYaw));
            org.joml.Vector3f ax = qy.transform(new org.joml.Vector3f(1.0F, 0.0F, 0.0F));
            ps.mulPose(new Quaternionf().rotationAxis((float) Math.toRadians(90.0F * swim), ax.x, ax.y, ax.z));
        }
    }

    @SubscribeEvent
    public static void onPlayerPost(RenderPlayerEvent.Post e) {
        if (posed) {
            if (posedLocal) {
                e.getEntity().setXRot(0.0F);
                e.getEntity().xRotO = 0.0F;
            }
            e.getPoseStack().popPose();
            posed = false;
        }
    }
}
