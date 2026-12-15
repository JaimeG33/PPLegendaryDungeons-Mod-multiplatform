package porker.pp_legendarydungeons.setup;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.moves.MoveControllerBlock;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.blocks.animated_blocks.crystal_heart.CrystalHeartBlock;
import porker.pp_legendarydungeons.blocks.dungeon_rules.DungeonRuleParentBlock;
import porker.pp_legendarydungeons.blocks.dungeon_rules.DungeonRuleZoneBlock;

/**
 * Shared Architectury registration for the dungeon controller blocks, animated
 * world objects, and their corresponding block items.
 *
 * <p>The public fields are registry suppliers rather than eagerly constructed
 * instances. Call sites must use {@link RegistrySupplier#get()} only after the
 * registries have been initialized.</p>
 */
public final class ModBlocks {
    private static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.BLOCK);

    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(LegendaryDungeons.MOD_ID, Registries.ITEM);

    public static final RegistrySupplier<DungeonRuleParentBlock> DUNGEON_RULE_PARENT =
            BLOCKS.register(
                    "dungeon_rule_parent",
                    () -> new DungeonRuleParentBlock(controllerProperties())
            );

    public static final RegistrySupplier<DungeonRuleZoneBlock> DUNGEON_RULE_ZONE =
            BLOCKS.register(
                    "dungeon_rule_zone",
                    () -> new DungeonRuleZoneBlock(controllerProperties())
            );

    public static final RegistrySupplier<CrystalHeartBlock> CRYSTAL_HEART =
            BLOCKS.register(
                    "crystal_heart",
                    () -> new CrystalHeartBlock(animatedDecorationProperties())
            );

    public static final RegistrySupplier<CrystalHeartBlock> CRYSTAL_HEART_B =
            BLOCKS.register(
                    "crystal_heart_b",
                    () -> new CrystalHeartBlock(animatedDecorationProperties())
            );

    public static final RegistrySupplier<CrystalHeartBlock> CRYSTAL_HEART_C =
            BLOCKS.register(
                    "crystal_heart_c",
                    () -> new CrystalHeartBlock(animatedDecorationProperties())
            );

    public static final RegistrySupplier<BlockItem> DUNGEON_RULE_PARENT_ITEM =
            ITEMS.register(
                    "dungeon_rule_parent",
                    () -> new BlockItem(
                            DUNGEON_RULE_PARENT.get(),
                            new Item.Properties()
                    )
            );

    public static final RegistrySupplier<BlockItem> DUNGEON_RULE_ZONE_ITEM =
            ITEMS.register(
                    "dungeon_rule_zone",
                    () -> new BlockItem(
                            DUNGEON_RULE_ZONE.get(),
                            new Item.Properties()
                    )
            );

    public static final RegistrySupplier<BlockItem> CRYSTAL_HEART_ITEM =
            ITEMS.register(
                    "crystal_heart",
                    () -> new BlockItem(
                            CRYSTAL_HEART.get(),
                            new Item.Properties()
                    )
            );

    public static final RegistrySupplier<BlockItem> CRYSTAL_HEART_B_ITEM =
            ITEMS.register(
                    "crystal_heart_b",
                    () -> new BlockItem(
                            CRYSTAL_HEART_B.get(),
                            new Item.Properties()
                    )
            );

    public static final RegistrySupplier<BlockItem> CRYSTAL_HEART_C_ITEM =
            ITEMS.register(
                    "crystal_heart_c",
                    () -> new BlockItem(
                            CRYSTAL_HEART_C.get(),
                            new Item.Properties()
                    )
            );

    public static final RegistrySupplier<BrushableBlock> CRYSTAL_RUBBLE_PILE =
            BLOCKS.register("crystal_rubble_pile", () -> new BrushableBlock(
                    Blocks.GRAVEL, SoundEvents.BRUSH_GRAVEL, SoundEvents.BRUSH_GRAVEL_COMPLETED,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SUSPICIOUS_GRAVEL)
                            .noOcclusion().noLootTable()
            ));

    public static final RegistrySupplier<BlockItem> CRYSTAL_RUBBLE_PILE_ITEM =
            ITEMS.register("crystal_rubble_pile", () -> new BlockItem(
                    CRYSTAL_RUBBLE_PILE.get(), rubbleItemProperties()
            ));

    // Supply the default only on new items. Loaded, partially brushed blocks must
    // keep their existing rolled item rather than acquiring a new loot table.
    private static Item.Properties rubbleItemProperties() {
        CompoundTag data = new CompoundTag();
        data.putString("id", "minecraft:brushable_block");
        data.putString("LootTable", LegendaryDungeons.MOD_ID + ":dungeons/crystal_caves/dig_standard_rubble");
        return new Item.Properties().component(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
    }

    public static final RegistrySupplier<SuspiciousStoneBlock> SUSPICIOUS_STONE =
            BLOCKS.register("suspicious_stone", () -> new SuspiciousStoneBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.OBSIDIAN).noLootTable()
            ));

    public static final RegistrySupplier<BlockItem> SUSPICIOUS_STONE_ITEM =
            ITEMS.register("suspicious_stone", () -> new BlockItem(SUSPICIOUS_STONE.get(), new Item.Properties()));

    public static final RegistrySupplier<MoveControllerBlock> MOVE_CONTROLLER =
            BLOCKS.register("move_controller", () -> new MoveControllerBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BEDROCK).noLootTable()));

    public static final RegistrySupplier<BlockItem> MOVE_CONTROLLER_ITEM =
            ITEMS.register("move_controller", () -> new BlockItem(MOVE_CONTROLLER.get(), new Item.Properties()));

    // A regular Block avoids falling entities and keeps the opened route clear.
    public static final RegistrySupplier<Block> LOOSE_RUBBLE =
            BLOCKS.register("loose_rubble", () -> new Block(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.GRAVEL).strength(0.1F).noLootTable()));

    public static final RegistrySupplier<BlockItem> LOOSE_RUBBLE_ITEM =
            ITEMS.register("loose_rubble", () -> new BlockItem(LOOSE_RUBBLE.get(), new Item.Properties()));

    private static boolean registered = false;

    private ModBlocks() {
    }

    public static void register() {
        if (registered) {
            return;
        }

        registered = true;

        /*
         * Blocks register before block items so the item suppliers can safely
         * resolve their corresponding block on both supported loaders.
         */
        BLOCKS.register();
        ITEMS.register();
    }

    private static BlockBehaviour.Properties controllerProperties() {
        return BlockBehaviour.Properties.of()
                .strength(-1.0F, 3_600_000.0F)
                .noCollission()
                .noOcclusion()
                .noLootTable();
    }

    private static BlockBehaviour.Properties animatedDecorationProperties() {
        return BlockBehaviour.Properties.of()
                // Per-instance NBT can still make the heart effectively unbreakable.
                .strength(5.0F, 3_600_000.0F)
                .requiresCorrectToolForDrops()
                .lightLevel(state -> state.getValue(CrystalHeartBlock.LIGHT_LEVEL))
                .noCollission()
                .noOcclusion()
                .noLootTable();
    }
}
