package porker.pp_legendarydungeons.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import porker.pp_legendarydungeons.world_events.EventSite;

@Mixin(Interaction.class)
abstract class EventInteractionMixin {
    @Unique private EventSite.Marker eld$marker;

    @Inject(method="tick",at=@At("HEAD"))
    private void eld$track(CallbackInfo ci) {
        var entity=(Interaction)(Object)this;
        if (!entity.level().isClientSide && (eld$marker!=null || !entity.getTags().isEmpty()))
            eld$marker=EventSite.track(entity,eld$marker);
    }

    @Inject(method="interact",at=@At("HEAD"))
    private void eld$use(Player player,InteractionHand hand,CallbackInfoReturnable<InteractionResult> ci) {
        if (hand==InteractionHand.MAIN_HAND && player instanceof ServerPlayer user)
            EventSite.interact(eld$marker,user);
    }
}
