package porker.pp_legendarydungeons.client.animated_blocks;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import porker.pp_legendarydungeons.setup.ModBlocks;
import porker.pp_legendarydungeons.world_events.EventBlock;

final class EventControllerRenderer implements BlockEntityRenderer<EventBlock.Anchor> {
    private final BlockRenderDispatcher blocks;

    EventControllerRenderer(BlockEntityRendererProvider.Context context) {
        blocks=context.getBlockRenderDispatcher();
    }

    @Override public void render(EventBlock.Anchor site,float partialTick,PoseStack pose,
                                 MultiBufferSource buffers,int light,int overlay) {
        if (!site.getBlockState().is(ModBlocks.EVENT.get())) return;
        var texture=site.displayTexture();
        if (texture==null) {
            blocks.renderSingleBlock(site.displayState(),pose,buffers,light,overlay);
            return;
        }
        var sprite=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
        var vertices=buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        for (var side:Direction.values()) {
            pose.pushPose();
            pose.translate(0.5,0.5,0.5);
            pose.mulPose(side.getRotation());
            face(vertices,pose.last(),sprite.getU0(),sprite.getV0(),-0.5f,-0.5f,light,overlay);
            face(vertices,pose.last(),sprite.getU0(),sprite.getV1(),-0.5f, 0.5f,light,overlay);
            face(vertices,pose.last(),sprite.getU1(),sprite.getV1(), 0.5f, 0.5f,light,overlay);
            face(vertices,pose.last(),sprite.getU1(),sprite.getV0(), 0.5f,-0.5f,light,overlay);
            pose.popPose();
        }
    }

    private static void face(VertexConsumer vertices,PoseStack.Pose pose,float u,float v,float x,float z,int light,int overlay) {
        vertices.addVertex(pose,x,0.5f,z).setColor(255,255,255,255).setUv(u,v)
                .setOverlay(overlay).setLight(light).setNormal(pose,0,1,0);
    }
}
