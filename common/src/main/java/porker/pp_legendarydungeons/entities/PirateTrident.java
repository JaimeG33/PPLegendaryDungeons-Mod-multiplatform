package porker.pp_legendarydungeons.entities;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

public final class PirateTrident extends ThrownTrident {
    public static java.util.function.Consumer<PirateTrident> showStrike = trident -> {};
    private boolean returning;
    private int generation, age;

    public PirateTrident(EntityType<? extends PirateTrident> type, Level level) {
        super(type,level);
        pickup = Pickup.DISALLOWED;
    }

    void launch(PillagerPirate p, LivingEntity target, ItemStack weapon, int serial) {
        generation = serial;
        setOwner(p);
        pickup = Pickup.DISALLOWED;
        setPickupItemStack(weapon);
        setPos(p.getEyePosition().add(0,-.1,0));
        Vec3 delta = target.getBoundingBox().getCenter().subtract(position());
        shoot(delta.x,delta.y + delta.horizontalDistance()*.14,delta.z,1.8f,1);
    }

    private PillagerPirate owner() {
        return getOwner() instanceof PillagerPirate p && p.isAlive() && p.plan.generation == generation
                && getUUID().equals(p.plan.flight) ? p : null;
    }

    @Override public boolean isFoil() { return true; }

    @Override protected boolean canHitEntity(Entity e) {
        var p = owner();
        return !returning && p != null && !p.isAlliedTo(e) && super.canHitEntity(e);
    }

    @Override protected void onHitEntity(EntityHitResult hit) { strike(hit,hit.getEntity()); }
    @Override protected void onHitBlock(BlockHitResult hit) { strike(hit,null); }

    private void strike(HitResult hit, Entity direct) {
        var p = owner();
        if (returning || level().isClientSide || p == null) return;
        returning = true;
        Vec3 at = hit.getLocation();
        // Deliberately bypass vanilla Channeling and its world edits.
        p.level().broadcastEntityEvent(this,(byte)61);
        if (direct != null && !p.isAlliedTo(direct))
            direct.hurt(damageSources().trident(this,p),PirateTuning.DIRECT + PirateTuning.STORM);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(3))) {
            if (e != direct && e.distanceToSqr(at) <= 9 && p.memory.eligible(p,e))
                e.hurt(damageSources().indirectMagic(this,p),PirateTuning.STORM);
        }
    }

    @Override public void handleEntityEvent(byte id) {
        if (id == 61 && level().isClientSide) {
            showStrike.accept(this);
        } else super.handleEntityEvent(id);
    }

    @Override public void tick() {
        if (level().isClientSide) { super.tick(); return; }
        var p = owner();
        if (p == null) {
            if (getOwner()!=null || ++age > 200) discard();
            return;
        }
        if (++age > 60) returning = true;
        if (returning) {
            if (!isNoPhysics()) playSound(net.minecraft.sounds.SoundEvents.TRIDENT_RETURN,1,1);
            setNoPhysics(true);
            Vec3 delta = p.getEyePosition().subtract(position());
            if (delta.lengthSqr() < 2) {
                p.plan.catchStorm(getPickupItemStackOrigin());
                p.plan.catching = 5;
                discard();
                return;
            }
            setDeltaMovement(delta.normalize().scale(1.25));
            hasImpulse = true;
        }
        super.tick();
    }

    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putBoolean("Returning",returning);
        n.putInt("Generation",generation);
        n.putInt("Age",age);
    }

    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        returning = n.getBoolean("Returning");
        generation = n.getInt("Generation");
        age = n.getInt("Age");
        pickup = Pickup.DISALLOWED;
    }
}
