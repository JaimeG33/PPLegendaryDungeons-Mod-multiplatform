package porker.pp_legendarydungeons.mixin.lootr;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import porker.pp_legendarydungeons.blocks.CrystalRubbleBlock;
import porker.pp_legendarydungeons.compat.lootr.RubbleAppearance;
import porker.pp_legendarydungeons.setup.ModBlocks;

/** Draw only the static shell around Lootr's own gravel, after normal distance culling. */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class RubbleOverlayMixin {
    @Inject(method = "setupAndRender", at = @At("HEAD"))
    private static void ppLegendaryDungeons$drawRubble(BlockEntityRenderer<?> renderer, BlockEntity entity,
                                                       float partialTick, PoseStack poses,
                                                       MultiBufferSource buffers, CallbackInfo callback) {
        if (!(entity instanceof RubbleAppearance appearance) || entity.getLevel() == null) return;
        // Older converted piles only have the archaeology-table hint in their update tag.
        var host = entity.getBlockState();
        if (!(host.hasProperty(CrystalRubbleBlock.RUBBLE) && host.getValue(CrystalRubbleBlock.RUBBLE))
                && appearance.ppLegendaryDungeons$rubblePile() == null) return;
        var client = Minecraft.getInstance();
        boolean depleted = client.player != null && appearance.hasClientOpened(client.player);
        var state = depleted ? ModBlocks.DEPLETED_RUBBLE.get().defaultBlockState()
                : ModBlocks.CRYSTAL_RUBBLE.block().get().defaultBlockState();
        var model = client.getBlockRenderer().getBlockModel(state);
        var vertices = buffers.getBuffer(Sheets.cutoutBlockSheet());
        int light = LevelRenderer.getLightColor(entity.getLevel(), entity.getBlockPos().above());
        // The model uses its particle sprite for the central gravel cube, with
        // unculled faces for every rock and crystal. Leave that cube to Lootr.
        for (var quad : model.getQuads(state, null, RandomSource.create(42L))) {
            if (quad.getSprite() != model.getParticleIcon()) {
                vertices.putBulkData(poses.last(), quad, 1F, 1F, 1F, 1F, light, OverlayTexture.NO_OVERLAY);
            }
        }
    }
}
