package net.tsurugi.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.tsurugi.TsurugiMod;
import net.tsurugi.suit.TsurugiSuit;

/**
 * The suit's back and shoulder hardware: four booster pods with a spinning propeller behind each, a pair of swept
 * wings, and dark red shoulder pads (drawn on the arms, so they swing with them).
 */
public class BoosterLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(TsurugiMod.MOD_ID, "booster"), "main");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(TsurugiMod.MOD_ID, "textures/entity/booster.png");
    private static final String[] PROPS = {"prop_ul", "prop_ur", "prop_ll", "prop_lr"};

    private final ModelPart body;
    private final ModelPart armR;
    private final ModelPart armL;

    public BoosterLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
                        ModelPart root) {
        super(parent);
        this.body = root.getChild("body_group");
        this.armR = root.getChild("arm_r");
        this.armL = root.getChild("arm_l");
    }

    private static void prop(PartDefinition parent, String name, float x, float y, float z) {
        parent.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(64, 32).addBox(-1.0F, -1.0F, -0.75F, 2.0F, 2.0F, 1.5F)
                .texOffs(64, 38).addBox(-2.8F, -0.4F, -0.25F, 5.6F, 0.8F, 0.5F)
                .texOffs(64, 38).addBox(-0.4F, -2.8F, -0.25F, 0.8F, 5.6F, 0.5F),
                PartPose.offset(x, y, z));
    }

    /** Model space: +z is behind the player, y=0 is the shoulder line, units are pixels. */
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition r = root.addOrReplaceChild("body_group", CubeListBuilder.create(), PartPose.ZERO);
        r.addOrReplaceChild("plate", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3.0F, 0.5F, 2.0F, 6.0F, 5.0F, 1.0F), PartPose.ZERO);
        r.addOrReplaceChild("pod_ul", CubeListBuilder.create().texOffs(0, 8)
                .addBox(-4.5F, 1.0F, 2.0F, 3.0F, 3.0F, 6.0F), PartPose.ZERO);
        r.addOrReplaceChild("pod_ur", CubeListBuilder.create().texOffs(0, 8)
                .addBox(1.5F, 1.0F, 2.0F, 3.0F, 3.0F, 6.0F), PartPose.ZERO);
        r.addOrReplaceChild("pod_ll", CubeListBuilder.create().texOffs(0, 18)
                .addBox(-4.5F, 6.0F, 2.0F, 3.0F, 3.0F, 5.0F), PartPose.ZERO);
        r.addOrReplaceChild("pod_lr", CubeListBuilder.create().texOffs(0, 18)
                .addBox(1.5F, 6.0F, 2.0F, 3.0F, 3.0F, 5.0F), PartPose.ZERO);
        r.addOrReplaceChild("noz_ul", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, 1.5F, 8.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        r.addOrReplaceChild("noz_ur", CubeListBuilder.create().texOffs(32, 0)
                .addBox(2.0F, 1.5F, 8.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        r.addOrReplaceChild("noz_ll", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, 6.5F, 7.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        r.addOrReplaceChild("noz_lr", CubeListBuilder.create().texOffs(32, 0)
                .addBox(2.0F, 6.5F, 7.0F, 2.0F, 2.0F, 2.0F), PartPose.ZERO);
        // propellers behind the nozzles (they spin, see render)
        prop(r, "prop_ul", -3.0F, 2.5F, 10.9F);
        prop(r, "prop_ur", 3.0F, 2.5F, 10.9F);
        prop(r, "prop_ll", -3.0F, 7.5F, 9.4F);
        prop(r, "prop_lr", 3.0F, 7.5F, 9.4F);
        // wings: a spar and a rear feather each, swept back, red leading edge
        r.addOrReplaceChild("wing_r", CubeListBuilder.create()
                .texOffs(64, 0).addBox(0.0F, -0.5F, 0.0F, 14.0F, 1.0F, 5.0F)
                .texOffs(64, 8).addBox(2.0F, -0.5F, 5.0F, 10.0F, 1.0F, 3.0F)
                .texOffs(64, 16).addBox(0.0F, -0.7F, 0.0F, 14.0F, 0.4F, 1.0F),
                PartPose.offsetAndRotation(4.5F, 1.5F, 3.5F, 0.0F, -0.5F, 0.12F));
        r.addOrReplaceChild("wing_l", CubeListBuilder.create()
                .texOffs(64, 0).addBox(-14.0F, -0.5F, 0.0F, 14.0F, 1.0F, 5.0F)
                .texOffs(64, 8).addBox(-12.0F, -0.5F, 5.0F, 10.0F, 1.0F, 3.0F)
                .texOffs(64, 16).addBox(-14.0F, -0.7F, 0.0F, 14.0F, 0.4F, 1.0F),
                PartPose.offsetAndRotation(-4.5F, 1.5F, 3.5F, 0.0F, 0.5F, -0.12F));
        // shoulder pads, in arm space
        PartDefinition ar = root.addOrReplaceChild("arm_r", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-5.2F, -4.6F, -3.8F, 7.2F, 2.0F, 7.6F)
                .texOffs(0, 44).addBox(-5.8F, -2.6F, -4.0F, 7.8F, 2.6F, 8.0F), PartPose.ZERO);
        PartDefinition al = root.addOrReplaceChild("arm_l", CubeListBuilder.create()
                .texOffs(0, 32).addBox(-2.0F, -4.6F, -3.8F, 7.2F, 2.0F, 7.6F)
                .texOffs(0, 44).addBox(-2.0F, -2.6F, -4.0F, 7.8F, 2.6F, 8.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!TsurugiSuit.isPiloting(player) || player.isInvisible()) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float spin = ageInTicks * (Flight.isFlying(player) ? 1.6F : 0.25F);
        for (int i = 0; i < PROPS.length; i++) {
            body.getChild(PROPS[i]).zRot = (i % 2 == 0 ? spin : -spin);
        }
        ps.pushPose();
        getParentModel().body.translateAndRotate(ps); // follows sneaking / leaning
        body.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        ps.pushPose();
        getParentModel().rightArm.translateAndRotate(ps);
        armR.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        ps.pushPose();
        getParentModel().leftArm.translateAndRotate(ps);
        armL.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }
}
