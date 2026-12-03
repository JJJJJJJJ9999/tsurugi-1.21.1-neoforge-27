package net.tsurugi.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The stance wheel (Y). Move the mouse to a sector and release Y (or click) to pick it: Jodan at the top, Chudan on
 * the right, Gedan at the bottom, Freestyle on the left. The game keeps running while it is open.
 */
public class StanceWheelScreen extends Screen {
    private static final String[] NAMES = {"Freestyle", "Jodan", "Chudan", "Gedan"};
    private static final String[] KANJI = {"\u81ea\u7531", "\u4e0a\u6bb5", "\u4e2d\u6bb5", "\u4e0b\u6bb5"};
    /** Stance in each sector, clockwise from the top. */
    private static final int[] ORDER = {Stance.JODAN, Stance.CHUDAN, Stance.GEDAN, Stance.FREESTYLE};
    private static final int INNER = 26;
    private static final int OUTER = 96;
    private static final int DEAD = 14;

    public StanceWheelScreen() {
        super(Component.translatable("key.tsurugi.wheel"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static int sectorOf(double dx, double dy) {
        double ang = Math.toDegrees(Math.atan2(dx, -dy)); // 0 = up, clockwise
        if (ang < 0) ang += 360.0;
        return ORDER[(int) (((ang + 45.0) % 360.0) / 90.0)];
    }

    private int hovered(double mx, double my) {
        double dx = mx - width / 2.0;
        double dy = my - height / 2.0;
        if (Math.hypot(dx, dy) < DEAD) return -1;
        return sectorOf(dx, dy);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int cx = width / 2;
        int cy = height / 2;
        int hov = hovered(mx, my);
        // one fill per horizontal span instead of one per pixel block (the old version was thousands of fills a frame)
        for (int y = -OUTER; y < OUTER; y++) {
            double yy = y + 0.5;
            double xo = Math.sqrt(OUTER * OUTER - yy * yy);
            double xi = Math.abs(yy) < INNER ? Math.sqrt(INNER * INNER - yy * yy) : 0.0;
            double ay = Math.abs(yy);
            int vert = yy < 0 ? Stance.JODAN : Stance.GEDAN;
            // left, top/bottom and right regions, split on the diagonals (1.5 px gap)
            span(g, cx, cy + y, -xo, -Math.max(xi, ay + 1.5), Stance.FREESTYLE, hov);
            span(g, cx, cy + y, Math.max(xi, ay + 1.5), xo, Stance.CHUDAN, hov);
            double vo = Math.min(xo, ay - 1.5);
            if (vo > 0) {
                if (xi > 0) {
                    span(g, cx, cy + y, -vo, -xi, vert, hov);
                    span(g, cx, cy + y, xi, vo, vert, hov);
                } else {
                    span(g, cx, cy + y, -vo, vo, vert, hov);
                }
            }
        }
        int mid = (INNER + OUTER) / 2;
        int[][] pos = {{0, -mid}, {mid, 0}, {0, mid}, {-mid, 0}};
        for (int i = 0; i < 4; i++) {
            int id = ORDER[i];
            int col = id == hov ? 0xFF0A1204 : 0xFFE6F5B0;
            g.drawCenteredString(font, KANJI[id], cx + pos[i][0], cy + pos[i][1] - 10, col);
            g.drawCenteredString(font, NAMES[id], cx + pos[i][0], cy + pos[i][1] + 2, col);
        }
        g.drawCenteredString(font, NAMES[hov >= 0 ? hov : Stance.current], cx, cy - 4, 0xFFB4E61E);
    }

    private static void span(GuiGraphics g, int cx, int y, double x1, double x2, int id, int hov) {
        int a = (int) Math.ceil(x1);
        int b = (int) Math.floor(x2);
        if (b <= a) return;
        int c = id == hov ? 0xE0B4E61E : id == Stance.current ? 0xB04A6A14 : 0xB0101810;
        g.fill(cx + a, y, cx + b, y + 1, c);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int id = hovered(mx, my);
        if (id >= 0) {
            Stance.select(id);
            onClose();
        }
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        if (ClientModEvents.WHEEL.matches(key, scan)) {
            int id = hovered(minecraft.mouseHandler.xpos() * width / (double) minecraft.getWindow().getScreenWidth(),
                    minecraft.mouseHandler.ypos() * height / (double) minecraft.getWindow().getScreenHeight());
            if (id >= 0) Stance.select(id);
            onClose();
            return true;
        }
        return super.keyReleased(key, scan, mods);
    }
}
