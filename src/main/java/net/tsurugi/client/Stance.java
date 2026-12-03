package net.tsurugi.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import net.tsurugi.net.Packets;

/** The sword stance picked with the scroll wheel. 0 freestyle, 1 jodan, 2 chudan, 3 gedan. */
public final class Stance {
    public static final int FREESTYLE = 0;
    public static final int JODAN = 1;
    public static final int CHUDAN = 2;
    public static final int GEDAN = 3;
    private static final String[] NAMES = {"freestyle", "jodan", "chudan", "gedan"};
    public static int current = FREESTYLE;

    private Stance() {}

    public static void select(int id) {
        current = Math.floorMod(id, 4);
        PacketDistributor.sendToServer(new Packets.Stance(current));
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("msg.tsurugi.stance." + NAMES[current]), true);
        }
    }

    public static void reset() {
        current = FREESTYLE;
    }
}
