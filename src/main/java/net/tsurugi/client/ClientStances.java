package net.tsurugi.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.Entity;

/** The stances of the other players, as told by the server (your own comes straight from {@link Stance}). */
public final class ClientStances {
    private static final Map<Integer, Integer> STANCES = new HashMap<>();

    private ClientStances() {}

    public static void set(int entityId, int stance) {
        if (stance == 0) STANCES.remove(entityId);
        else STANCES.put(entityId, stance);
    }

    public static int get(Entity e) {
        if (e == net.minecraft.client.Minecraft.getInstance().player) return Stance.current;
        return STANCES.getOrDefault(e.getId(), 0);
    }

    public static void clear() {
        STANCES.clear();
    }
}
