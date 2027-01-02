package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import porker.pp_sas.api.SasApi;

/** SAS owns the scene clock. Only the designated stand watches its own doorway. */
final class CabinEntrance {
    private CabinEntrance() {}

    static void register() {
        SasApi.registerTrigger(ResourceLocation.parse(StandEvents.NS+"door_opened"), (ctx,checker) -> {
            var site=StandEvents.group(ctx);
            if (!site.contains("Door")) return false;
            var pos=BlockPos.of(site.getLong("Door"));
            // Both the cabin and the landing must be available before consuming the trigger.
            if (!ctx.level().hasChunksAt(pos.offset(-1,0,-1),pos.offset(1,0,1))) return false;
            var state=ctx.level().getBlockState(pos);
            return !state.is(Blocks.DARK_OAK_DOOR) || state.getValue(DoorBlock.OPEN);
        },true);

        SasApi.registerAction(ResourceLocation.parse(StandEvents.NS+"door_stage"), (ctx,action) -> {
            var site=StandEvents.group(ctx);
            if (!site.contains("Door")) return SasApi.Result.MISSING;
            var pos=BlockPos.of(site.getLong("Door"));
            var level=ctx.level();
            if (!level.hasChunkAt(pos)) return SasApi.Result.MISSING;
            var forward=Rotation.valueOf(site.getString("Rotation")).rotate(Direction.NORTH);
            var host=ctx.host();
            if (action.has("distance")) {
                double distance=action.get("distance").getAsDouble();
                double step=action.has("height")?action.get("height").getAsDouble():0;
                var point=Vec3.atBottomCenterOf(pos).add(forward.getStepX()*distance,step,forward.getStepZ()*distance);
                if (!level.hasChunkAt(BlockPos.containing(point))) return SasApi.Result.MISSING;
                host.setNoGravity(true);
                host.setDeltaMovement(Vec3.ZERO);
                host.teleportTo(point.x,point.y,point.z);
            }
            if (action.has("face")) {
                float yaw=(action.get("face").getAsString().equals("in")?forward.getOpposite():forward).toYRot();
                host.setYRot(yaw);
                host.setYBodyRot(yaw);
                host.setYHeadRot(yaw);
            }
            if (action.has("open")) {
                var state=level.getBlockState(pos);
                if (state.is(Blocks.DARK_OAK_DOOR) && state.getBlock() instanceof DoorBlock door)
                    door.setOpen(host,level,state,pos,action.get("open").getAsBoolean());
            }
            if (action.has("kick") && action.get("kick").getAsBoolean()) {
                level.playSound(null,pos,SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,SoundSource.HOSTILE,1.2f,0.92f);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DARK_OAK_PLANKS.defaultBlockState()),
                        pos.getX()+0.5,pos.getY()+0.9,pos.getZ()+0.5,16,0.37,0.48,0.37,0.12);
            }
            return SasApi.Result.SUCCESS;
        });
    }
}
