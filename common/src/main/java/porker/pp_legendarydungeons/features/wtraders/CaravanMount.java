package porker.pp_legendarydungeons.features.wtraders;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.resources.ResourceLocation;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.Locale;

/** Seat coordinates are model pixels. Trader lift is in villager model pixels. */
public enum CaravanMount {
    COPPERAJAH("Copperajah", "pp_copperajah_seat", "torso", 61F, 4F, 5F),
    MAMOSWINE("Mamoswine", "seat_1", "chest", 55.5F, -9F, 5F),
    DONPHAN("Donphan", "seat_1", "tread", 26F, 1.5F, 5F);

    public final String displayName;
    public final ResourceLocation species;
    public final ResourceLocation profile;
    public final String seat;
    public final String bone;
    public final String traderLocator;
    public final float seatY, seatZ, traderLift;
    private static final CaravanMount[] TYPES = values();

    CaravanMount(String displayName, String seat, String bone, float seatY, float seatZ, float traderLift) {
        String path = name().toLowerCase(Locale.ROOT);
        this.displayName = displayName;
        this.species = ResourceLocation.fromNamespaceAndPath("cobblemon", path);
        this.profile = ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "wtrader/" + path);
        this.seat = seat;
        this.bone = bone;
        this.traderLocator = "pp_" + path + "_seat";
        this.seatY = seatY;
        this.seatZ = seatZ;
        this.traderLift = traderLift;
    }

    // Cobblemon already applies base scale and the individual size to the live hitbox.
    public double modelScale(PokemonEntity mount) {
        return mount.getBbHeight() / mount.getForm().getHitbox().height();
    }

    public static CaravanMount of(PokemonEntity mount) {
        return forSpecies(mount.getPokemon().getSpecies().getResourceIdentifier());
    }

    public static CaravanMount forSpecies(ResourceLocation id) {
        for (var type : TYPES) {
            if (type.species.equals(id)) return type;
        }
        return null;
    }
}
