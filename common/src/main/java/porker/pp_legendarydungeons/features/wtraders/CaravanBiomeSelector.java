package porker.pp_legendarydungeons.features.wtraders;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;

import java.util.Arrays;
import java.util.List;

import static porker.pp_legendarydungeons.features.wtraders.CaravanMount.COPPERAJAH;
import static porker.pp_legendarydungeons.features.wtraders.CaravanMount.MAMOSWINE;

/** Conditional species weights only. The vanilla trader event owns the 10% roll. */
public final class CaravanBiomeSelector {
    private CaravanBiomeSelector() {}

    private static final List<TagKey<Biome>> FREEZING = tags("cobblemon:is_freezing", "cobblemon:is_tundra",
            "c:is_snowy", "c:is_icy");
    private static final List<TagKey<Biome>> ARID = tags("cobblemon:is_arid", "cobblemon:is_savanna",
            "cobblemon:is_badlands", "cobblemon:is_desert");
    private static final List<TagKey<Biome>> COLD = tags("cobblemon:is_cold", "c:is_cold", "c:is_cold/overworld");
    private static final List<TagKey<Biome>> HOT = tags("c:is_hot", "c:is_hot/overworld");
    private static final List<TagKey<Biome>> TEMPERATE = tags("cobblemon:is_temperate", "c:is_temperate",
            "c:is_temperate/overworld");

    private static List<TagKey<Biome>> tags(String... ids) {
        return Arrays.stream(ids)
                .map(id -> TagKey.create(Registries.BIOME, ResourceLocation.parse(id))).toList();
    }

    private static boolean matches(Holder<Biome> biome, List<TagKey<Biome>> tags) {
        return tags.stream().anyMatch(biome::is);
    }

    // Explicit pair so adding a command-only mount never puts it in the automatic pool.
    public static CaravanMount select(Holder<Biome> biome, RandomSource random) {
        return random.nextInt(100) < copperajahPercent(biome) ? COPPERAJAH : MAMOSWINE;
    }

    private static int copperajahPercent(Holder<Biome> biome) {
        if (matches(biome, FREEZING)) return 0;
        if (matches(biome, ARID)) return 100;
        if (matches(biome, COLD)) return 30;
        if (matches(biome, HOT)) return 70;
        if (matches(biome, TEMPERATE)) return 50;

        float temperature = biome.value().getBaseTemperature();
        if (!Float.isFinite(temperature)) return 50;
        if (temperature < 0.15F) return 0;
        if (temperature < 0.5F) return 30;
        return temperature < 1F ? 50 : 70;
    }
}
