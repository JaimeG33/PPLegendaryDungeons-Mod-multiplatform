package porker.pp_legendarydungeons.client;

import dev.architectury.registry.client.level.entity.EntityRendererRegistry;
import net.minecraft.client.model.IllagerModel;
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

import java.util.List;
import java.util.Map;

public final class PillagerPirateRenderer extends IllagerRenderer<PillagerPirate> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            LegendaryDungeons.MOD_ID, "textures/entity/pillager_pirate.png");
    private static final CubeDeformation RAISED = new CubeDeformation(0.5F);

    public static void register() {
        EntityRendererRegistry.register(PillagerPirates.PIRATE, PillagerPirateRenderer::new);
    }

    private PillagerPirateRenderer(EntityRendererProvider.Context context) {
        super(context, new IllagerModel<>(bake()), 0.5F);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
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
