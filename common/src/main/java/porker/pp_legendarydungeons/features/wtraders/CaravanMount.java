package porker.pp_legendarydungeons.features.wtraders;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.Locale;

/** Seat coordinates are model pixels. Trader lift is in villager model pixels. */
public enum CaravanMount {
    COPPERAJAH("Copperajah", "pp_copperajah_seat", "torso", 61F, 4F, 5F),
    MAMOSWINE("Mamoswine", "seat_1", "chest", 55.5F, -9F, 5F),
    // The tread spins with torso_front during ground_run. Keep the trader above the stable torso.
    DONPHAN("Donphan", "seat_1", "torso", 26F, 0.5F, 5F);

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

    /** Shared by the server and clients still waiting for the animated seat locator. */
    public void positionTrader(PokemonEntity mount, Entity rider, Entity.MoveFunction move) {
        double angle = Math.toRadians(mount.yBodyRot);
        double scale = modelScale(mount);
        double rear = seatZ / 16.0 * scale;
        move.accept(rider, mount.getX() + Math.sin(angle) * rear,
                mount.getY() + seatY / 16.0 * scale - 0.35,
                mount.getZ() - Math.cos(angle) * rear);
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
