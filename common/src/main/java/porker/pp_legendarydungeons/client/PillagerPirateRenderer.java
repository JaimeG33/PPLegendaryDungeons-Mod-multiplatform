package porker.pp_legendarydungeons.client;

import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.AnimationUtils;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.monster.AbstractIllager.IllagerArmPose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.entities.PillagerPirate;
import porker.pp_legendarydungeons.mixin.pirate.PiratePartsInvoker;
import porker.pp_legendarydungeons.setup.PillagerPirates;
import porker.pp_sas.client.model.CorpseModels;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.SpinAttackEffectLayer;
import net.minecraft.client.model.geom.ModelLayers;
import java.util.List;
import java.util.Map;

public final class PillagerPirateRenderer extends IllagerRenderer<PillagerPirate> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            LegendaryDungeons.MOD_ID, "textures/entity/pillager_pirate.png");
    private static final CubeDeformation RAISED = new CubeDeformation(0.5F);

    public static void register() {
        porker.pp_legendarydungeons.entities.PirateTrident.showStrike = projectile -> {
            if (projectile.level() instanceof net.minecraft.client.multiplayer.ClientLevel level) {
                var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
                if (bolt == null) return;
                bolt.setId(-bolt.getId());
                bolt.setVisualOnly(true);
                bolt.setPos(projectile.position());
                level.addEntity(bolt);
            }
        };
        EntityRendererRegistry.register(PillagerPirates.GRAPPLE, PirateGrappleRenderer::new);
        EntityRendererRegistry.register(PillagerPirates.STORM, net.minecraft.client.renderer.entity.ThrownTridentRenderer::new);
        EntityRendererRegistry.register(PillagerPirates.PIRATE, PillagerPirateRenderer::new);
    }

    private PillagerPirateRenderer(EntityRendererProvider.Context context) {
        super(context, new PirateModel(), 0.5F);
        var swirl=context.bakeLayer(ModelLayers.PLAYER_SPIN_ATTACK).getChild("box");
        addLayer(new RenderLayer<PillagerPirate,IllagerModel<PillagerPirate>>(this) {
            @Override public void render(PoseStack stack, MultiBufferSource buffers, int light, PillagerPirate p,
                                         float walk,float speed,float partial,float age,float yaw,float pitch) {
                if (!p.isAutoSpinAttack()) return;
                var buffer=buffers.getBuffer(RenderType.entityCutoutNoCull(SpinAttackEffectLayer.TEXTURE));
                for (int i=0;i<3;i++) {
                    stack.pushPose();
                    stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(age*-(45+i*5)));
                    float scale=.75f+.5f*i;
                    stack.scale(scale,scale,scale);
                    stack.translate(0,-.2f+.6f*i,0);
                    swirl.render(stack,buffer,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                    stack.popPose();
                }
            }
        });
        addLayer(new ItemInHandLayer<PillagerPirate, IllagerModel<PillagerPirate>>(this, context.getItemInHandRenderer()) {
            @Override
            public void render(PoseStack stack, MultiBufferSource buffers, int light, PillagerPirate p,
                               float walk, float speed, float partial, float age, float yaw, float pitch) {
                if (p.pose()==7) {
                    super.render(stack,buffers,light,p,walk,speed,partial,age,yaw,pitch);
                    renderArmWithItem(p,Items.FISHING_ROD.getDefaultInstance(),ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                            HumanoidArm.LEFT,stack,buffers,light);
                } else if (p.action().potion != null || p.pose()==6) {
                    renderArmWithItem(p, PotionContents.createItemStack(Items.POTION, p.pose()==6 ? net.minecraft.world.item.alchemy.Potions.LONG_STRENGTH : p.action().potion),
                            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, HumanoidArm.RIGHT, stack, buffers, light);
                } else if (p.getArmPose() != IllagerArmPose.CROSSED && p.getArmPose() != IllagerArmPose.SPELLCASTING) {
                    super.render(stack, buffers, light, p, walk, speed, partial, age, yaw, pitch);
                }
            }
        });
    }

    private static final class PirateModel extends IllagerModel<PillagerPirate> {
        PirateModel() { super(bake()); }

        @Override
        public void setupAnim(PillagerPirate p, float walk, float speed, float age, float yaw, float pitch) {
            super.setupAnim(p, walk, speed, age, yaw, pitch);
            ModelPart right = root().getChild("right_arm");
            ModelPart left = root().getChild("left_arm");
            if (p.isAutoSpinAttack() || p.action()==PillagerPirate.Action.DASH) {
                right.setRotation(-3,0,0);
                return;
            }
            if (p.action().potion != null || p.pose()==6) {
                right.xRot = -2.1f + 0.08f * (float)Math.sin(age * .6);
                right.yRot = -.45f;
            } else if (p.charge() > 0) {
                ModelPart bow = p.isLeftHanded() ? right : left;
                ModelPart axe = p.isLeftHanded() ? left : right;
                float x = axe.xRot, y = axe.yRot, z = axe.zRot;
                AnimationUtils.animateCrossbowHold(right, left, getHead(), p.isLeftHanded());
                if (p.charge() < 1) {
                    bow.xRot = -.97f;
                    axe.xRot = -.97f - .6f * p.charge();
                    axe.yRot = (p.isLeftHanded() ? 1 : -1) * (.4f + .45f * p.charge());
                }
                if (p.swinging) axe.setRotation(x, y, z);
            }
            if (p.action() == PillagerPirate.Action.IDLE && p.pose() >= 2) {
                boolean main = p.pose() == 2 || p.pose() == 5 || p.pose() == 4 && p.getMainHandItem().isEmpty();
                ModelPart arm = main != p.isLeftHanded() ? right : left;
                arm.setRotation(p.pose() == 5 ? -1.65f : p.pose() == 4 ? -1.25f : -2.85f,0,0);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(PillagerPirate pirate) {
        return TEXTURE;
    }

    // The item and the placed stand need independent mutable parts for SAS posing.
    public static List<CorpseModels.Material> standMaterials() {
        return List.of(new CorpseModels.Material(PiratePartsInvoker.createPirateParts(bake()), TEXTURE));
    }

    private static ModelPart bake() {
        ModelPart vanilla = IllagerModel.createBodyLayer().bakeRoot();
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("right_arm", arm(false, false), PartPose.offset(-5, 2, 0));
        root.addOrReplaceChild("left_arm", arm(true, false), PartPose.offset(5, 2, 0));
        var folded = root.addOrReplaceChild("arms", arm(false, true)
                .texOffs(40, 38).addBox(-4, 2, -2, 8, 4, 4), vanilla.getChild("arms").getInitialPose());
        folded.addOrReplaceChild("left_shoulder", arm(true, true), PartPose.ZERO);
        var arms = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        return new ModelPart(List.of(), Map.of(
                "head", vanilla.getChild("head"),
                "body", vanilla.getChild("body"),
                "arms", arms.getChild("arms"),
                "right_leg", vanilla.getChild("right_leg"),
                "left_leg", vanilla.getChild("left_leg"),
                "right_arm", arms.getChild("right_arm"),
                "left_arm", arms.getChild("left_arm")));
    }

    private static CubeListBuilder arm(boolean left, boolean folded) {
        // The folded sleeves share one pivot at the chest. Free arms pivot at the shoulders.
        float x = folded ? (left ? 4 : -8) : (left ? -1 : -3);
        var sleeve = CubeListBuilder.create().mirror(left);
        if (folded) sleeve.texOffs(44, 22).addBox(x, -2, -2, 4, 8, 4);
        else sleeve.texOffs(40, 46).addBox(x, -2, -2, 4, 12, 4);
        return sleeve
                .texOffs(28, 42).addBox(x, -2, -2, 4, 4, 4, RAISED)
                // Close the shorter metal edge below the stepped shoulder trim.
                .texOffs(28, 50).addBox(left ? x + 2 : x, -0.25F, -2, 2, 1, 4, RAISED);
    }
}
