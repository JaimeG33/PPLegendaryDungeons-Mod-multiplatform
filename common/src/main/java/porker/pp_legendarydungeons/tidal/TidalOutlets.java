package porker.pp_legendarydungeons.tidal;

import java.util.EnumSet;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/** Directions and overrides are keyed by the original, unrotated room faces. */
final class TidalOutlets {
    final EnumSet<Direction> directions = EnumSet.of(Direction.UP);
    private boolean pull;
    private int range = 64;
    private final CompoundTag faces = new CompoundTag();

    void select(Direction direction) {
        directions.clear();
        directions.add(direction);
    }

    void load(CompoundTag tag) {
        directions.clear();
        if ("all".equals(tag.getString("Direction"))) {
            directions.addAll(EnumSet.allOf(Direction.class));
        } else if (tag.contains("Direction", Tag.TAG_LIST)) {
            for (Tag entry : tag.getList("Direction", Tag.TAG_STRING)) {
                Direction direction = Direction.byName(entry.getAsString());
                if (direction != null) directions.add(direction);
            }
        } else {
            Direction direction = Direction.byName(tag.getString("Direction"));
            if (direction != null) directions.add(direction);
        }
        if (directions.isEmpty()) directions.add(Direction.UP);

        pull = "pull".equals(tag.getString("Mode"));
        range = readRange(tag, 64);
        CompoundTag overrides = tag.getCompound("Faces");
        for (Direction direction : Direction.values()) {
            String key = direction.getName();
            faces.remove(key);
            CompoundTag source = overrides.getCompound(key);
            CompoundTag override = new CompoundTag();
            String mode = source.getString("Mode");
            if ("push".equals(mode) || "pull".equals(mode)) override.putString("Mode", mode);
            if (source.contains("Range", Tag.TAG_INT)) override.putInt("Range", readRange(source, range));
            if (!override.isEmpty()) faces.put(key, override);
        }
    }

    void save(CompoundTag tag) {
        if (directions.size() == 1) {
            tag.putString("Direction", directions.iterator().next().getName());
        } else if (directions.size() == Direction.values().length) {
            tag.putString("Direction", "all");
        } else {
            ListTag names = new ListTag();
            for (Direction direction : directions) names.add(StringTag.valueOf(direction.getName()));
            tag.put("Direction", names);
        }
        tag.putString("Mode", pull ? "pull" : "push");
        tag.putInt("Range", range);
        if (!faces.isEmpty()) tag.put("Faces", faces.copy());
    }

    boolean pull(Direction local) {
        if (!faces.contains(local.getName())) return pull;
        return switch (faces.getCompound(local.getName()).getString("Mode")) {
            case "pull" -> true;
            case "push" -> false;
            default -> pull;
        };
    }

    int range(Direction local) {
        return faces.contains(local.getName()) ? readRange(faces.getCompound(local.getName()), range) : range;
    }

    private static int readRange(CompoundTag tag, int fallback) {
        return tag.contains("Range", Tag.TAG_INT) ? Mth.clamp(tag.getInt("Range"), 1, 128) : fallback;
    }
}
