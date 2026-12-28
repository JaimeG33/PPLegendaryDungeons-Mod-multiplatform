package porker.pp_legendarydungeons.pokemon.equipment;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import kotlin.Unit;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.features.wtraders.CaravanMount;
import porker.pp_legendarydungeons.items.CaravanSaddleItem;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/** The Pokémon owns the inventory, even when its world entity is recalled. */
public final class PokemonChest {
    private static final String KEY = "pp_legendarydungeons:chest";
    private static final String ASPECT = "pp-chested";
    private static final String COLOR_ASPECT = "pp-caravan-";
    private static final ResourceKey<LootTable> TRADER_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "caravans/copperajah_trader"));
    private static final Map<UUID, Cargo> OPEN = new HashMap<>();

    private PokemonChest() {}

    // Donphan retains command-created and legacy saddles, including their stored cargo.
    public static boolean canUseSaddle(PokemonEntity mount, Player player) {
        var type = CaravanMount.of(mount);
        return type != null && (type != CaravanMount.DONPHAN || player.isCreative());
    }

    public static boolean hasBlanket(PokemonEntity mount) {
        return mount.getAspects().contains(ASPECT);
    }

    public static void register() {
        SaddleAction.register();
        InteractionEvent.INTERACT_ENTITY.register(PokemonChest::interact);
        LifecycleEvent.SERVER_STOPPED.register(server -> OPEN.clear());
        CobblemonEvents.COSMETIC_ITEM_POST.subscribe(Priority.NORMAL, event -> {
            Pokemon pokemon = event.getPokemon();
            if (CaravanMount.forSpecies(pokemon.getSpecies().getResourceIdentifier()) == null) return Unit.INSTANCE;
            Entity source = cargoDropSource(pokemon);
            if (source == null || !(source.level() instanceof ServerLevel)) return Unit.INSTANCE;
            if (event.getReturned().is(CaravanSaddleItem.SADDLE.get()) && pokemon.getPersistentData().contains(KEY)) {
                detach(pokemon, source);
            }
            if (event.getReceived().is(CaravanSaddleItem.SADDLE.get())) {
                equip(pokemon, CaravanSaddleItem.color(event.getReceived()));
            }
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_SENT_POST.subscribe(Priority.NORMAL, event -> {
            restore(event.getPokemonEntity());
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_ENTITY_LOAD.subscribe(Priority.NORMAL, event -> {
            restore(event.getPokemonEntity());
            return Unit.INSTANCE;
        });
        // Capture transfers the same Pokémon, including its saddle, cargo and forced aspects.
        CobblemonEvents.POKEMON_FAINTED.subscribe(Priority.NORMAL, event -> {
            Pokemon pokemon = event.getPokemon();
            if (pokemon.getEntity() != null) dropWild(pokemon.getEntity());
            return Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.NORMAL, event -> {
            Pokemon pokemon = event.getKilled().getEffectedPokemon();
            if (pokemon.getEntity() != null) dropWild(pokemon.getEntity());
            return Unit.INSTANCE;
        });
    }

    // Separate returns avoid an ASM frame merge of PokemonEntity and ServerPlayer.
    // Architectury computes frames before NeoForge applies Cobblemon's access transformers.
    private static Entity cargoDropSource(Pokemon pokemon) {
        PokemonEntity mount = pokemon.getEntity();
        if (mount != null) return mount;
        return pokemon.getOwnerPlayer();
    }

    public static void equipTrader(ServerLevel level, PokemonEntity mount) {
        equipTrader(level,mount,null);
    }

    public static void equipTrader(ServerLevel level, PokemonEntity mount,String cargo) {
        var items = new SimpleContainer(27);
        var params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, mount.position())
                .withParameter(LootContextParams.THIS_ENTITY, mount)
                .create(LootContextParamSets.CHEST);
        level.getServer().reloadableRegistries().getLootTable(cargo==null ? TRADER_LOOT :
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,ResourceLocation.parse(cargo)))
                .fill(items, params, level.random.nextLong());
        var tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, items.getItems(), mount.registryAccess());
        mount.getPokemon().getPersistentData().put(KEY, tag);
        equipBlueSaddle(mount);
    }

    public static void equipBlueSaddle(PokemonEntity mount) {
        Pokemon pokemon = mount.getPokemon();
        pokemon.setCosmeticItem(CaravanSaddleItem.stack(DyeColor.BLUE));
        equip(pokemon, DyeColor.BLUE);
    }

    private static void restore(PokemonEntity mount) {
        if (!(mount.level() instanceof ServerLevel) || CaravanMount.of(mount) == null || mount.isBattleClone()) return;
        Pokemon pokemon = mount.getPokemon();
        var data = pokemon.getPersistentData();
        var stack = pokemon.getCosmeticItem();
        if (data.contains(KEY) && !data.getCompound(KEY).getBoolean("Cosmetic")) {
            // Migrate old wheel saddles without replacing another cosmetic.
            var saddle = CaravanSaddleItem.stack(DyeColor.byName(data.getCompound(KEY).getString("Color"), DyeColor.BLUE));
            if (stack.isEmpty()) {
                pokemon.setCosmeticItem(saddle);
                stack = saddle;
            } else if (!stack.is(CaravanSaddleItem.SADDLE.get())) {
                detach(pokemon, mount);
                mount.spawnAtLocation(saddle);
                return;
            }
        }
        if (stack.is(CaravanSaddleItem.SADDLE.get())) {
            equip(pokemon, CaravanSaddleItem.color(stack));
        } else if (data.contains(KEY)) {
            detach(pokemon, mount);
        }
    }

    private static void equip(Pokemon pokemon, DyeColor color) {
        var tag = pokemon.getPersistentData().getCompound(KEY);
        tag.putBoolean("Cosmetic", true);
        tag.putString("Color", color.getName());
        pokemon.getPersistentData().put(KEY, tag);
        var aspects = new HashSet<>(pokemon.getForcedAspects());
        aspects.removeIf(aspect -> aspect.startsWith(COLOR_ASPECT));
        aspects.add(ASPECT);
        aspects.add(COLOR_ASPECT + color.getName());
        pokemon.setForcedAspects(aspects);
        pokemon.onChange(null);
    }

    private static boolean accessible(PokemonEntity mount, Player player) {
        if (!mount.isAlive() || mount.isBusy() || mount.isBattling() || mount.isBattleClone()
                || mount.getBeamMode() != 0 || !player.isAlive() || player.isSpectator()
                || player.level() != mount.level() || !canUseSaddle(mount, player)) return false;
        boolean owner = mount.getPokemon().getOwnerPlayer() == player;
        if (mount.isVehicle()) return owner && player.getVehicle() == mount && mount.getControllingPassenger() == player;
        return (owner || mount.getPokemon().isWild()) && player.canInteractWithEntity(mount, 0);
    }

    // Preserve access to an unoccupied wild caravan's cargo after its trader dies.
    private static EventResult interact(Player player, Entity target, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(target instanceof PokemonEntity mount)
                || mount.isVehicle() || mount.getOwnerUUID() != null || !canUseSaddle(mount, player)
                || !hasBlanket(mount) || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || player.isSpectator()) return EventResult.pass();
        if (player instanceof ServerPlayer serverPlayer && mount.getPokemon().isWild()
                && mount.getPokemon().getPersistentData().contains(KEY) && accessible(mount, player)) {
            open(serverPlayer, mount);
        }
        return EventResult.interruptTrue();
    }

    static void handle(ServerPlayer player, PokemonEntity mount, SaddleAction.Action action) {
        Pokemon pokemon = mount.getPokemon();
        if (pokemon.getOwnerPlayer() != player || !accessible(mount, player)
                || player.containerMenu != player.inventoryMenu) return;
        if (!pokemon.getCosmeticItem().is(CaravanSaddleItem.SADDLE.get())
                || !pokemon.getPersistentData().contains(KEY)) return;
        if (action == SaddleAction.Action.OPEN_RIDING) {
            if (player.getVehicle() == mount && player.getMainHandItem().isEmpty()) open(player, mount);
        } else if (!mount.isVehicle()) {
            open(player, mount);
        }
    }

    private static void open(ServerPlayer player, PokemonEntity mount) {
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> {
            var cargo = OPEN.computeIfAbsent(mount.getUUID(), key -> new Cargo(mount));
            return ChestMenu.threeRows(id, inventory, cargo);
        }, Component.translatable("pp_legendarydungeons.saddle.inventory")));
    }

    public static void dropWild(PokemonEntity mount) {
        Pokemon pokemon = mount.getPokemon();
        if (!(mount.level() instanceof ServerLevel level) || !pokemon.isWild() || mount.getOwnerUUID() != null
                || !pokemon.getPersistentData().contains(KEY) || pokemon.isBattleClone()) return;
        if (pokemon.getCosmeticItem().is(CaravanSaddleItem.SADDLE.get())) {
            pokemon.setCosmeticItem(net.minecraft.world.item.ItemStack.EMPTY);
        }
        DyeColor color = detach(pokemon, mount);
        if (level.random.nextFloat() < 0.15F) mount.spawnAtLocation(CaravanSaddleItem.stack(color));
    }

    // The original chest data has no color. Keep every slot and use its original blue blanket.
    private static DyeColor detach(Pokemon pokemon, Entity source) {
        var tag = pokemon.getPersistentData().getCompound(KEY);
        pokemon.getPersistentData().remove(KEY);
        OPEN.remove(source.getUUID());
        var aspects = new HashSet<>(pokemon.getForcedAspects());
        aspects.remove(ASPECT);
        aspects.removeIf(aspect -> aspect.startsWith(COLOR_ASPECT));
        pokemon.setForcedAspects(aspects);
        pokemon.onChange(null);
        var inventory = new SimpleContainer(27);
        ContainerHelper.loadAllItems(tag, inventory.getItems(), source.registryAccess());
        Containers.dropContents(source.level(), source, inventory);
        return DyeColor.byName(tag.getString("Color"), DyeColor.BLUE);
    }

    /** All simultaneous viewers share one container. Persist each change, including shift-clicks. */
    private static final class Cargo extends SimpleContainer {
        private final PokemonEntity mount;
        private final CompoundTag data;
        private int viewers;

        Cargo(PokemonEntity mount) {
            super(27);
            this.mount = mount;
            data = mount.getPokemon().getPersistentData().getCompound(KEY);
            ContainerHelper.loadAllItems(data, getItems(), mount.registryAccess());
        }

        @Override public void startOpen(Player player) { viewers++; }

        @Override public void stopOpen(Player player) {
            if (--viewers == 0) OPEN.remove(mount.getUUID(), this);
        }

        @Override public boolean stillValid(Player player) {
            return accessible(mount, player) && mount.getPokemon().getPersistentData().get(KEY) == data;
        }

        @Override public void setChanged() {
            super.setChanged();
            if (mount == null || mount.getPokemon().getPersistentData().get(KEY) != data) return;
            ContainerHelper.saveAllItems(data, getItems(), mount.registryAccess());
            mount.getPokemon().onChange(null);
        }
    }
}
