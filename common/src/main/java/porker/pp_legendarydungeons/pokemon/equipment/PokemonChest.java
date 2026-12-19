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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;

/** The Pokémon owns the inventory, even when its world entity is recalled. */
public final class PokemonChest {
    private static final String KEY = "pp_legendarydungeons:chest";
    private static final String ASPECT = "pp-chested";
    private static final ResourceLocation COPPERAJAH = ResourceLocation.parse("cobblemon:copperajah");
    private static final ResourceKey<LootTable> TRADER_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "caravans/copperajah_trader"));
    private static final Map<UUID, Cargo> OPEN = new HashMap<>();

    private PokemonChest() {}

    public static boolean supports(PokemonEntity mount) {
        return COPPERAJAH.equals(mount.getPokemon().getSpecies().getResourceIdentifier());
    }

    public static void register() {
        InteractionEvent.INTERACT_ENTITY.register(PokemonChest::interact);
        LifecycleEvent.SERVER_STOPPED.register(server -> OPEN.clear());
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, event -> {
            // Capture has already discarded the world entity. The ball is still at the capture site.
            drop(event.getPokemon(), event.getPokeBallEntity());
            return Unit.INSTANCE;
        });
        CobblemonEvents.POKEMON_FAINTED.subscribe(Priority.NORMAL, event -> {
            Pokemon pokemon = event.getPokemon();
            if (pokemon.getEntity() != null) drop(pokemon, pokemon.getEntity());
            return Unit.INSTANCE;
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.NORMAL, event -> {
            Pokemon pokemon = event.getKilled().getEffectedPokemon();
            if (pokemon.getEntity() != null) drop(pokemon, pokemon.getEntity());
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
        equip(mount, items);
    }

    private static void equip(PokemonEntity mount, SimpleContainer inventory) {
        Pokemon pokemon = mount.getPokemon();
        var tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, inventory.getItems(), mount.registryAccess());
        pokemon.getPersistentData().put(KEY, tag);
        var aspects = new HashSet<>(pokemon.getForcedAspects());
        aspects.add(ASPECT);
        pokemon.setForcedAspects(aspects);
        pokemon.onChange(null);
    }

    private static boolean accessible(PokemonEntity mount, Player player) {
        return mount.isAlive() && !mount.isVehicle() && !mount.isBusy() && !mount.isBattleClone()
                && !player.isSpectator() && (mount.getPokemon().isWild() || mount.getPokemon().getOwnerPlayer() == player)
                && player.canInteractWithEntity(mount, 0);
    }

    private static EventResult interact(Player player, Entity target, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !(target instanceof PokemonEntity mount)
                || !supports(mount) || mount.isVehicle() || player.isSpectator()) return EventResult.pass();
        var held = player.getItemInHand(hand);
        boolean chested = mount.level().isClientSide ? mount.getAspects().contains(ASPECT)
                : mount.getPokemon().getPersistentData().contains(KEY);
        boolean equip = !chested && held.is(Items.CHEST) && player.getUUID().equals(mount.getOwnerUUID());
        boolean remove = chested && held.is(Items.SHEARS) && player.isShiftKeyDown();
        boolean open = chested && held.isEmpty() && !player.isShiftKeyDown();
        if (!equip && !remove && !open) return EventResult.pass();
        if (!(player instanceof ServerPlayer serverPlayer)) return EventResult.interruptTrue();
        if (!accessible(mount, player)) return EventResult.interruptFalse();

        if (equip) {
            equip(mount, new SimpleContainer(27));
            if (!player.isCreative()) held.shrink(1);
        } else if (remove) {
            drop(mount.getPokemon(), mount);
        } else {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> {
                var cargo = OPEN.computeIfAbsent(mount.getUUID(), key -> new Cargo(mount));
                return ChestMenu.threeRows(id, inventory, cargo);
            }, Component.translatable("container.chest")));
        }
        return EventResult.interruptTrue();
    }

    /** Remove the marker first. A faint, a battle result and a death can describe the same loss. */
    public static void drop(Pokemon pokemon, Entity origin) {
        if (!(origin.level() instanceof ServerLevel level) || !pokemon.getPersistentData().contains(KEY)
                || pokemon.isBattleClone()) return;
        var tag = pokemon.getPersistentData().getCompound(KEY);
        pokemon.getPersistentData().remove(KEY);
        if (origin instanceof PokemonEntity mount) OPEN.remove(mount.getUUID());
        var aspects = new HashSet<>(pokemon.getForcedAspects());
        aspects.remove(ASPECT);
        pokemon.setForcedAspects(aspects);
        pokemon.onChange(null);
        // The equipment gets its own drop slot even if all 27 cargo slots are occupied.
        var inventory = new SimpleContainer(28);
        ContainerHelper.loadAllItems(tag, inventory.getItems(), level.registryAccess());
        inventory.setItem(27, Items.CHEST.getDefaultInstance());
        Containers.dropContents(level, origin, inventory);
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
