package net.tsurugi.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.tsurugi.suit.TsurugiSuit;

/**
 * The suit's flight HUD: altitude ladder (left), speed ladder (right), pitch ladder, heading strip, power readout and
 * a reticle. The reticle sways against camera movement and eases back to the middle; with a lock-on it moves to
 * the target instead (clamped to the screen edge when it is off screen, and pointing down when it is behind you).
 */
public final class Hud {
    private static final int COL = 0xFFB4E61E;
    private static final int DIM = 0xFF6E9614;
    private static final int TEAL = 0xFF2FA89A;
    private static final int WHITE = 0xFFFFFFFF;
    /** Pixels of reticle sway per degree of camera movement, the cap, and how fast it returns (per second). */
    private static final float SWAY_GAIN = 5.0F;
    private static final float SWAY_MAX = 70.0F;
    private static final float SWAY_RETURN = 7.0F;
    /** The whole UI sits this many pixels above the middle of the screen. */
    private static final int LIFT = 18;
    private static final String[] CARDINAL = {"\u5317", "\u6771", "\u5357", "\u897f"}; // N E S W

    private static float lastYaw;
    private static float lastPitch;
    private static boolean haveLast = false;
    private static float swayX;
    private static float swayY;
    private static float markX;
    private static float markY;
    private static boolean haveMark = false;
    private static long lastNs;
    private static double speed;

    private Hud() {}

    public static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !TsurugiSuit.isPiloting(p)) {
            haveLast = false;
            haveMark = false;
            return;
        }
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int cx = w / 2;
        int cy = h / 2 - LIFT;
        Font font = mc.font;
        Camera cam = mc.gameRenderer.getMainCamera();
        float yaw = cam.getYRot();
        float pitch = cam.getXRot();

        long now = System.nanoTime();
        float dt = haveLast ? Mth.clamp((now - lastNs) / 1.0E9F, 0.0F, 0.1F) : 0.0F;
        lastNs = now;
        if (haveLast) {
            swayX -= Mth.wrapDegrees(yaw - lastYaw) * SWAY_GAIN;
            swayY -= Mth.wrapDegrees(pitch - lastPitch) * SWAY_GAIN;
        }
        haveLast = true;
        lastYaw = yaw;
        lastPitch = pitch;
        float k = (float) Math.exp(-SWAY_RETURN * dt);
        swayX = Mth.clamp(swayX * k, -SWAY_MAX, SWAY_MAX);
        swayY = Mth.clamp(swayY * k, -SWAY_MAX, SWAY_MAX);

        double raw = Math.sqrt(Mth.square(p.getX() - p.xo) + Mth.square(p.getY() - p.yo) + Mth.square(p.getZ() - p.zo)) * 20.0;
        speed = speed * 0.7 + raw * 0.3;

        // ---- reticle position ----
        float tx = cx + swayX;
        float ty = h / 2.0F + swayY; // the reticle sits on the true screen centre; only the ladders are lifted
        boolean behind = false;
        Entity lk = LockOn.target();
        if (lk != null) {
            float[] sp = ThreatOverlay.screenPoint(lk.getBoundingBox().getCenter());
            if (sp == null) {
                behind = true;
                tx = cx;
                ty = h * 0.80F;
            } else {
                tx = Mth.clamp(sp[0], 40.0F, w - 40.0F);
                ty = Mth.clamp(sp[1], 40.0F, h - 60.0F);
            }
        }
        if (!haveMark) {
            markX = tx;
            markY = ty;
            haveMark = true;
        } else {
            float a = 1.0F - (float) Math.exp(-14.0F * dt);
            markX += (tx - markX) * a;
            markY += (ty - markY) * a;
        }
        reticle(g, Math.round(markX), Math.round(markY), behind, lk != null);
        if (lk != null) {
            String s = lk.getName().getString() + "  " + Math.round(lk.distanceTo(p)) + "m";
            g.drawCenteredString(font, s, Math.round(markX), Math.round(markY) + (behind ? 38 : 22), WHITE);
            g.drawCenteredString(font, "LOCK", cx, 18, WHITE);
        }

        // ---- ladders ----
        int half = Math.min(110, h / 2 - 40);
        ladder(g, font, Math.round(w * 0.20F), cy, p.getY(), 5.0, 3.0, 2, 1, half);
        ladder(g, font, Math.round(w * 0.80F), cy, speed, 5.0, 3.0, 2, -1, half);
        int px = Math.round(w * 0.68F);
        int pHalf = Math.min(70, half);
        ladder(g, font, px, cy, -pitch, 5.0, 3.5, 2, -1, pHalf);
        box(g, px - 22, cy - pHalf - 14, '+');
        box(g, px - 22, cy + pHalf + 5, '-');

        // ---- heading strip ----
        double heading = Mth.wrapDegrees(yaw + 180.0F);
        if (heading < 0) heading += 360.0;
        int sy = h - 46;
        int sHalf = 130;
        g.fill(cx - sHalf, sy, cx + sHalf, sy + 1, COL);
        int k0 = (int) Math.floor((heading - sHalf / 3.0) / 5.0);
        int k1 = (int) Math.ceil((heading + sHalf / 3.0) / 5.0);
        for (int i = k0; i <= k1; i++) {
            double deg = i * 5.0;
            int x = (int) Math.round(cx + (deg - heading) * 3.0);
            if (x < cx - sHalf || x > cx + sHalf) continue;
            int norm = Math.floorMod(i * 5, 360);
            boolean card = norm % 90 == 0;
            g.fill(x, sy - (card ? 8 : norm % 15 == 0 ? 5 : 3), x + 1, sy, COL);
            if (card) g.drawCenteredString(font, CARDINAL[norm / 90], x, sy + 3, COL);
        }
        for (int i = 0; i < 4; i++) g.fill(cx - i, sy - 12 + i, cx + i + 1, sy - 11 + i, COL);

        // ---- power ----
        int food = p.getFoodData().getFoodLevel();
        String pw = "PWR " + (p.getAbilities().instabuild ? "--" : Integer.toString(food * 5)) + "%";
        int lx = Math.round(w * 0.20F) - 40;
        g.drawString(font, pw, lx, cy + half + 8, DIM, false);
        g.fill(lx, cy + half + 19, lx + 50, cy + half + 22, DIM);
        g.fill(lx + 1, cy + half + 20, lx + 1 + (p.getAbilities().instabuild ? 48 : food * 48 / 20), cy + half + 21, COL);
    }

    /** Does this screen rectangle overlap the reticle and its labels? (Used to keep sensor names off it.) */
    public static boolean overlapsReticle(int x1, int y1, int x2, int y2) {
        if (!haveMark) return false;
        return x2 >= markX - 56 && x1 <= markX + 56 && y2 >= markY - 20 && y1 <= markY + 52;
    }

    private static void reticle(GuiGraphics g, int x, int y, boolean behind, boolean locked) {
        int c = locked ? WHITE : COL;
        g.fill(x - 2, y - 2, x + 3, y + 3, c);
        g.fill(x, y - 14, x + 1, y - 4, c);
        g.fill(x - 26, y, x - 6, y + 1, c);
        g.fill(x + 7, y, x + 27, y + 1, c);
        // outlined wing triangles
        line(g, x - 48, y - 3, x - 26, y, c);
        line(g, x - 26, y, x - 48, y + 14, c);
        line(g, x - 48, y + 14, x - 48, y - 3, c);
        line(g, x + 48, y - 3, x + 27, y, c);
        line(g, x + 27, y, x + 48, y + 14, c);
        line(g, x + 48, y + 14, x + 48, y - 3, c);
        if (behind) { // chevron pointing down: the target is behind you
            line(g, x - 12, y + 18, x, y + 30, c);
            line(g, x, y + 30, x + 12, y + 18, c);
        }
    }

    /**
     * Vertical scale. {@code value} is at the middle; {@code tickDir} +1 draws ticks to the right of the line with
     * labels on its left, -1 the other way round.
     */
    private static void ladder(GuiGraphics g, Font f, int x, int cy, double value, double step, double ppu,
                               int labelEvery, int tickDir, int half) {
        g.fill(x, cy - half, x + 1, cy + half + 1, COL);
        int k0 = (int) Math.floor((value - half / ppu) / step);
        int k1 = (int) Math.ceil((value + half / ppu) / step);
        for (int k = k0; k <= k1; k++) {
            double v = k * step;
            int y = (int) Math.round(cy - (v - value) * ppu);
            if (y < cy - half || y > cy + half) continue;
            boolean major = k % labelEvery == 0;
            int len = major ? 12 : 6;
            if (tickDir > 0) g.fill(x + 1, y, x + 1 + len, y + 1, COL);
            else g.fill(x - len, y, x, y + 1, COL);
            if (major) {
                String s = Integer.toString((int) Math.round(v));
                if (tickDir > 0) g.drawString(f, s, x - 4 - f.width(s), y - 4, COL, false);
                else g.drawString(f, s, x + 5, y - 4, COL, false);
            }
        }
        // pointer at the value
        for (int i = 0; i < 5; i++) {
            if (tickDir > 0) g.fill(x - 18 - 5 + i, cy - 4 + i, x - 17 - 5 + i + 1, cy + 5 - i, DIM);
            else g.fill(x + 23 - i, cy - 4 + i, x + 24 - i + 1, cy + 5 - i, DIM);
        }
    }

    private static void box(GuiGraphics g, int x, int y, char c) {
        g.fill(x, y, x + 9, y + 9, TEAL);
        g.fill(x + 2, y + 4, x + 7, y + 5, 0xFF0A2A28);
        if (c == '+') g.fill(x + 4, y + 2, x + 5, y + 7, 0xFF0A2A28);
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            g.fill(x0, y0, x0 + 1, y0 + 1, c);
            if (x0 == x1 && y0 == y1) break;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }
}
