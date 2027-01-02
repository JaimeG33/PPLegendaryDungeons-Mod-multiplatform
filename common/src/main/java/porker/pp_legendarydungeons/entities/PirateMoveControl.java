package porker.pp_legendarydungeons.entities;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;

/** Vanilla JUMPING keeps the old heading until onGround, which may never happen while floating. */
public final class PirateMoveControl extends MoveControl {
    public PirateMoveControl(Mob mob) {
        super(mob);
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
        // ShipGuardGoal also installs this controller on vanilla illagers.
        if (mob instanceof PillagerPirate pirate) {
            if (pirate.water.locked()) {
                stopSteering();
                return;
            }
            if (pirate.water.controlled()) {
                if (operation == Operation.MOVE_TO) {
                    var delta = new net.minecraft.world.phys.Vec3(wantedX-mob.getX(), wantedY-mob.getY(), wantedZ-mob.getZ());
                    mob.setDeltaMovement(mob.getDeltaMovement().scale(.8).add(delta.normalize().scale(.09*speedModifier)));
                    operation = Operation.WAIT;
                }
                return;
            }
        }
        releaseWaterJump();
        super.tick();
    }

    public void stopSteering() {
        operation = Operation.WAIT;
        mob.setZza(0);
        mob.setXxa(0);
    }
}
