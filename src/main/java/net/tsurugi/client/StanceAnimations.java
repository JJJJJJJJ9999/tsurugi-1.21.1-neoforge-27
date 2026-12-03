package net.tsurugi.client;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.tsurugi.ModItems;
import net.tsurugi.TsurugiMod;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Plays the Jodan / Chudan / Gedan sword-arm animations (ground and air variants) through Player Animator.
 * Freestyle is the plain vanilla hold. Every player that holds the blade in their main hand and is in a stance is
 * animated (the stance of other players comes from the synced {@link ClientStances}).
 */
@EventBusSubscriber(modid = TsurugiMod.MOD_ID, value = Dist.CLIENT)
public final class StanceAnimations {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath(TsurugiMod.MOD_ID, "stance");
    private static final Map<Integer, KeyframeAnimation> CACHE = new HashMap<>();
    /** The animation key each player's layer is currently showing (a fresh layer, e.g. after relogging, starts at 0). */
    private static final Map<ModifierLayer<IAnimation>, Integer> SHOWN = new WeakHashMap<>();

    private StanceAnimations() {}

    /** Call once on client setup. */
    public static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1500, player -> new ModifierLayer<>());
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public static void onPre(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer p)) return;
        ModifierLayer<IAnimation> layer = (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(p).get(LAYER);
        if (layer == null) return;
        int key = 0;
        if (p.getMainHandItem().getItem() == ModItems.BLADE.get()) {
            int stance = ClientStances.get(p);
            if (stance >= Stance.JODAN && stance <= Stance.GEDAN) {
                key = stance * 4 + (p.onGround() ? 0 : 2) + (p.getMainArm() == HumanoidArm.LEFT ? 1 : 0);
            }
        }
        if (SHOWN.getOrDefault(layer, 0) == key) return;
        SHOWN.put(layer, key);
        AbstractFadeModifier fade = AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE);
        if (key == 0) {
            layer.replaceAnimationWithFade(fade, null);
        } else {
            KeyframeAnimation anim = CACHE.computeIfAbsent(key,
                    k -> StancePoses.build(k / 4, (k & 2) != 0, (k & 1) != 0));
            layer.replaceAnimationWithFade(fade, new KeyframeAnimationPlayer(anim));
        }
    }
}
