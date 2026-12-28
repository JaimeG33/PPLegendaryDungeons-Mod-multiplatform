package porker.pp_legendarydungeons.setup;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import porker.pp_legendarydungeons.world_events.EventBlock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.blocks.CrystalRubbleBlock;
import porker.pp_legendarydungeons.blocks.SuspiciousStoneBlock;
import porker.pp_legendarydungeons.blocks.animated_blocks.crystal_heart.CrystalHeartBlock;
import porker.pp_legendarydungeons.blocks.dungeon_rules.DungeonRuleParentBlock;
import porker.pp_legendarydungeons.blocks.dungeon_rules.DungeonRuleZoneBlock;
import porker.pp_legendarydungeons.moves.MoveControllerBlock;
import porker.pp_legendarydungeons.tidal.TidalCrystalBlock;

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

    public static final RegistrySupplier<TidalCrystalBlock> TIDAL_CRYSTAL = BLOCKS.register("tidal_crystal",
            () -> new TidalCrystalBlock(tidalProperties(), false));
    public static final RegistrySupplier<BlockItem> TIDAL_CRYSTAL_ITEM = ITEMS.register("tidal_crystal",
            () -> new BlockItem(TIDAL_CRYSTAL.get(), new Item.Properties()));
    public static final RegistrySupplier<TidalCrystalBlock> INVERTED_TIDAL_CRYSTAL =
            BLOCKS.register("inverted_tidal_crystal", () -> new TidalCrystalBlock(tidalProperties(), true));
    public static final RegistrySupplier<BlockItem> INVERTED_TIDAL_CRYSTAL_ITEM =
            ITEMS.register("inverted_tidal_crystal", () -> new BlockItem(INVERTED_TIDAL_CRYSTAL.get(), new Item.Properties()));

    private static BlockBehaviour.Properties tidalProperties() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.PRISMARINE)
                // Flowing fluids check solidity even when the player collision shape is empty.
                .forceSolidOn()
                .isSuffocating((state, level, pos) -> !state.getValue(TidalCrystalBlock.PASS_THROUGH))
                .isViewBlocking((state, level, pos) -> !state.getValue(TidalCrystalBlock.PASS_THROUGH))
                .strength(3.0F, 3_600_000.0F).requiresCorrectToolForDrops().sound(SoundType.AMETHYST)
                .lightLevel(state -> state.getValue(TidalCrystalBlock.ACTIVE) ? 7 : 0);
    }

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

    public static final RegistrySupplier<Block> DEPLETED_RUBBLE = BLOCKS.register("depleted_rubble_pile",
            () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.GRAVEL).noOcclusion().noLootTable()));
    public static final RegistrySupplier<BlockItem> DEPLETED_RUBBLE_ITEM = ITEMS.register("depleted_rubble_pile",
            () -> new BlockItem(DEPLETED_RUBBLE.get(), new Item.Properties()));

    public record RubblePile(String id, String table, RegistrySupplier<BrushableBlock> block,
                             RegistrySupplier<BlockItem> item) {}

    public static final RubblePile CRYSTAL_RUBBLE = rubble("crystal_rubble_pile", "dig_standard_rubble");
    // Old blocks and items still resolve in saves. New builds use one block with a LootTable.
    public static final List<RubblePile> RUBBLE_PILES = List.of(
            CRYSTAL_RUBBLE,
            rubble("rare_crystal_rubble_pile", "dig_standard_rubble2"),
            rubble("secret_crystal_rubble_pile", "dig_secret_rubble"),
            rubble("royal_crystal_rubble_pile", "dig_royal_rubble")
    );

    private static RubblePile rubble(String id, String archaeology) {
        String table = LegendaryDungeons.MOD_ID + ":dungeons/crystal_caves/" + archaeology;
        RegistrySupplier<BrushableBlock> block = BLOCKS.register(id, CrystalRubbleBlock::new);
        // Set the default on the item only. Never reset partially excavated blocks on load.
        RegistrySupplier<BlockItem> item = ITEMS.register(id, () -> {
            CompoundTag data = new CompoundTag();
            data.putString("id", "minecraft:brushable_block");
            data.putString("LootTable", table);
            return new BlockItem(block.get(), new Item.Properties()
                    .component(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data)));
        });
        return new RubblePile(id, table, block, item);
    }

    public static final RegistrySupplier<SuspiciousStoneBlock> SUSPICIOUS_STONE =
            BLOCKS.register("suspicious_stone", () -> new SuspiciousStoneBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.OBSIDIAN).noLootTable()
            ));

    public static final RegistrySupplier<BlockItem> SUSPICIOUS_STONE_ITEM =
            ITEMS.register("suspicious_stone", () -> new BlockItem(SUSPICIOUS_STONE.get(), new Item.Properties()));

    public static final RegistrySupplier<EventBlock> DIG_SITE = BLOCKS.register("dig_site", () ->
            new EventBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COARSE_DIRT).noLootTable()));
    public static final RegistrySupplier<EventBlock> POST = BLOCKS.register("caravan_post", () ->
            new porker.pp_legendarydungeons.world_events.CaravanPostBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.LECTERN).noOcclusion()));
    public static final RegistrySupplier<EventBlock> EVENT = BLOCKS.register("world_event_controller", () ->
            new EventBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.REINFORCED_DEEPSLATE).noOcclusion().noLootTable()));
    public static final RegistrySupplier<BlockItem> POST_ITEM = ITEMS.register("caravan_post", () ->
            new BlockItem(POST.get(), new Item.Properties()));
    public static final RegistrySupplier<BlockItem> EVENT_ITEM = ITEMS.register("world_event_controller", () ->
            new BlockItem(EVENT.get(), new Item.Properties()));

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
