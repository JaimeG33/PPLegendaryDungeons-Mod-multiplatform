package porker.pp_legendarydungeons.pokemon.equipment;

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import dev.architectury.networking.NetworkManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import porker.pp_legendarydungeons.LegendaryDungeons;

import java.util.UUID;

/** Target the world entity from Cobblemon's interaction wheel, never a client-supplied inventory. */
public record SaddleAction(UUID target, Action action) implements CustomPacketPayload {
    public enum Action { EQUIP, REMOVE, OPEN, OPEN_RIDING }

    private static final Type<SaddleAction> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID, "caravan_saddle"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SaddleAction> CODEC = StreamCodec.of(
            (buf, request) -> {
                buf.writeUUID(request.target);
                buf.writeEnum(request.action);
            }, buf -> new SaddleAction(buf.readUUID(), buf.readEnum(Action.class)));

    public static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, TYPE, CODEC,
                (request, context) -> context.queue(() -> {
                    if (context.getPlayer() instanceof ServerPlayer player
                            && player.serverLevel().getEntity(request.target) instanceof PokemonEntity mount) {
                        PokemonChest.handle(player, mount, request.action);
                    }
                }));
    }

    @Override public Type<SaddleAction> type() { return TYPE; }
}
