package porker.pp_legendarydungeons.entities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;

import java.util.Optional;

import static porker.pp_legendarydungeons.entities.PirateTuning.*;

public final class PillagerPirate extends Pillager {
    public static final String SHOT_TAG = "eld_pirate_crossbow";

    public enum Action {
        IDLE, FANGS, VEXES, HEAL(Potions.STRONG_HEALING), FIRE(Potions.LONG_FIRE_RESISTANCE),
        WATER(Potions.LONG_WATER_BREATHING), SPEED(Potions.STRONG_SWIFTNESS),
        UPGRADE, FORTIFY(Potions.STRONG_TURTLE_MASTER), EMPOWER, DASH, STRENGTH;

        public final Holder<Potion> potion;
        Action() { this(null); }
        Action(Holder<Potion> potion) { this.potion = potion; }
    }

    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(
            PillagerPirate.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CHARGE = SynchedEntityData.defineId(
            PillagerPirate.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> POSE = SynchedEntityData.defineId(
            PillagerPirate.class, EntityDataSerializers.INT);
    PiratePlan plan = new PiratePlan();
    PirateTactics tactics = new PirateTactics();
    PirateUpgrades upgrades = new PirateUpgrades();
    final PirateMemory memory = new PirateMemory();
    private final PirateSpells spells = new PirateSpells();
    final PirateHome home = new PirateHome();
    private final PirateMoveControl steering = new PirateMoveControl(this);
    final PirateWater water = new PirateWater(this);
    private int empowered;
    private Action lastCast = Action.IDLE;
    private boolean approved;
    private LivingEntity pathTarget;
    private boolean wasInWater;
    PirateWeapons weapons = new PirateWeapons();
    private LivingEntity castingAt;
    private int elapsed;
    private boolean close, rushing, rescan = true;

    public PillagerPirate(EntityType<? extends PillagerPirate> type, Level level) {
        super(type, level);
        moveControl = steering;
        setPathfindingMalus(PathType.WATER, 0);
    }

    private net.minecraft.world.entity.ai.navigation.PathNavigation ground, swimming;

    @Override public void updateSwimming() {
        if (!level().isClientSide && water!=null) {
            if (ground==null) ground=navigation;
            boolean swim=!isNoAi() && water.controlled();
            if (swim && swimming==null) swimming=new net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation(this,level());
            var next=swim?swimming:ground;
            if (navigation!=next) { stopPiratePath(); navigation=next; }
            setSwimming(swim);
        }
    }

    @Override public void travel(net.minecraft.world.phys.Vec3 input) {
        if (water!=null && water.controlled() && !water.locked() && !isNoAi() && isEffectiveAi()) {
            move(MoverType.SELF,getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(.90));
        } else super.travel(input);
    }

    boolean launchSpin(net.minecraft.world.phys.Vec3 direction) {
        if (!isInWater() || !getMainHandItem().is(Items.TRIDENT) || direction.lengthSqr()==0) return false;
        float power=net.minecraft.world.item.enchantment.EnchantmentHelper.getTridentSpinAttackStrength(getMainHandItem(),this);
        if (power<=0) return false;
        stopPiratePath();
        setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
        autoSpinAttackTicks=20;
        setLivingEntityFlag(LIVING_ENTITY_FLAG_SPIN_ATTACK,true);
        setDeltaMovement(direction.scale(power));
        hasImpulse=true;
        playSound(SoundEvents.TRIDENT_RIPTIDE_3.value(),1,1);
        return true;
    }

    void endSpin() {
        autoSpinAttackTicks=0;
        autoSpinAttackDmg=0;
        autoSpinAttackItemStack=ItemStack.EMPTY;
        setLivingEntityFlag(LIVING_ENTITY_FLAG_SPIN_ATTACK,false);
        setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
    }

    @Override protected void checkAutoSpinAttack(net.minecraft.world.phys.AABB before,net.minecraft.world.phys.AABB after) {
        if (water.spin==PirateWater.Spin.NONE) super.checkAutoSpinAttack(before,after);
        else water.hit(before,after,autoSpinAttackTicks<=0);
    }

    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) {
        return !water.protectedFall() && super.causeFallDamage(distance,multiplier,source);
    }

    public void inheritPost(CompoundTag data) { home.load(data); }

    public Optional<BlockPos> getPatrolHome() {
        return Optional.ofNullable(home.position());
    }

    /** Dungeon controllers can move the post to a loaded, dry standing position on the server. */
    public boolean setPatrolHome(BlockPos feet) {
        return home.assign(this,feet);
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  MobSpawnType reason, SpawnGroupData group) {
        var result = super.finalizeSpawn(level,difficulty,reason,group);
        if (level instanceof ServerLevel) home.initialize(this);
        return result;
    }

    @Override public void tick() {
        // Explicit-NBT summons and old saves may skip finalizeSpawn. Capture before movement.
        if (!level().isClientSide) home.initialize(this);
        super.tick();
    }

    void stopPiratePath() {
        getNavigation().stop();
        steering.stopSteering();
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this) {
            @Override public boolean canUse() { return (water == null || !water.controlled()) && super.canUse(); }
            @Override public boolean canContinueToUse() { return canUse(); }
        });
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACTION, 0);
        builder.define(CHARGE, 0);
        builder.define(POSE, 0);
    }

    public int pose() { return entityData.get(POSE); }
    void pose(int pose) { entityData.set(POSE,pose); }

    @Override public ItemStack getProjectile(ItemStack bow) {
        if (bow == getOffhandItem() && bow.is(Items.CROSSBOW) && !level().isClientSide) {
            ItemStack special = upgrades.ammo(this);
            if (!special.isEmpty()) return special;
        }
        return super.getProjectile(bow);
    }

    public Action action() { return Action.values()[entityData.get(ACTION)]; }
    public float charge() { return entityData.get(CHARGE) / 100f; }
    void charge(int percent) { entityData.set(CHARGE, percent); }

    @Override public IllagerArmPose getArmPose() {
        if (isAutoSpinAttack() || action()==Action.DASH || pose()==6 || pose()==7) return IllagerArmPose.NEUTRAL;
        if (action().potion != null) return IllagerArmPose.NEUTRAL;
        if (action() != Action.IDLE) return IllagerArmPose.SPELLCASTING;
        if (pose()==1) return IllagerArmPose.CROSSED;
        if (swinging) return IllagerArmPose.ATTACKING;
        return isAggressive() ? IllagerArmPose.NEUTRAL : IllagerArmPose.CROSSED;
    }

    @Override public boolean canJoinRaid() { return false; }
    @Override public boolean canJoinPatrol() { return false; }
    @Override public boolean canBeLeader() { return false; }

    @Override public void performRangedAttack(LivingEntity target, float distanceFactor) {
        ItemStack bow = getOffhandItem();
        if (!(bow.getItem() instanceof CrossbowItem crossbow) || !CrossbowItem.isCharged(bow)) return;
        // Preserve the Pillager velocity and difficulty curve. Lower spread means tighter grouping.
        float spread = (14 - 4 * level().getDifficulty().getId()) * SPREAD_MULTIPLIER;
        crossbow.performShooting(level(), this, InteractionHand.OFF_HAND, bow, 1.6f, spread, target);
        onCrossbowAttackPerformed();
    }

    @Override protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.CROSSBOW));
        setLeftHanded(false);
    }

    @Override public boolean isAlliedTo(Entity e) {
        if (e == null) return false;
        return e == this || e instanceof PillagerPirate
                || e instanceof Vex vex && (vex.getOwner() instanceof PillagerPirate || spells.owns(vex))
                || super.isAlliedTo(e);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean accepted = super.hurt(source, amount);
        if (accepted && !level().isClientSide && source.getEntity() instanceof LivingEntity attacker
                && !isAlliedTo(attacker)) {
            memory.attacked(attacker, level().getGameTime());
            tactics.hit(source);
            rescan = true;
        }
        return accepted;
    }

    public void blocked(boolean arrow) {
        if (arrow) memory.ranged++;
        else memory.melee++;
        memory.checkUnlock();
    }

    @Override protected void customServerAiStep() {
        ServerLevel level = (ServerLevel) level();
        if (rescan || tickCount % 5 == 0 || getTarget() != null && !memory.eligible(this, getTarget())) {
            memory.scan(this, level);
            rescan = false;
        }
        LivingEntity target = getTarget();
        if (target != pathTarget || wasInWater != isInWater()) {
            stopPiratePath();
            pathTarget = target;
            wasInWater = isInWater();
        }
        if (castingAt!=null && castingAt!=target && action().potion==null) cancelRelease();
        water.tick(level,target);
        plan.tick(this,target);
        if (water.rod()) pose(7);
        tactics.tick(this,target,plan.assault());
        spells.tick(this, level, target != null);
        upgrades.reconcile(this);
        weapons.tick(this);
        var speed = getEffect(MobEffects.MOVEMENT_SPEED);
        boolean fast = speed != null && speed.getAmplifier() >= 1;
        if (rushing && !fast) close = false;
        rushing = fast;
        if (memory.reuse > 0) memory.reuse--;
        if (memory.hadSpeed && !fast && memory.drankSpeed) memory.reuse = REUSE;
        memory.hadSpeed = fast;
        setAggressive(target != null);
        if (target != null && !water.locked()) getLookControl().setLookAt(target, 30, 30);

        if (action() != Action.IDLE) {
            advance(level);
            water.route();
            return;
        }
        if (water.locked()) return;
        if (water.rod()) { water.act(target); return; }
        if (!memory.healed && getHealth() <= getMaxHealth() * 0.20F) begin(Action.HEAL);
        else if (isOnFire() && !hasEffect(MobEffects.FIRE_RESISTANCE)) begin(Action.FIRE);
        else if (isInWater() && !hasEffect(MobEffects.WATER_BREATHING)) begin(Action.WATER);
        else if (water.act(target)) return;
        else if (target == null) {
            close = false;
            weapons.pause(this);
            home.idle(this);
        } else if (memory.unlocked && !memory.drankSpeed && !fast) begin(Action.SPEED);
        else if (!tactics.fortified && tactics.current!=null && tactics.current.far>=3
                && tactics.current.pressure() && !hasEffect(MobEffects.DAMAGE_RESISTANCE)) begin(Action.FORTIFY);
        else fight(target, fast);
        water.route();
    }

    boolean magic(LivingEntity target) {
        if (plan.swap != 0 || swinging || !hasLineOfSight(target)) return false;
        var source = spells.available(distanceToSqr(target));
        if (source == PirateSpells.Opportunity.NONE) return false;
        boolean summon = source == PirateSpells.Opportunity.VEXES;
        if (upgrades.choose(this,summon))
            lastCast = upgrades.choice == PirateUpgrades.Kind.STRENGTH ? Action.STRENGTH : Action.UPGRADE;
        else if (water.canDash(target) && random.nextFloat()<DASH_CHANCE) lastCast = Action.DASH;
        else if (PirateSpells.replaceFangs(source,!summon && !spells.nearby(this).isEmpty(),() -> random.nextInt(3))) lastCast = Action.EMPOWER;
        else lastCast = summon ? Action.VEXES : Action.FANGS;
        approved = false;
        if (lastCast==Action.DASH) water.prepareDash();
        begin(lastCast);
        return true;
    }

    void cancelRelease() { castingAt = null; approved = false; }

    private void fight(LivingEntity target, boolean fast) {
        double distance = distanceToSqr(target);
        boolean visible = hasLineOfSight(target);
        close = fast || distance <= 25 || close && distance < 36;
        boolean contact = visible && isWithinMeleeAttackRange(target);
        if (magic(target)) return;
        boolean holdRange = plan.ranged() || plan.step == PiratePlan.Step.THINK || tactics.request && distance > 25 || plan.step == PiratePlan.Step.SPLASH;
        boolean approach = holdRange ? distance > RANGE * RANGE && plan.step != PiratePlan.Step.THINK
                : close || distance > STANDOFF * STANDOFF || !weapons.hasBow(this);
        if (!contact && (!visible || approach)) {
            if (tickCount % 10 == 0) getNavigation().moveTo(target, 1);
            // Ground navigation may have no path across open water. Steer toward the visible
            // opponent each tick in that case, leaving vertical movement to FloatGoal.
            if (isInWater() && visible && getNavigation().isDone()) {
                steering.setWantedPosition(target.getX(), getY(), target.getZ(), 1);
            }
        } else stopPiratePath();
        if (!plan.act(this, target, contact, visible && distance <= RANGE * RANGE)
                && memory.drankSpeed && !fast && memory.reuse == 0 && !swinging) begin(Action.SPEED);
    }

    private void begin(Action next) {
        weapons.pause(this);
        stopPiratePath();
        plan.tell = 0;
        pose(0);
        elapsed = 0;
        castingAt = getTarget();
        entityData.set(ACTION, next.ordinal());
        if (next.potion == null && !upgrades.vex) {
            spells.fangs = FANG_CD;
            playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1, 1);
        } else if (next.potion == null) {
            spells.summon = VEX_CD;
            playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1, 1);
        } else playSound(SoundEvents.WITCH_DRINK, 1, 1);
    }

    private void advance(ServerLevel level) {
        Action current = action();
        elapsed++;
        if (current.potion != null) {
            if (elapsed < DRINK) return;
            for (var effect : current.potion.value().getEffects()) {
                if (effect.getEffect().value().isInstantenous())
                    effect.getEffect().value().applyInstantenousEffect(this, this, this, effect.getAmplifier(), 1);
                else if (addEffect(new MobEffectInstance(effect)) && current == Action.WATER) water.drink();
            }
            if (current == Action.FORTIFY) {
                tactics.fortified = true;
                tactics.request = castingAt != null && castingAt == getTarget();
            }
            tactics.roll(this,AFTER_DRINK);
            if (current == Action.HEAL) memory.healed = true;
            if (current == Action.SPEED) memory.drankSpeed = memory.hadSpeed = true;
        } else {
            level.sendParticles(ParticleTypes.WITCH, getX(), getEyeY(), getZ(), 3, .6, .2, .6, 0);
            if (elapsed == 20) {
                upgrades.resolved = true;
                if (current==Action.EMPOWER) empowered=0;
            }
            if (elapsed == 20 && castingAt == getTarget() && memory.eligible(this, castingAt)
                    && hasLineOfSight(castingAt) && distanceToSqr(castingAt) <= RANGE * RANGE) {
                playSound(SoundEvents.EVOKER_CAST_SPELL, 1, 1);
                if (current == Action.EMPOWER) empowered = spells.empower(this,level);
                else if (current == Action.DASH) water.dash(castingAt);
                else if (current == Action.STRENGTH) approved = water.canDrinkStrength();
                else if (current == Action.UPGRADE) {
                    upgrades.commit(this);
                    var cue = switch (upgrades.choice) {
                        case MELEE -> ParticleTypes.CRIT;
                        case CROSSBOW -> ParticleTypes.ENCHANT;
                        default -> ParticleTypes.HAPPY_VILLAGER;
                    };
                    level.sendParticles(cue,getX(),getEyeY(),getZ(),16,.5,.3,.5,.1);
                }
                else if (current == Action.FANGS) spells.bite(this, level, castingAt);
                else spells.summon(this, level);
            }
            if (current == Action.STRENGTH && elapsed >= (upgrades.vex ? 68 : 8)
                    && (elapsed < 20 || approved)) {
                if (pose()!=6) playSound(SoundEvents.WITCH_DRINK,1,1);
                pose(6);
            }
            if (current==Action.STRENGTH && elapsed>=20 && !approved) pose(0);
            if (elapsed < (upgrades.vex ? 100 : 40)) return;
            if (current == Action.STRENGTH && approved && castingAt == getTarget() && water.canDrinkStrength()
                    && addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,9600,0))) {
                upgrades.pace = 0;
                water.queueHook();
            }
            pose(0);
        }
        castingAt = null;
        entityData.set(ACTION, 0);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        var combat = new CompoundTag();
        memory.save(combat);
        spells.save(combat);
        home.save(combat);
        water.save(combat);
        var adaptive = new CompoundTag();
        upgrades.save(adaptive);
        plan.save(this,adaptive);
        combat.put("Adaptive",adaptive);
        tag.put("eld_pirate", combat);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var combat = tag.getCompound("eld_pirate");
        memory.load(combat);
        spells.load(combat);
        home.load(combat);
        water.load(combat);
        pathTarget = null;
        stopPiratePath();
        var adaptive = combat.getCompound("Adaptive");
        plan = new PiratePlan();
        tactics = new PirateTactics();
        weapons = new PirateWeapons();
        upgrades = new PirateUpgrades();
        upgrades.load(adaptive);
        plan.load(this,adaptive);
        weapons.pause(this);
        entityData.set(ACTION, 0);
        castingAt = null;
        rescan = true;
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean playerKill) {
        plan.stop(this,"death");
        upgrades.reconcile(this);
        if (upgrades.loadedTip || getOffhandItem().getOrDefault(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES,
                net.minecraft.world.item.component.ChargedProjectiles.EMPTY).contains(Items.FIREWORK_ROCKET))
            getOffhandItem().remove(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
        var candidates = new java.util.ArrayList<ItemStack>();
        if (upgrades.melee > 0 && getMainHandItem().is(Items.IRON_AXE)) {
            candidates.add(getMainHandItem());
            setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        }
        if (upgrades.bowUp && getOffhandItem().is(Items.CROSSBOW)) {
            candidates.add(getOffhandItem());
            setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        }
        super.dropCustomDeathLoot(level,source,playerKill);
        if (playerKill && !candidates.isEmpty() && random.nextFloat()<DROP_CHANCE) {
            var drop = candidates.get(random.nextInt(candidates.size()));
            drop.remove(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
            spawnAtLocation(drop);
        }
    }

    public String inspectCombat() {
        return "Pirate target=" + (getTarget() == null ? "-" : getTarget().getName().getString())
                + " home=" + getPatrolHome().map(BlockPos::toShortString).orElse("pending")
                + water.inspect() + " cast=" + lastCast + " nearbyVex=" + spells.nearby(this).size() + " empowered=" + empowered
                + " water=" + isInWater()
                + " mode=" + (getTarget() == null ? "idle" : rushing ? "rush" : close ? "close" : "ranged")
                + " enemies=" + memory.enemies + " blocked melee=" + memory.melee + " ranged=" + memory.ranged
                + " threshold=" + threshold(memory.enemies) + " unlocked=" + memory.unlocked
                + " speedWait=" + memory.reuse + " healReady=" + !memory.healed + " action=" + action()
                + " reload=" + weapons.load + " aim=" + weapons.aim + " fangsCD=" + spells.fangs
                + " summonCD=" + spells.summon + " vexes=" + spells.count() + tactics.inspect()
                + " hands=" + getMainHandItem().getItem() + "/" + getOffhandItem().getItem()
                + " stored=" + plan.storedAxe + "/" + plan.storedBow + " tipKind=" + upgrades.selected
                + " step=" + plan.step + " age=" + plan.time + " reason=" + plan.reason + " flight=" + plan.flight
                + " swap=" + plan.swap + " tell=" + plan.tell + " counterWait=" + tactics.counterWait
                + " throwWait=" + tactics.throwWait + " assaultLeft=" + (plan.assault()?ASSAULT_LIMIT-plan.time:0)
                + " lastMagic=" + upgrades.choice + " source=" + (upgrades.vex?"VEXES":"FANGS")
                + " elapsed=" + elapsed + " resolved=" + upgrades.resolved + " odds=" + PirateUpgrades.odds(upgrades.pace)
                + " bowUp=" + upgrades.bowUp + " axeTier=" + upgrades.melee + " tips=" + upgrades.stage
                + " pending=" + upgrades.pending + " loadedTip=" + upgrades.loadedTip + " rocketsUsed=" + upgrades.rocketSpent;
    }
}
