package porker.pp_legendarydungeons.client;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.client.gui.TypeIcon;
import com.cobblemon.mod.common.client.gui.interact.wheel.InteractWheelOption;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.networking.NetworkManager;
import kotlin.Unit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import porker.pp_legendarydungeons.LegendaryDungeons;
import porker.pp_legendarydungeons.world_events.EventWheel;

import java.util.*;

public final class EventMoveWheel {
    private static List<EventWheel.Offer> offers=List.of();
    private static final String PREFIX="event_move/";

    public static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C,EventWheel.Snapshot.TYPE,EventWheel.Snapshot.CODEC,
                (message,ctx)->ctx.queue(()->offers=message.offers()));
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player->offers=List.of());
        CobblemonEvents.POKEMON_INTERACTION_GUI_CREATION.subscribe(com.cobblemon.mod.common.api.Priority.NORMAL,event->{
            Set<String> shown=new HashSet<>();
            for (var offer:offers) {
                if (!offer.pokemon().equals(event.getPokemonID()) || !shown.add(offer.move())) continue;
                var move=Moves.getByName(offer.move());
                if (move==null) continue;
                var icon=ResourceLocation.fromNamespaceAndPath(LegendaryDungeons.MOD_ID,PREFIX+move.getName());
                String label=Component.translatable("event.pp_legendarydungeons.use_move",move.getDisplayName()).getString();
                event.addFillingOption(new InteractWheelOption(icon,null,true,label,()->null,()->{
                    Minecraft.getInstance().setScreen(null);
                    NetworkManager.sendToServer(new EventWheel.Use(offer));
                    return Unit.INSTANCE;
                }));
            }
            return Unit.INSTANCE;
        });
    }

    public static boolean draw(ResourceLocation icon,GuiGraphics graphics,float x,float y) {
        if (!icon.getNamespace().equals(LegendaryDungeons.MOD_ID) || !icon.getPath().startsWith(PREFIX)) return false;
        var move=Moves.getByName(icon.getPath().substring(PREFIX.length()));
        if (move!=null) new TypeIcon(x-1,y-1,move.getElementalType(),null,false,false,15f,7.5f,1f).render(graphics);
        return true;
    }
}
