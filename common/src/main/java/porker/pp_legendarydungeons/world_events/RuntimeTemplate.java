package porker.pp_legendarydungeons.world_events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;

/** A block-only operation. The caller owns terrain policy and encounter enrollment. */
record RuntimeTemplate(StructureTemplate template, BlockPos origin, StructurePlaceSettings settings,
                       BoundingBox bounds) {
    // A fixed, sanitized palette keeps restoration independent of future datapack edits.
    static CompoundTag snapshot(ServerLevel level, String id) {
        var template = level.getStructureManager().get(ResourceLocation.parse(id)).orElseThrow();
        return sanitize(level,template);
    }

    static CompoundTag sanitize(ServerLevel level,StructureTemplate template) {
        var nbt = template.save(new CompoundTag());
        nbt.put("entities",new ListTag());
        if (nbt.contains("palettes")) {
            var palettes = nbt.getList("palettes",Tag.TAG_LIST);
            nbt.put("palette",palettes.get(level.random.nextInt(palettes.size())).copy());
            nbt.remove("palettes");
        }
        var palette = nbt.getList("palette",Tag.TAG_COMPOUND);
        var blocks = nbt.getList("blocks",Tag.TAG_COMPOUND);
        for (int i=blocks.size()-1;i>=0;i--) {
            var info = blocks.getCompound(i);
            var state = NbtUtils.readBlockState(level.registryAccess().lookupOrThrow(Registries.BLOCK),
                    palette.getCompound(info.getInt("state")));
            if (state.is(Blocks.STRUCTURE_BLOCK) || state.is(Blocks.JIGSAW) || state.is(Blocks.STRUCTURE_VOID))
                blocks.remove(i);
            else if (state.hasBlockEntity() && !state.is(Blocks.CHEST))
                throw new IllegalArgumentException("Unexpected ship block entity");
            else info.remove("nbt");
        }
        return nbt;
    }

    static RuntimeTemplate resolve(ServerLevel level, CompoundTag snapshot, BlockPos minimum,
                                   Rotation rotation, Mirror mirror) {
        var template = new StructureTemplate();
        template.load(level.registryAccess().lookupOrThrow(Registries.BLOCK),snapshot.copy());
        var origin = template.getZeroPositionWithTransform(minimum,mirror,rotation);
        var settings = new StructurePlaceSettings().setRotation(rotation).setMirror(mirror)
                .setIgnoreEntities(true).setLiquidSettings(LiquidSettings.APPLY_WATERLOGGING);
        var bounds = template.getBoundingBox(settings,origin);
        return new RuntimeTemplate(template,origin,settings.setBoundingBox(bounds),bounds);
    }

    void apply(ServerLevel level) {
        var min = new BlockPos(bounds.minX(),bounds.minY(),bounds.minZ());
        var max = new BlockPos(bounds.maxX(),bounds.maxY(),bounds.maxZ());
        if (!level.hasChunksAt(min.offset(-1,0,-1),max.offset(1,0,1))
                || !level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max)
                || level.isOutsideBuildHeight(min) || level.isOutsideBuildHeight(max))
            throw new IllegalStateException("Template outside loaded bounds");
        if (!template.placeInWorld(level,origin,origin,settings,level.random,2))
            throw new IllegalStateException("Incomplete template placement");
    }
}
