package porker.pp_legendarydungeons.client.maps;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import porker.pp_legendarydungeons.items.maps.charting.ChartEffectPayload;
import porker.pp_legendarydungeons.items.maps.charting.UnchartedMapItem;

import java.util.HashMap;
import java.util.Map;

/** World-space item model only. No entity, hitbox, ticking item stack or pickup interaction. */
public final class ChartEffects {
    private record Label(String stage, long expires) {}
    private static final Map<ChartEffectPayload, Label> ACTIVE = new HashMap<>();
    private static final ItemStack MAP = new ItemStack(Items.MAP);

    private ChartEffects() {}

    public static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, ChartEffectPayload.TYPE, ChartEffectPayload.CODEC,
                (effect, context) -> context.queue(() -> {
                    var level = Minecraft.getInstance().level;
                    if (effect.stage().isEmpty()) ACTIVE.remove(effect.anchor());
                    else if (level != null && effect.dimension().equals(level.dimension().location())) {
                        ACTIVE.put(effect.anchor(), new Label(effect.stage(), level.getGameTime() + 100));
                    }
                }));
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> ACTIVE.clear());
    }

    public static void render(Camera camera, float partial) {
        if (ACTIVE.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null) return;
        ACTIVE.entrySet().removeIf(entry -> entry.getValue().expires() < level.getGameTime()
                || !level.dimension().location().equals(entry.getKey().dimension()));
        var buffers = client.renderBuffers().bufferSource();
        var poses = new PoseStack();
        double time = level.getGameTime() % 62832 + partial;
        for (var entry : ACTIVE.entrySet()) {
            var key = entry.getKey();
            Vec3 center;
            if (key.entityId() < 0) {
                if (!level.hasChunkAt(key.pos()) || !level.getBlockState(key.pos()).is(Blocks.CARTOGRAPHY_TABLE)) continue;
                center = key.pos().getCenter().add(0, 0.85, 0);
            } else {
                if (!(level.getEntity(key.entityId()) instanceof AbstractVillager npc) || !npc.isAlive()) continue;
                center = npc.getPosition(partial).add(0, npc.getBbHeight() + 0.45, 0);
            }
            Vec3 position = center.add(0, Math.sin(time * 0.1) * 0.075, 0);
            Vec3 relative = position.subtract(camera.getPosition());
            if (relative.lengthSqr() > 48 * 48) continue;
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(position));
            poses.pushPose();
            poses.translate(relative.x, relative.y, relative.z);
            poses.pushPose();
            poses.mulPose(Axis.YP.rotation((float) (time * 0.05)));
            // Cancel the vanilla ground model's two-pixel Y translation.
            poses.translate(0, -0.125, 0);
            client.getItemRenderer().renderStatic(MAP, ItemDisplayContext.GROUND, light,
                    OverlayTexture.NO_OVERLAY, poses, buffers, level, 0);
            poses.popPose();

            Vec3 forward = new Vec3(camera.getLookVector());
            double along = relative.dot(forward);
            if (!client.options.hideGui && along > 0 && along < 8
                    && relative.subtract(forward.scale(along)).lengthSqr() < 0.32 * 0.32) {
                var text = UnchartedMapItem.message(entry.getValue().stage());
                poses.translate(0, 0.42, 0);
                poses.mulPose(camera.rotation());
                poses.scale(0.02F, -0.02F, 0.02F);
                client.font.drawInBatch(text, -client.font.width(text) / 2F, 0, 0xFFFFFFFF, false,
                        poses.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x66000000, LightTexture.FULL_BRIGHT);
            }
            poses.popPose();
        }
    }
}
