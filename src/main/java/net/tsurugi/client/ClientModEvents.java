package net.tsurugi.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.tsurugi.TsurugiMod;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = TsurugiMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    public static final KeyMapping BOOST = new KeyMapping("key.tsurugi.boost",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.tsurugi");
    public static final KeyMapping TOGGLE = new KeyMapping("key.tsurugi.toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.tsurugi");
    public static final KeyMapping ESP = new KeyMapping("key.tsurugi.esp",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.tsurugi");

    public static final KeyMapping CANNON = new KeyMapping("key.tsurugi.cannon",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.tsurugi");

    public static final KeyMapping STORAGE = new KeyMapping("key.tsurugi.storage",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.tsurugi");

    public static final KeyMapping LOCK = new KeyMapping("key.tsurugi.lock",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.tsurugi");

    public static final KeyMapping WHEEL = new KeyMapping("key.tsurugi.wheel",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, "key.categories.tsurugi");

    private ClientModEvents() {}

    @SubscribeEvent
    public static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e) {
        e.register(net.tsurugi.ModMenus.STORAGE.get(), TsurugiStorageScreen::new);
    }

    @SubscribeEvent
    public static void clientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            StanceAnimations.register();
            net.minecraft.client.renderer.item.ItemProperties.register(net.tsurugi.ModItems.BLADE.get(), net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TsurugiMod.MOD_ID, "stance"),
                (stack, level, entity, seed) -> entity instanceof net.minecraft.world.entity.player.Player ? (float) ClientStances.get(entity) : 0.0F);
        });
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent e) {
        e.register(BOOST);
        e.register(TOGGLE);
        e.register(ESP);
        e.register(CANNON);
        e.register(STORAGE);
        e.register(LOCK);
        e.register(WHEEL);
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(BoosterLayer.LAYER, BoosterLayer::createLayer);
        e.registerLayerDefinition(ArmCannonLayer.LAYER, ArmCannonLayer::createLayer);
        e.registerLayerDefinition(TsurugiArmorLayer.OUTER_TIGHT, () -> TsurugiArmorLayer.definition(TsurugiArmorLayer.GROW_OUTER_TIGHT));
        e.registerLayerDefinition(TsurugiArmorLayer.OUTER_WIDE, () -> TsurugiArmorLayer.definition(TsurugiArmorLayer.GROW_OUTER_WIDE));
        e.registerLayerDefinition(TsurugiArmorLayer.INNER_TIGHT, () -> TsurugiArmorLayer.definition(TsurugiArmorLayer.GROW_INNER_TIGHT));
        e.registerLayerDefinition(TsurugiArmorLayer.VILLAGER_BODY, () -> TsurugiArmorLayer.definition(TsurugiArmorLayer.GROW_VILLAGER));
        e.registerLayerDefinition(TsurugiArmorLayer.INNER_WIDE, () -> TsurugiArmorLayer.definition(TsurugiArmorLayer.GROW_INNER_WIDE));
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers e) {
        Object vr = e.getRenderer(net.minecraft.world.entity.EntityType.VILLAGER);
        if (vr instanceof net.minecraft.client.renderer.entity.VillagerRenderer r) {
            r.addLayer(new VillagerArmorLayer(r, e.getEntityModels()));
        }
        for (var skin : e.getSkins()) {
            EntityRenderer<? extends Player> renderer = e.getSkin(skin);
            if (renderer instanceof PlayerRenderer pr) {
                pr.addLayer(new BoosterLayer(pr, e.getEntityModels().bakeLayer(BoosterLayer.LAYER)));
                pr.addLayer(new ArmCannonLayer(pr, e.getEntityModels().bakeLayer(ArmCannonLayer.LAYER)));
                pr.addLayer(new TsurugiArmorLayer(pr, e.getEntityModels())); // last, so it draws over the player's own armour
            }
        }
    }
}
