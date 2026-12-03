package net.tsurugi.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.tsurugi.ModItems;

/**
 * The Tsurugi armour on a villager that has donned it. The server puts the four Tsurugi pieces in the villager's
 * armour slots (so they are synced), and this layer draws them: helmet, a chest piece sized to go over the robe,
 * leggings and boots. The villager's arms are crossed in front, so no arm pieces are drawn.
 */
public class VillagerArmorLayer extends RenderLayer<Villager, VillagerModel<Villager>> {
    private final HumanoidModel<Villager> outer;
    private final HumanoidModel<Villager> inner;
    private final HumanoidModel<Villager> robe;

    public VillagerArmorLayer(RenderLayerParent<Villager, VillagerModel<Villager>> parent, EntityModelSet models) {
        super(parent);
        this.outer = new HumanoidModel<>(models.bakeLayer(TsurugiArmorLayer.OUTER_TIGHT));
        this.inner = new HumanoidModel<>(models.bakeLayer(TsurugiArmorLayer.INNER_TIGHT));
        this.robe = new HumanoidModel<>(models.bakeLayer(TsurugiArmorLayer.VILLAGER_BODY));
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, Villager v,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (v.isInvisible() || v.isBaby()) return;
        boolean head = v.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.HELMET.get());
        boolean chest = v.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.CHESTPLATE.get());
        boolean legs = v.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.LEGGINGS.get());
        boolean feet = v.getItemBySlot(EquipmentSlot.FEET).is(ModItems.BOOTS.get());
        if (!(head || chest || legs || feet)) return;

        float swing = limbSwing * 0.6662F;
        float amount = 1.4F * limbSwingAmount * 0.5F;
        for (HumanoidModel<Villager> m : java.util.List.of(outer, inner, robe)) {
            m.head.xRot = headPitch * Mth.DEG_TO_RAD;
            m.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
            m.hat.copyFrom(m.head);
            m.rightLeg.xRot = Mth.cos(swing) * amount;
            m.leftLeg.xRot = Mth.cos(swing + (float) Math.PI) * amount;
        }
        int overlay = OverlayTexture.NO_OVERLAY;
        VertexConsumer vo = buffers.getBuffer(RenderType.armorCutoutNoCull(TsurugiArmorLayer.TEXTURE_OUTER));
        VertexConsumer vi = buffers.getBuffer(RenderType.armorCutoutNoCull(TsurugiArmorLayer.TEXTURE_INNER));
        if (chest) robe.body.render(ps, vo, light, overlay);
        if (legs) {
            inner.rightLeg.render(ps, vi, light, overlay);
            inner.leftLeg.render(ps, vi, light, overlay);
        }
        if (feet) {
            outer.rightLeg.render(ps, vo, light, overlay);
            outer.leftLeg.render(ps, vo, light, overlay);
        }
        if (head) {
            VertexConsumer vh = buffers.getBuffer(RenderType.entityTranslucent(TsurugiArmorLayer.TEXTURE_OUTER));
            outer.head.render(ps, vh, light, overlay);
            outer.hat.render(ps, vh, light, overlay);
        }
    }
}
