package porker.pp_legendarydungeons.setup;

import dev.architectury.core.item.ArchitecturySpawnEggItem;
import dev.architectury.registry.level.entity.EntityAttributeRegistry;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.item.Item;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.entities.PillagerPirate;
import porker.pp_legendarydungeons.entities.PirateTrident;
import porker.pp_legendarydungeons.entities.PirateGrapple;
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;

public final class PillagerPirates {
    public static final double SCALE = 1.2;
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ENTITY_TYPE);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);

    public static final RegistrySupplier<EntityType<PirateGrapple>> GRAPPLE =
            ENTITIES.register("pirate_grapple", () -> EntityType.Builder
                    .<PirateGrapple>of(PirateGrapple::new, MobCategory.MISC)
                    .sized(.25f,.25f).noSave().clientTrackingRange(8).updateInterval(1)
                    .build(LegendaryDungeons.MOD_ID + ":pirate_grapple"));

    public static final RegistrySupplier<EntityType<PirateTrident>> STORM =
            ENTITIES.register("pirate_storm_trident", () -> EntityType.Builder
                    .<PirateTrident>of(PirateTrident::new, MobCategory.MISC)
                    .sized(.5f,.5f).clientTrackingRange(8).updateInterval(1)
                    .build(LegendaryDungeons.MOD_ID + ":pirate_storm_trident"));

    public static final RegistrySupplier<EntityType<PillagerPirate>> PIRATE =
            ENTITIES.register("pillager_pirate", () -> EntityType.Builder
                    .<PillagerPirate>of(PillagerPirate::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F).passengerAttachments(2.0F).ridingOffset(-0.6F)
                    .clientTrackingRange(8).build(LegendaryDungeons.MOD_ID + ":pillager_pirate"));
    public static final RegistrySupplier<ArchitecturySpawnEggItem> SPAWN_EGG =
            ITEMS.register("pillager_pirate_spawn_egg", () -> new ArchitecturySpawnEggItem(
                    PIRATE, 0x1E1F24, 0xC7B46B, new Item.Properties()));
    public static final RegistrySupplier<PillagerPirateStandItem> STAND =
            ITEMS.register("pillager_pirate_armor_stand", PillagerPirateStandItem::new);

    private PillagerPirates() {}

    public static void register() {
        ENTITIES.register();
        EntityAttributeRegistry.register(PIRATE, () -> Pillager.createAttributes().add(Attributes.SCALE, SCALE)
                .add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 15)
                .add(Attributes.ARMOR_TOUGHNESS, 5)
                .add(Attributes.MOVEMENT_SPEED, 0.40).add(Attributes.KNOCKBACK_RESISTANCE, 0.15)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.60).add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.FOLLOW_RANGE, 32));
        ITEMS.register();
    }
}
