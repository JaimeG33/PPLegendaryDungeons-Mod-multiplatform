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
import porker.pp_legendarydungeons.items.CaravanSaddleItem;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The Pokémon owns the inventory, even when its world entity is recalled. */
public final class PokemonChest {
    private static final String KEY = "pp_legendarydungeons:chest";
    private static final String ASPECT = "pp-chested";
    private static final String COLOR_ASPECT = "pp-caravan-";
    private static final Set<ResourceLocation> SUPPORTED = Set.of(
            ResourceLocation.parse("cobblemon:copperajah"));
    private static final ResourceKey<LootTable> TRADER_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "caravans/copperajah_trader"));
    private static final Map<UUID, Cargo> OPEN = new HashMap<>();

    private PokemonChest() {}

    public static boolean supports(PokemonEntity mount) {
        return SUPPORTED.contains(mount.getPokemon().getSpecies().getResourceIdentifier());
    }

    public static boolean hasBlanket(PokemonEntity mount) {
        return mount.getAspects().contains(ASPECT);
    }

    public static void register() {
        SaddleAction.register();
        InteractionEvent.INTERACT_ENTITY.register(PokemonChest::interact);
        LifecycleEvent.SERVER_STOPPED.register(server -> OPEN.clear());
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

    public static void equipTrader(ServerLevel level, PokemonEntity mount) {
        var items = new SimpleContainer(27);
        var params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, mount.position())
                .withParameter(LootContextParams.THIS_ENTITY, mount)
                .create(LootContextParamSets.CHEST);
        level.getServer().reloadableRegistries().getLootTable(TRADER_LOOT)
                .fill(items, params, level.random.nextLong());
        equip(mount, items, DyeColor.BLUE);
    }

    private static void equip(PokemonEntity mount, SimpleContainer inventory, DyeColor color) {
        Pokemon pokemon = mount.getPokemon();
        var tag = new CompoundTag();
        tag.putString("Color", color.getName());
        ContainerHelper.saveAllItems(tag, inventory.getItems(), mount.registryAccess());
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
                || player.level() != mount.level() || !supports(mount)) return false;
        boolean owner = mount.getPokemon().getOwnerPlayer() == player;
        if (mount.isVehicle()) return owner && player.getVehicle() == mount && mount.getControllingPassenger() == player;
        return (owner || mount.getPokemon().isWild()) && player.canInteractWithEntity(mount, 0);
    }

    // Preserve access to an unoccupied wild caravan's cargo after its trader dies.
    private static EventResult interact(Player player, Entity target, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(target instanceof PokemonEntity mount)
                || mount.isVehicle() || mount.getOwnerUUID() != null || !supports(mount)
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
        var held = player.getMainHandItem();
        boolean equipped = pokemon.getPersistentData().contains(KEY);
        if (action == SaddleAction.Action.OPEN_RIDING) {
            if (equipped && player.getVehicle() == mount && held.isEmpty()) open(player, mount);
            return;
        }
        if (mount.isVehicle()) return;
        switch (action) {
            case EQUIP -> {
                if (equipped) return;
                if (!held.is(CaravanSaddleItem.SADDLE.get())) {
                    player.displayClientMessage(Component.translatable("pp_legendarydungeons.saddle.hold"), true);
                    return;
                }
                equip(mount, new SimpleContainer(27), CaravanSaddleItem.color(held));
                if (!player.isCreative()) held.shrink(1);
            }
            case REMOVE -> {
                if (!equipped) return;
                int slot = player.getInventory().getFreeSlot();
                if (slot < 0) {
                    player.displayClientMessage(Component.translatable("pp_legendarydungeons.saddle.full"), true);
                    return;
                }
                DyeColor color = detach(mount);
                player.getInventory().setItem(slot, CaravanSaddleItem.stack(color));
            }
            case OPEN -> {
                if (equipped) open(player, mount);
            }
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
        DyeColor color = detach(mount);
        if (level.random.nextFloat() < 0.15F) mount.spawnAtLocation(CaravanSaddleItem.stack(color));
    }

    // The original chest data has no color. Keep every slot and use its original blue blanket.
    private static DyeColor detach(PokemonEntity mount) {
        Pokemon pokemon = mount.getPokemon();
        var tag = pokemon.getPersistentData().getCompound(KEY);
        pokemon.getPersistentData().remove(KEY);
        OPEN.remove(mount.getUUID());
        var aspects = new HashSet<>(pokemon.getForcedAspects());
        aspects.remove(ASPECT);
        aspects.removeIf(aspect -> aspect.startsWith(COLOR_ASPECT));
        pokemon.setForcedAspects(aspects);
        pokemon.onChange(null);
        var inventory = new SimpleContainer(27);
        ContainerHelper.loadAllItems(tag, inventory.getItems(), mount.registryAccess());
        Containers.dropContents(mount.level(), mount, inventory);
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
