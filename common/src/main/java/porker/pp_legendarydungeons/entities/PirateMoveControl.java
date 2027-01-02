package porker.pp_legendarydungeons.entities;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;

/** Vanilla JUMPING keeps the old heading until onGround, which may never happen while floating. */
public final class PirateMoveControl extends MoveControl {
    public PirateMoveControl(Mob pirate) {
        super(pirate);
    }

    private void releaseWaterJump() {
        if (operation == Operation.JUMPING && mob.isInWater()) operation = Operation.WAIT;
    }

    @Override public void setWantedPosition(double x, double y, double z, double speed) {
        // Accept a fresh path node this tick even if the last node required a jump.
        releaseWaterJump();
        super.setWantedPosition(x, y, z, speed);
    }

    @Override public void tick() {
        releaseWaterJump();
        super.tick();
    }

    public void stopSteering() {
        operation = Operation.WAIT;
        mob.setZza(0);
        mob.setXxa(0);
    }
}
