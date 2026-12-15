package porker.pp_legendarydungeons.features.wtraders.json;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.server.PerformanceDiagnostics;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Converts loaded JSON trader profiles and exact trade-pool references into
 * MerchantOffers.
 *
 * Supported in this version:
 * - direct_item
 * - pool_roll
 * - generated_map, if the caller supplies an already generated map ItemStack
 *
 * Pool-roll trade entries can sell either:
 * - a direct item id via "item"
 * - a generated ItemStack via "loot_table"
 *
 * Loot table entries are intended for functional maps, enchanted tools, custom
 * components, custom names/lore, random enchantments, or other advanced stacks.
 */
public final class WTraderJsonTradeGenerator {
    private static final float DEFAULT_PRICE_MULTIPLIER = 0.05F;

    /**
     * Pools with this tag are excluded from broad wandering-trader pool rolls.
     * They can still be requested directly by id through createOfferFromPool().
     */
    private static final String VILLAGER_ONLY_TAG = "villager_only";

    private static final LootTableStackProvider NO_LOOT_TABLE_STACK_PROVIDER =
            lootTableId -> {
                LegendaryDungeons.LOGGER.warn(
                        "[WTrader JSON] Trade requested loot_table {}, but no loot table stack provider was supplied.",
                        lootTableId
                );
                return Optional.empty();
            };

    private WTraderJsonTradeGenerator() {
    }

    @FunctionalInterface
    public interface LootTableStackProvider {
        Optional<ItemStack> generate(String lootTableId);
    }

    public static MerchantOffers createOffersForProfile(
            RandomSource random,
            TraderProfileJson profile
    ) {
        return createOffersForProfile(
                random,
                profile,
                Map.of(),
                NO_LOOT_TABLE_STACK_PROVIDER
        );
    }

    public static MerchantOffers createOffersForProfile(
            RandomSource random,
            TraderProfileJson profile,
            Map<ResourceLocation, ItemStack> generatedMaps
    ) {
        return createOffersForProfile(
                random,
                profile,
                generatedMaps,
                NO_LOOT_TABLE_STACK_PROVIDER
        );
    }

    public static MerchantOffers createOffersForProfile(
            RandomSource random,
            TraderProfileJson profile,
            Map<ResourceLocation, ItemStack> generatedMaps,
            LootTableStackProvider lootTableStackProvider
    ) {
        long start = PerformanceDiagnostics.start();
        MerchantOffers offers = new MerchantOffers();

        if (profile == null) {
            return offers;
        }

        LootTableStackProvider safeLootTableStackProvider =
                lootTableStackProvider == null
                        ? NO_LOOT_TABLE_STACK_PROVIDER
                        : lootTableStackProvider;

        int totalTrades = Math.max(
                1,
                profile.totalTradesOrDefault(Integer.MAX_VALUE)
        );

        for (TraderTradeJson guaranteedTrade : profile.guaranteedTradesOrEmpty()) {
            if (offers.size() >= totalTrades) {
                break;
            }

            addGuaranteedTrade(
                    random,
                    offers,
                    totalTrades,
                    profile,
                    guaranteedTrade,
                    generatedMaps,
                    safeLootTableStackProvider
            );
        }

        for (TraderRandomSlotJson randomSlot : profile.randomSlotsOrEmpty()) {
            if (offers.size() >= totalTrades) break;
            addPoolRolls(random, offers, totalTrades, randomSlot.countOrDefault(1),
                    randomSlot.categoryFilterMode, randomSlot.categoriesOrEmpty(),
                    randomSlot.tagFilterMode, randomSlot.tagsOrEmpty(), safeLootTableStackProvider);
        }

        PerformanceDiagnostics.trader(start);
        return offers;
    }

    /**
     * Generates exactly one offer from one named trade pool.
     *
     * <p>This is the entry point used by vanilla villager trade factories. It
     * deliberately bypasses the broad category/tag pool search, so a pool tagged
     * villager_only can still be requested directly.</p>
     */
    public static Optional<MerchantOffer> createOfferFromPool(
            RandomSource random,
            ResourceLocation poolId,
            LootTableStackProvider lootTableStackProvider
    ) {
        if (poolId == null) {
            return Optional.empty();
        }

        Optional<TradePoolJson> pool = WTraderJsonRegistry.getTradePool(poolId);

        if (pool.isEmpty()) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] Direct trade request referenced missing pool {}.",
                    poolId
            );
            return Optional.empty();
        }

        LootTableStackProvider safeLootTableStackProvider =
                lootTableStackProvider == null
                        ? NO_LOOT_TABLE_STACK_PROVIDER
                        : lootTableStackProvider;

        List<TradeEntryJson> validEntries = new ArrayList<>();

        for (TradeEntryJson entry : pool.get().entriesOrEmpty()) {
            if (entry == null || entry.weightOrDefault(0) <= 0) {
                continue;
            }

            if (!entry.hasItem() && !entry.hasLootTable()) {
                continue;
            }

            validEntries.add(entry);
        }

        return createOfferFromResolvedPool(
                random,
                pool.get(),
                validEntries,
                safeLootTableStackProvider
        );
    }

    private static void addGuaranteedTrade(
            RandomSource random,
            MerchantOffers offers,
            int totalTrades,
            TraderProfileJson profile,
            TraderTradeJson trade,
            Map<ResourceLocation, ItemStack> generatedMaps,
            LootTableStackProvider lootTableStackProvider
    ) {
        if (trade == null || !trade.hasType()) {
            return;
        }

        switch (trade.type) {
            case WTraderJsonTradeTypes.DIRECT_ITEM ->
                    createDirectItemOffer(random, trade).ifPresent(offers::add);

            case WTraderJsonTradeTypes.POOL_ROLL ->
                    addPoolRolls(random, offers, totalTrades, trade.countOrDefault(1),
                            trade.categoryFilterMode, trade.categoriesOrEmpty(),
                            trade.tagFilterMode, trade.tagsOrEmpty(), lootTableStackProvider);

            case WTraderJsonTradeTypes.GENERATED_MAP ->
                    createGeneratedMapOffer(
                            random,
                            profile,
                            trade,
                            generatedMaps
                    ).ifPresent(offers::add);

            default -> LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] Profile {} has unsupported trade type: {}",
                    profile.id,
                    trade.type
            );
        }
    }

    private static Optional<MerchantOffer> createDirectItemOffer(
            RandomSource random,
            TraderTradeJson trade
    ) {
        if (WTraderJsonValues.isBlank(trade.sellItem)) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] direct_item trade is missing sell_item."
            );
            return Optional.empty();
        }

        Item item = itemFromId(trade.sellItem);

        if (item == Items.AIR) {
            return Optional.empty();
        }

        int sellCount = randomBetween(
                random,
                trade.sellCountMinOrDefault(1),
                trade.sellCountMaxOrDefault(1)
        );
        ItemStack sellStack = new ItemStack(item, sellCount);

        return createOfferFromStack(
                random,
                trade.basePrice,
                trade.secondaryPrice,
                sellStack,
                trade.maxUsesMinOrDefault(1),
                trade.maxUsesMaxOrDefault(1),
                trade.xpOrDefault(0)
        );
    }

    private static Optional<MerchantOffer> createGeneratedMapOffer(
            RandomSource random,
            TraderProfileJson profile,
            TraderTradeJson trade,
            Map<ResourceLocation, ItemStack> generatedMaps
    ) {
        if (WTraderJsonValues.isBlank(trade.mapOffer)) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] generated_map trade in profile {} is missing map_offer.",
                    profile.id
            );
            return Optional.empty();
        }

        ResourceLocation mapOfferId;

        try {
            mapOfferId = ResourceLocation.parse(trade.mapOffer);
        } catch (Exception exception) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] generated_map trade in profile {} has invalid map_offer id: {}",
                    profile.id,
                    trade.mapOffer
            );
            return Optional.empty();
        }

        ItemStack generatedMap = generatedMaps.get(mapOfferId);

        if (generatedMap == null || generatedMap.isEmpty()) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] Profile {} requested generated map {}, but no generated map ItemStack was supplied.",
                    profile.id,
                    mapOfferId
            );
            return Optional.empty();
        }

        return createOfferFromStack(
                random,
                trade.basePrice,
                trade.secondaryPrice,
                generatedMap.copy(),
                trade.maxUsesMinOrDefault(1),
                trade.maxUsesMaxOrDefault(1),
                trade.xpOrDefault(0)
        );
    }

    private record PoolMatch(TradePoolJson pool, List<TradeEntryJson> entries) {}

    // Eligibility is constant within this slot. Roll the pool, entry, loot and price anew each time.
    private static void addPoolRolls(
            RandomSource random,
            MerchantOffers offers,
            int totalTrades,
            int count,
            String categoryFilterMode,
            List<String> categories,
            String tagFilterMode,
            List<String> tags,
            LootTableStackProvider lootTableStackProvider
    ) {
        List<PoolMatch> matchingPools = new ArrayList<>();
        int examined = 0;

        for (TradePoolJson pool : WTraderJsonRegistry.tradePools().values()) {
            if (pool == null) {
                continue;
            }

            /*
             * "villager_only" is an actual usage restriction, not just a label.
             * This keeps profession-specific pools out of broad custom WTrader
             * random slots while still allowing exact pool-id requests.
             */
            if (pool.tagsOrEmpty().contains(VILLAGER_ONLY_TAG)) {
                continue;
            }

            if (!WTraderTradeFilter.matchesCategory(
                    categoryFilterMode,
                    categories,
                    pool.category
            )) {
                continue;
            }

            if (PerformanceDiagnostics.ENABLED) examined += pool.entriesOrEmpty().size();
            List<TradeEntryJson> entries = matchingEntries(pool, tagFilterMode, tags);
            if (!entries.isEmpty()) matchingPools.add(new PoolMatch(pool, entries));
        }
        PerformanceDiagnostics.poolFilter(examined);

        int rolls = Math.max(1, count);
        for (int i = 0; i < rolls && offers.size() < totalTrades; i++) {
            Optional<PoolMatch> picked = WTraderWeightedPicker.pick(random, matchingPools,
                    match -> match.pool().categoryWeightOrDefault(0));
            if (picked.isEmpty()) {
                LegendaryDungeons.LOGGER.warn(
                        "[WTrader JSON] No trade pools matched category filter {} {} and tag filter {} {}.",
                        categoryFilterMode, categories, tagFilterMode, tags);
                return;
            }
            PoolMatch match = picked.get();
            createOfferFromResolvedPool(random, match.pool(), match.entries(), lootTableStackProvider)
                    .ifPresent(offers::add);
        }
    }

    private static Optional<MerchantOffer> createOfferFromResolvedPool(
            RandomSource random,
            TradePoolJson pool,
            List<TradeEntryJson> entries,
            LootTableStackProvider lootTableStackProvider
    ) {
        Optional<TradeEntryJson> pickedEntry = WTraderWeightedPicker.pick(
                random,
                entries,
                entry -> entry.weightOrDefault(0)
        );

        if (pickedEntry.isEmpty()) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] Trade pool {} had no weighted matching entries.",
                    pool.id
            );
            return Optional.empty();
        }

        TradeEntryJson entry = pickedEntry.get();
        Optional<ItemStack> sellStack = createSellStackFromEntry(
                random,
                entry,
                lootTableStackProvider
        );

        if (sellStack.isEmpty()) {
            return Optional.empty();
        }

        return createOfferFromStack(
                random,
                pool.basePrice,
                pool.secondaryPrice,
                sellStack.get(),
                entry.maxUsesMinOrDefault(1),
                entry.maxUsesMaxOrDefault(1),
                entry.xpOrDefault(0),
                pool.priceMultiplierOrDefault(DEFAULT_PRICE_MULTIPLIER)
        );
    }

    private static Optional<ItemStack> createSellStackFromEntry(
            RandomSource random,
            TradeEntryJson entry,
            LootTableStackProvider lootTableStackProvider
    ) {
        int sellCount = randomBetween(
                random,
                entry.countMinOrDefault(1),
                entry.countMaxOrDefault(1)
        );

        if (entry.hasLootTable()) {
            Optional<ItemStack> generatedStack =
                    lootTableStackProvider.generate(entry.lootTable);

            if (generatedStack.isEmpty() || generatedStack.get().isEmpty()) {
                LegendaryDungeons.LOGGER.warn(
                        "[WTrader JSON] Loot table entry {} did not generate a usable ItemStack.",
                        entry.lootTable
                );
                return Optional.empty();
            }

            ItemStack sellStack = generatedStack.get().copy();
            sellStack.setCount(sellCount);
            return Optional.of(sellStack);
        }

        Item item = itemFromId(entry.item);

        if (item == Items.AIR) {
            return Optional.empty();
        }

        return Optional.of(new ItemStack(item, sellCount));
    }

    private static List<TradeEntryJson> matchingEntries(
            TradePoolJson pool,
            String tagFilterMode,
            List<String> tags
    ) {
        List<TradeEntryJson> matching = new ArrayList<>();

        for (TradeEntryJson entry : pool.entriesOrEmpty()) {
            if (entry == null) {
                continue;
            }

            if (tags.isEmpty()) {
                matching.add(entry);
                continue;
            }
            List<String> combinedTags = new ArrayList<>();
            combinedTags.addAll(pool.tagsOrEmpty());
            combinedTags.addAll(entry.tagsOrEmpty());

            if (WTraderTradeFilter.matchesTags(
                    tagFilterMode,
                    tags,
                    combinedTags
            )) {
                matching.add(entry);
            }
        }

        return matching;
    }

    private static Optional<MerchantOffer> createOfferFromStack(
            RandomSource random,
            TradePriceJson basePrice,
            TradePriceJson secondaryPrice,
            ItemStack sellStack,
            int maxUsesMin,
            int maxUsesMax,
            int xp
    ) {
        return createOfferFromStack(
                random,
                basePrice,
                secondaryPrice,
                sellStack,
                maxUsesMin,
                maxUsesMax,
                xp,
                DEFAULT_PRICE_MULTIPLIER
        );
    }

    private static Optional<MerchantOffer> createOfferFromStack(
            RandomSource random,
            TradePriceJson basePrice,
            TradePriceJson secondaryPrice,
            ItemStack sellStack,
            int maxUsesMin,
            int maxUsesMax,
            int xp,
            float priceMultiplier
    ) {
        Optional<ItemCost> baseCost = createItemCost(random, basePrice);

        if (baseCost.isEmpty()) {
            return Optional.empty();
        }

        int maxUses = randomBetween(random, maxUsesMin, maxUsesMax);
        int safeXp = Math.max(0, xp);
        float safePriceMultiplier = priceMultiplier;

        if (!Float.isFinite(safePriceMultiplier)
                || safePriceMultiplier < 0.0F
                || safePriceMultiplier > 1.0F) {
            safePriceMultiplier = DEFAULT_PRICE_MULTIPLIER;
        }

        if (secondaryPrice == null) {
            return Optional.of(new MerchantOffer(
                    baseCost.get(),
                    sellStack,
                    maxUses,
                    safeXp,
                    safePriceMultiplier
            ));
        }

        Optional<ItemCost> secondaryCost = createItemCost(
                random,
                secondaryPrice
        );

        if (secondaryCost.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(new MerchantOffer(
                baseCost.get(),
                secondaryCost,
                sellStack,
                maxUses,
                safeXp,
                safePriceMultiplier
        ));
    }

    private static Optional<ItemCost> createItemCost(
            RandomSource random,
            TradePriceJson price
    ) {
        if (price == null || !price.hasItem()) {
            return Optional.empty();
        }

        Item item = itemFromId(price.item);

        if (item == Items.AIR) {
            return Optional.empty();
        }

        int count = price.countOrDefault(1);
        int min = count + price.varianceMinOrDefault(0);
        int max = count + price.varianceMaxOrDefault(0);
        int finalCount = randomBetween(random, min, max);

        finalCount = Math.max(1, Math.min(64, finalCount));

        return Optional.of(new ItemCost(item, finalCount));
    }

    private static Item itemFromId(String itemId) {
        try {
            ResourceLocation id = ResourceLocation.parse(itemId);
            Item item = BuiltInRegistries.ITEM.get(id);

            if (item == Items.AIR
                    && !id.equals(ResourceLocation.withDefaultNamespace("air"))) {
                LegendaryDungeons.LOGGER.warn(
                        "[WTrader JSON] Item id {} resolved to minecraft:air.",
                        itemId
                );
                return Items.AIR;
            }

            return item;
        } catch (Exception exception) {
            LegendaryDungeons.LOGGER.warn(
                    "[WTrader JSON] Invalid item id: {}",
                    itemId
            );
            return Items.AIR;
        }
    }

    private static int randomBetween(
            RandomSource random,
            int min,
            int max
    ) {
        if (min > max) {
            int oldMin = min;
            min = max;
            max = oldMin;
        }

        if (min == max) {
            return min;
        }

        return min + random.nextInt(max - min + 1);
    }
}
