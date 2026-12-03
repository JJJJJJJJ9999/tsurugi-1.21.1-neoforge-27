package net.tsurugi.suit;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/**
 * "whitelist blocks X Y" in chat: X is a block id (modded blocks too), Y is true (may be picked up) or false (not picked up).
 * Y is whether the block may be picked up: false stops the suit picking it up, true allows it again (the default).
 * Only applies while the suit is on, and only to block items. The list is remembered per player.
 */
public final class BlockWhitelist {
    private static final Pattern TRIGGER = Pattern.compile(
            "^\\s*whitelist\\s+blocks\\s+(\\S+)\\s+(true|false)\\s*[.!]*\\s*$", Pattern.CASE_INSENSITIVE);
    private static final String KEY = "TsurugiBlockedPickup";
    private static final Map<UUID, String[]> PENDING = new ConcurrentHashMap<>();

    private BlockWhitelist() {}

    public static void chat(ServerPlayer p, String raw) {
        Matcher m = TRIGGER.matcher(raw == null ? "" : raw);
        if (!m.matches() || !TsurugiSuit.hasBriefcase(p)) return;
        PENDING.put(p.getUUID(), new String[] {m.group(1), m.group(2).toLowerCase()});
    }

    public static void forget(UUID id) {
        PENDING.remove(id);
    }

    public static Set<String> list(Player p) {
        Set<String> s = new LinkedHashSet<>();
        ListTag l = p.getPersistentData().getList(KEY, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) s.add(l.getString(i));
        return s;
    }

    private static void save(Player p, Set<String> s) {
        ListTag l = new ListTag();
        for (String x : s) l.add(StringTag.valueOf(x));
        p.getPersistentData().put(KEY, l);
    }

    /** False when this item is a block that was set to false (not picked up). */
    public static boolean allows(Player p, ItemStack st) {
        if (!(st.getItem() instanceof BlockItem bi)) return true;
        Set<String> s = list(p);
        if (s.isEmpty()) return true;
        return !s.contains(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString());
    }

    /** The whitelist survives death and dimension changes. */
    public static void copyOnClone(Player original, Player fresh) {
        ListTag l = original.getPersistentData().getList(KEY, Tag.TAG_STRING);
        if (!l.isEmpty()) fresh.getPersistentData().put(KEY, l.copy());
    }

    /** Answers a queued chat command. Runs every tick. */
    public static void tick(ServerPlayer p) {
        String[] cmd = PENDING.remove(p.getUUID());
        if (cmd == null) return;
        ResourceLocation id = ResourceLocation.tryParse(cmd[0].toLowerCase());
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
            reply(p, "msg.tsurugi.wl.unknown", ChatFormatting.RED, cmd[0]);
            return;
        }
        Block b = BuiltInRegistries.BLOCK.get(id);
        if (b.asItem() == Items.AIR) {
            reply(p, "msg.tsurugi.wl.noitem", ChatFormatting.RED, id.toString());
            return;
        }
        Set<String> s = list(p);
        String key = id.toString();
        if (cmd[1].equals("false")) {
            if (!s.add(key)) {
                reply(p, "msg.tsurugi.wl.already", ChatFormatting.GRAY, key);
                return;
            }
            save(p, s);
            reply(p, "msg.tsurugi.wl.added", ChatFormatting.YELLOW, key);
        } else {
            if (!s.remove(key)) {
                reply(p, "msg.tsurugi.wl.absent", ChatFormatting.GRAY, key);
                return;
            }
            save(p, s);
            reply(p, "msg.tsurugi.wl.removed", ChatFormatting.GREEN, key);
        }
    }

    private static void reply(ServerPlayer p, String key, ChatFormatting color, Object... args) {
        p.sendSystemMessage(Diagnosis.prefix().append(Component.translatable(key, args).withStyle(color)));
    }
}
