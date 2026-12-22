package porker.pp_legendarydungeons.client;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.client.gui.interact.wheel.InteractWheelOption;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.networking.NetworkManager;
import kotlin.Unit;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.pokemon.equipment.PokemonChest;
import porker.pp_legendarydungeons.pokemon.equipment.SaddleAction;
import porker.pp_legendarydungeons.pokemon.equipment.SaddleAction.Action;

import java.util.UUID;

public final class CaravanSaddleWheel {
    private CaravanSaddleWheel() {}

    public static void register() {
        CobblemonEvents.POKEMON_INTERACTION_GUI_CREATION.subscribe(Priority.NORMAL, event -> {
            var client = Minecraft.getInstance();
            if (client.level == null || client.player == null) return Unit.INSTANCE;
            UUID id = event.getPokemonID();
            for (var entity : client.level.entitiesForRendering()) {
                if (!entity.getUUID().equals(id) || !(entity instanceof PokemonEntity mount)) continue;
                if (PokemonChest.canUseSaddle(mount, client.player) && PokemonChest.hasBlanket(mount)) {
                    event.addFillingOption(inventoryOption(id));
                }
                break;
            }
            return Unit.INSTANCE;
        });
    }

    public static final ResourceLocation CHEST_ICON =
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "caravan_inventory");

    private static InteractWheelOption inventoryOption(UUID id) {
        return new InteractWheelOption(CHEST_ICON, null, true,
                "pp_legendarydungeons.saddle.open", () -> null, () -> {
                    Minecraft.getInstance().setScreen(null);
                    NetworkManager.sendToServer(new SaddleAction(id, Action.OPEN));
                    return Unit.INSTANCE;
                });
    }

    // Vanilla's crosshair normally excludes the player's own vehicle. Only take
    // a click if the mount is the first thing along the ray, preserving other uses.
    public static boolean useRiddenSaddle(Minecraft client) {
        var player = client.player;
        if (player == null || client.screen != null || player.isSpectator() || player.isUsingItem()
                || !player.getMainHandItem().isEmpty() || !(player.getVehicle() instanceof PokemonEntity mount)
                || !PokemonChest.canUseSaddle(mount, player) || !PokemonChest.hasBlanket(mount)
                || mount.getControllingPassenger() != player) return false;
        var eye = player.getEyePosition();
        var aim = player.getLookAngle();
        if (aim.y >= 0) return false;
        var box = mount.getBoundingBox();
        var hit = box.clip(eye, eye.add(aim.scale(player.entityInteractionRange())));
        if (!box.contains(eye) && hit.isEmpty()) return false;
        if (hit.isPresent() && client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS
                && eye.distanceToSqr(client.hitResult.getLocation()) < eye.distanceToSqr(hit.get())) return false;
        NetworkManager.sendToServer(new SaddleAction(mount.getUUID(), Action.OPEN_RIDING));
        return true;
    }
}
