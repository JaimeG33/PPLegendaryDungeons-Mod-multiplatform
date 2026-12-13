package porker.pp_legendarydungeons.features.dungeon_combat;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.features.dungeon_pokemon.DungeonPokemonSpawner;
import porker.pp_legendarydungeons.pokemon.spawn.PokemonSpawnProfileRegistry;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class DungeonCombatCommands {
    private DungeonCombatCommands() {}

    public static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, registries, selection) -> {
            var inspect = literal("inspect").then(argument("entity", EntityArgument.entity())
                    .executes(DungeonCombatCommands::inspect));
            var debug = literal("debug").then(argument("entity", EntityArgument.entity())
                    .then(literal("on").executes(context -> debug(context, true)))
                    .then(literal("off").executes(context -> debug(context, false))));
            dispatcher.register(literal("eld").requires(source -> source.hasPermission(2))
                    .then(literal("summon").then(summonCommand("pokemon", true)).then(summonCommand("mob", false)))
                    .then(literal("combat").then(inspect).then(debug))
                    .then(DungeonCombatTestCommands.commands()));
        });
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> summonCommand(
            String name, boolean pokemon) {
        var behavior = argument("behavior", ResourceLocationArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                        CombatProfiles.all().entrySet().stream()
                                .filter(entry -> !pokemon || !entry.getValue().playerRelation().equals("vanilla"))
                                .map(java.util.Map.Entry::getKey), builder))
                .executes(context -> summon(context, pokemon, ""))
                .then(argument("group", StringArgumentType.word())
                        .executes(context -> summon(context, pokemon, StringArgumentType.getString(context, "group"))));
        return literal(name).then(argument("profile", ResourceLocationArgument.id())
                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(pokemon
                        ? PokemonSpawnProfileRegistry.all().keySet() : DungeonCombatSpawns.MOB_TYPES.keySet(), builder))
                .then(behavior));
    }

    public static ResourceLocation modId(String id) {
        return ResourceLocation.parse(id.indexOf(':') >= 0 ? id : LegendaryDungeons.MOD_ID + ":" + id);
    }

    private static int summon(CommandContext<CommandSourceStack> context, boolean pokemon, String group) {
        CommandSourceStack source = context.getSource();
        try {
            ResourceLocation profile = pokemon ? modArgument(context, "profile")
                    : ResourceLocationArgument.getId(context, "profile");
            ResourceLocation behavior = modArgument(context, "behavior");
            var enrollment = DungeonCombatSpawns.enrollment(source.getLevel(),
                    BlockPos.containing(source.getPosition()), behavior, group, false, pokemon);
            Entity entity = pokemon
                    ? DungeonPokemonSpawner.spawn(source.getLevel(), source.getPosition(),
                            source.getRotation().y, source.getRotation().x, profile, null, enrollment)
                    : DungeonCombatSpawns.spawnMob(source.getLevel(), source.getPosition(),
                            source.getRotation().y, source.getRotation().x, profile, enrollment);
            if (entity == null) {
                source.sendFailure(Component.literal("Could not insert or register dungeon combatant"));
                return 0;
            }
            source.sendSuccess(() -> Component.literal("Summoned " + entity.getName().getString() + " " + entity.getUUID()), false);
            return 1;
        } catch (RuntimeException exception) {
            source.sendFailure(Component.literal("Dungeon summon failed: " + exception.getMessage()));
            return 0;
        }
    }

    private static ResourceLocation modArgument(CommandContext<CommandSourceStack> context, String name) {
        // Brigadier preserves the spelling so an explicit minecraft namespace stays explicit.
        for (var node : context.getNodes()) {
            if (node.getNode().getName().equals(name)) {
                return modId(node.getRange().get(context.getInput()));
            }
        }
        return ResourceLocationArgument.getId(context, name);
    }

    private static int inspect(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "entity");
        String result = CombatDiagnostics.inspect(entity);
        if (result == null) {
            context.getSource().sendFailure(Component.literal("Entity has no dungeon encounter record"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal(result), false);
        return 1;
    }

    private static int debug(CommandContext<CommandSourceStack> context, boolean enabled) throws CommandSyntaxException {
        Entity entity = EntityArgument.getEntity(context, "entity");
        if (!CombatDiagnostics.setDebug(entity, enabled)) {
            context.getSource().sendFailure(Component.literal("Entity has no dungeon encounter record"));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.literal("Combat debug " + (enabled ? "on" : "off")
                + " for " + entity.getUUID()), false);
        return 1;
    }
}
