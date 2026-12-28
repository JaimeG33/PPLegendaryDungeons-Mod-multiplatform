package porker.pp_legendarydungeons.setup;

import porker.pp_legendarydungeons.tidal.TidalCrystal;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import porker.pp_legendarydungeons.world_events.EventBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import porker.pp_legendarydungeons.moves.MoveController;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.blocks.entity.DungeonRuleParentBlockEntity;
import porker.pp_legendarydungeons.blocks.entity.DungeonRuleZoneBlockEntity;
import porker.pp_legendarydungeons.blocks.entity.animated_blocks.crystal_heart.CrystalHeartBlockEntity;

/**
 * Shared Architectury registration for block-entity types.
 */
public final class ModBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(
                    LegendaryDungeons.MOD_ID,
                    Registries.BLOCK_ENTITY_TYPE
            );

    public static final RegistrySupplier<BlockEntityType<TidalCrystal>> TIDAL_CRYSTAL =
            BLOCK_ENTITY_TYPES.register("tidal_crystal", () -> BlockEntityType.Builder
                    .of(TidalCrystal::new, ModBlocks.TIDAL_CRYSTAL.get(), ModBlocks.INVERTED_TIDAL_CRYSTAL.get())
                    .build(null));

    public static final RegistrySupplier<BlockEntityType<DungeonRuleParentBlockEntity>>
            DUNGEON_RULE_PARENT = BLOCK_ENTITY_TYPES.register(
                    "dungeon_rule_parent",
                    () -> BlockEntityType.Builder
                            .of(
                                    DungeonRuleParentBlockEntity::new,
                                    ModBlocks.DUNGEON_RULE_PARENT.get()
                            )
                            .build(null)
            );

    public static final RegistrySupplier<BlockEntityType<DungeonRuleZoneBlockEntity>>
            DUNGEON_RULE_ZONE = BLOCK_ENTITY_TYPES.register(
                    "dungeon_rule_zone",
                    () -> BlockEntityType.Builder
                            .of(
                                    DungeonRuleZoneBlockEntity::new,
                                    ModBlocks.DUNGEON_RULE_ZONE.get()
                            )
                            .build(null)
            );

    public static final RegistrySupplier<BlockEntityType<CrystalHeartBlockEntity>>
            CRYSTAL_HEART = BLOCK_ENTITY_TYPES.register(
                    "crystal_heart",
                    () -> BlockEntityType.Builder
                            .of(
                                    CrystalHeartBlockEntity::new,
                                    ModBlocks.CRYSTAL_HEART.get(),
                                    ModBlocks.CRYSTAL_HEART_B.get(),
                                    ModBlocks.CRYSTAL_HEART_C.get()
                            )
                            .build(null)
            );

    public static final RegistrySupplier<BlockEntityType<EventBlock.Anchor>> EVENT =
            BLOCK_ENTITY_TYPES.register("world_event_controller", () -> BlockEntityType.Builder
                    .of(EventBlock.Anchor::new, ModBlocks.DIG_SITE.get(), ModBlocks.POST.get(), ModBlocks.EVENT.get()).build(null));

    public static final RegistrySupplier<BlockEntityType<MoveController>> MOVE_CONTROLLER =
            BLOCK_ENTITY_TYPES.register("move_controller", () -> BlockEntityType.Builder
                    .of(MoveController::new, ModBlocks.MOVE_CONTROLLER.get()).build(null));

    private static boolean registered = false;

    private ModBlockEntities() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;
        BLOCK_ENTITY_TYPES.register();
    }
}
