package porker.pp_legendarydungeons.features.dungeon_combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** A saved role and the identity used when the actor is outside a dungeon instance. */
public record CombatAssignment(ResourceLocation behaviorId, String group, UUID isolatedId) {
    public CombatAssignment {
        if (behaviorId == null || behaviorId.getPath().isEmpty() || (!group.isEmpty() && !validGroup(group))
                || (!group.isEmpty() && isolatedId != null)) {
            throw new IllegalArgumentException("Invalid combat assignment");
        }
    }

    public static boolean validGroup(String group) {
        return group.matches("[a-zA-Z0-9_.-]{1,64}");
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Behavior", behaviorId.toString());
        if (!group.isEmpty()) {
            tag.putString("Group", group);
        }
        if (isolatedId != null) {
            tag.putUUID("Isolated", isolatedId);
        }
        return tag;
    }

    public static CombatAssignment load(CompoundTag tag) {
        return new CombatAssignment(ResourceLocation.parse(tag.getString("Behavior")),
                tag.getString("Group"), tag.hasUUID("Isolated") ? tag.getUUID("Isolated") : null);
    }
}
