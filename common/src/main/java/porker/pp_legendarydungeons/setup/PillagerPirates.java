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
import porker.pp_legendarydungeons.items.PillagerPirateStandItem;

public final class PillagerPirates {
    public static final double SCALE = 1.2;
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ENTITY_TYPE);
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);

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
        EntityAttributeRegistry.register(PIRATE, () -> Pillager.createAttributes().add(Attributes.SCALE, SCALE));
        ITEMS.register();
    }
}
