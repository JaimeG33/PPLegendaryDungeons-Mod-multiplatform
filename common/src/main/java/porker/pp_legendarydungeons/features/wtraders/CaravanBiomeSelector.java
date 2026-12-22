package porker.pp_legendarydungeons.features.wtraders;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;

import java.util.Arrays;
import java.util.List;

import static porker.pp_legendarydungeons.features.wtraders.CaravanMount.*;

/** Conditional species weights only. The vanilla trader event owns the 10% roll. */
public final class CaravanBiomeSelector {
    private CaravanBiomeSelector() {}

    private static final List<TagKey<Biome>> FREEZING = tags("cobblemon:is_freezing", "cobblemon:is_tundra",
            "c:is_snowy", "c:is_icy");
    private static final List<TagKey<Biome>> SAVANNA = tags("cobblemon:is_savanna");
    private static final List<TagKey<Biome>> BADLANDS = tags("cobblemon:is_badlands");
    private static final List<TagKey<Biome>> HILLS = tags("cobblemon:is_hills");
    private static final List<TagKey<Biome>> COLD = tags("cobblemon:is_cold", "c:is_cold", "c:is_cold/overworld");
    private static final List<TagKey<Biome>> HOT = tags("cobblemon:is_arid", "c:is_hot", "c:is_hot/overworld");
    private static final List<TagKey<Biome>> TEMPERATE = tags("cobblemon:is_temperate", "c:is_temperate",
            "c:is_temperate/overworld");

    private static List<TagKey<Biome>> tags(String... ids) {
        return Arrays.stream(ids)
                .map(id -> TagKey.create(Registries.BIOME, ResourceLocation.parse(id))).toList();
    }

    private static boolean matches(Holder<Biome> biome, List<TagKey<Biome>> tags) {
        return tags.stream().anyMatch(biome::is);
    }

    private enum Distribution {
        ICE(0, 0, 1), SAVANNA(30, 70, 0), BADLANDS(70, 30, 0), HILLS(1, 0, 0),
        COLD(15, 15, 70), TEMPERATE(40, 40, 20), HOT(1, 1, 0), UNKNOWN(1, 1, 1);

        private final int copperajah, donphan, total;

        Distribution(int copperajah, int donphan, int mamoswine) {
            this.copperajah = copperajah;
            this.donphan = donphan;
            this.total = copperajah + donphan + mamoswine;
        }

        CaravanMount pick(RandomSource random) {
            int roll = random.nextInt(total);
            if (roll < copperajah) return COPPERAJAH;
            if (roll < copperajah + donphan) return DONPHAN;
            return MAMOSWINE;
        }
    }

    public static CaravanMount select(Holder<Biome> biome, RandomSource random) {
        return distribution(biome).pick(random);
    }

    private static Distribution distribution(Holder<Biome> biome) {
        if (matches(biome, FREEZING)) return Distribution.ICE;
        boolean savanna = matches(biome, SAVANNA);
        boolean badlands = matches(biome, BADLANDS);
        if (savanna && badlands) return Distribution.HOT;
        if (savanna) return Distribution.SAVANNA;
        if (badlands) return Distribution.BADLANDS;
        if (matches(biome, HILLS)) return Distribution.HILLS;

        if (matches(biome, COLD)) return Distribution.COLD;
        if (matches(biome, HOT)) return Distribution.HOT;
        if (matches(biome, TEMPERATE)) return Distribution.TEMPERATE;

        // A neutral placeholder in an untagged modded biome conveys no climate preference.
        float temperature = biome.value().getBaseTemperature();
        if (!Float.isFinite(temperature) || (temperature == 0.5F && !biome.unwrapKey()
                .map(key -> key.location().getNamespace().equals("minecraft")).orElse(false))) {
            return Distribution.UNKNOWN;
        }
        if (temperature < 0.15F) return Distribution.ICE;
        if (temperature < 0.5F) return Distribution.COLD;
        return temperature < 1F ? Distribution.TEMPERATE : Distribution.HOT;
    }
}
