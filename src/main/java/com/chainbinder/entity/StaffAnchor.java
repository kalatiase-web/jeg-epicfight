package com.chainbinder.entity;

import com.chainbinder.ChainBinder;
import com.chainbinder.Config;
import com.chainbinder.Registration;
import com.chainbinder.bind.Binding;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * The staff once it is embedded in the ground. Pulses outward, chains everything it reaches.
 */
public class StaffAnchor extends Entity {

    /** Length of one pulse in ticks. A new colour is chosen for every pulse. */
    private static final int PULSE_LENGTH = 50;

    private static final Vector3f[] COLOURS = new Vector3f[]{
            new Vector3f(0.42F, 1.00F, 0.92F), // cyan
            new Vector3f(0.70F, 0.35F, 1.00F), // violet
            new Vector3f(1.00F, 0.30F, 0.55F), // rose
            new Vector3f(1.00F, 0.80F, 0.25F), // amber
            new Vector3f(0.35F, 1.00F, 0.45F), // green
            new Vector3f(0.30F, 0.55F, 1.00F)  // blue
    };

    private static final EntityDataAccessor<Integer> DATA_LIFE =
            SynchedEntityData.defineId(StaffAnchor.class, EntityDataSerializers.INT);

    private UUID ownerUUID;
    private int life = 1200;

    public StaffAnchor(EntityType<? extends StaffAnchor> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public StaffAnchor(Level level, Player owner, int life) {
        this(Registration.STAFF_ANCHOR.get(), level);
        this.ownerUUID = owner.getUUID();
        this.life = life;
        this.entityData.set(DATA_LIFE, life);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_LIFE, 1200);
    }

    public int clientLife() {
        return this.entityData.get(DATA_LIFE);
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(Vec3.ZERO);

        if (this.level().isClientSide()) {
            clientAmbient();
            return;
        }

        this.life--;
        if (this.life % 20 == 0) this.entityData.set(DATA_LIFE, this.life);

        if (this.life <= 0) {
            finish(false);
            return;
        }

        int radius = Config.RADIUS.get();

        // Pulse visuals. Drawn from the server so everyone nearby sees the same wave.
        int phase = this.tickCount % PULSE_LENGTH;
        if (phase % 2 == 0) {
            drawRing(radius, phase / (float) PULSE_LENGTH, COLOURS[(this.tickCount / PULSE_LENGTH) % COLOURS.length]);
        }
        if (phase == 0) {
            this.level().playSound(null, this.blockPosition(), SoundEvents.BEACON_AMBIENT,
                    SoundSource.PLAYERS, 1.6F, 0.7F);
        }

        // Chain everything in range. Re-applied often so mobs that walk in are caught too.
        if (this.tickCount % 10 == 0) {
            bindInRange(radius);
        }
    }

    private void bindInRange(int radius) {
        Player owner = this.ownerPlayer();
        AABB box = new AABB(this.getX() - radius, this.getY() - radius * 0.6D, this.getZ() - radius,
                this.getX() + radius, this.getY() + radius * 0.6D, this.getZ() + radius);
        double r2 = (double) radius * radius;
        List<LivingEntity> targets = this.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e.distanceToSqr(this) <= r2);

        Vec3 anchor = this.position();
        for (LivingEntity target : targets) {
            if (!Binding.canBind(target, owner)) continue;
            boolean wasFree = !Binding.isBound(target);
            Binding.bind(target, 30 + Config.BIND_GRACE.get(), anchor);
            com.chainbinder.net.Net.sendToTracking(target,
                    new com.chainbinder.net.BoundStatePacket(target.getId(), true));
            if (wasFree && this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                        12, target.getBbWidth() * 0.5D, target.getBbHeight() * 0.4D, target.getBbWidth() * 0.5D, 0.01D);
                this.level().playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE,
                        SoundSource.HOSTILE, 1.2F, 0.7F);
            }
        }
    }

    /** One expanding ring of dust that follows the shape of the ground. */
    private void drawRing(int maxRadius, float progress, Vector3f colour) {
        if (!(this.level() instanceof ServerLevel server)) return;

        double r = maxRadius * progress;
        if (r < 0.5D) return;

        int points = (int) Math.min(220, Math.max(16, r * 5));
        DustParticleOptions dust = new DustParticleOptions(colour, 1.6F);
        double step = (Math.PI * 2) / points;

        for (int i = 0; i < points; i++) {
            double a = i * step;
            double x = this.getX() + Math.cos(a) * r;
            double z = this.getZ() + Math.sin(a) * r;
            int surface = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(x), (int) Math.floor(z));
            double y = Math.abs(surface - this.getY()) > 24.0D ? this.getY() : surface + 0.15D;
            server.sendParticles(dust, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }

        // the staff head answers the pulse
        server.sendParticles(new DustParticleOptions(colour, 2.4F),
                this.getX(), this.getY() + 1.7D, this.getZ(), 4, 0.12D, 0.25D, 0.12D, 0.01D);
    }

    private void clientAmbient() {
        if (this.random.nextInt(3) == 0) {
            this.level().addParticle(ParticleTypes.END_ROD,
                    this.getX() + (this.random.nextDouble() - 0.5D) * 0.3D,
                    this.getY() + 0.2D + this.random.nextDouble() * 1.7D,
                    this.getZ() + (this.random.nextDouble() - 0.5D) * 0.3D,
                    0.0D, 0.01D, 0.0D);
        }
    }

    private void finish(boolean pulled) {
        Player owner = ownerPlayer();
        if (owner != null) {
            owner.displayClientMessage(Component.translatable(pulled
                    ? "chainbinder.msg.anchor_pulled" : "chainbinder.msg.anchor_expired")
                    .withStyle(ChatFormatting.GRAY), true);
            if (pulled) {
                owner.getCooldowns().addCooldown(Registration.BINDING_STAFF.get(), Config.STAFF_COOLDOWN.get());
            }
        }
        this.level().playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.8F, 1.2F);
        this.discard();
    }

    private Player ownerPlayer() {
        return this.ownerUUID == null ? null : this.level().getPlayerByUUID(this.ownerUUID);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (this.level().isClientSide()) return InteractionResult.SUCCESS;
        if (this.ownerUUID != null && !this.ownerUUID.equals(player.getUUID())) return InteractionResult.FAIL;
        finish(true);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.level().isClientSide()) return false;
        if (source.getEntity() instanceof Player p && (this.ownerUUID == null || this.ownerUUID.equals(p.getUUID()))) {
            finish(true);
            return true;
        }
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.life = tag.getInt("Life");
        if (tag.hasUUID("Owner")) this.ownerUUID = tag.getUUID("Owner");
        this.entityData.set(DATA_LIFE, this.life);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Life", this.life);
        if (this.ownerUUID != null) tag.putUUID("Owner", this.ownerUUID);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
