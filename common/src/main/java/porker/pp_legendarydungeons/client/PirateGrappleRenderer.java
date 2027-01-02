package porker.pp_legendarydungeons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.entities.PirateGrapple;

final class PirateGrappleRenderer extends EntityRenderer<PirateGrapple> {
    PirateGrappleRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(PirateGrapple hook) {
        return ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");
    }

    @Override public void render(PirateGrapple hook,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        var owner=hook.owner();
        if (owner==null) return;
        Vec3 delta=owner.getPosition(partial).add(new Vec3(.42,owner.getEyeHeight()-.35,.55)
                .yRot(-owner.getViewYRot(partial)*.017453292f)).subtract(hook.getPosition(partial));
        var lines=buffers.getBuffer(RenderType.lines());
        var pose=stack.last();
        var unit=delta.normalize().toVector3f();
        lines.addVertex(pose,0,0,0).setColor(50,38,26,255).setNormal(pose,unit.x,unit.y,unit.z);
        lines.addVertex(pose,(float)delta.x,(float)delta.y,(float)delta.z)
                .setColor(50,38,26,255).setNormal(pose,unit.x,unit.y,unit.z);
        LevelRenderer.renderLineBox(stack,lines,new net.minecraft.world.phys.AABB(-.1,-.1,-.1,.1,.1,.1),.8f,.8f,.8f,1);
    }
}
