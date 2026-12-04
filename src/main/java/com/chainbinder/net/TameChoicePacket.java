package com.chainbinder.net;

import com.chainbinder.Config;
import com.chainbinder.bind.Binding;
import com.chainbinder.compat.PetVaultBridge;
import com.chainbinder.ride.RideHandler;
import com.chainbinder.tame.Tameability;
import com.chainbinder.tame.Taming;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class TameChoicePacket {
    public final int entityId;
    public final boolean mountable;
    public final double offY;
    public final double offZ;
    public final boolean follow;
    public final boolean release;
    public final int flight;
    public final boolean guard;
    public final double offX;
    public final float seatYaw;

    public TameChoicePacket(int entityId, boolean mountable, double offY, double offZ,
                            boolean follow, boolean release, int flight, boolean guard, double offX, float seatYaw) {
        this.entityId = entityId;
        this.mountable = mountable;
        this.offY = offY;
        this.offZ = offZ;
        this.follow = follow;
        this.release = release;
        this.flight = flight;
        this.guard = guard;
        this.offX = offX;
        this.seatYaw = seatYaw;
    }

    public TameChoicePacket(FriendlyByteBuf buf) {
        this.entityId = buf.readVarInt();
        this.mountable = buf.readBoolean();
        this.offY = buf.readDouble();
        this.offZ = buf.readDouble();
        this.follow = buf.readBoolean();
        this.release = buf.readBoolean();
        this.flight = buf.readVarInt();
        this.guard = buf.readBoolean();
        this.offX = buf.readDouble();
        this.seatYaw = buf.readFloat();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(this.entityId);
        buf.writeBoolean(this.mountable);
        buf.writeDouble(this.offY);
        buf.writeDouble(this.offZ);
        buf.writeBoolean(this.follow);
        buf.writeBoolean(this.release);
        buf.writeVarInt(this.flight);
        buf.writeBoolean(this.guard);
        buf.writeDouble(this.offX);
        buf.writeFloat(this.seatYaw);
    }

    public boolean handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            Entity raw = player.level().getEntity(this.entityId);
            if (!(raw instanceof LivingEntity target)) return;
            if (player.distanceToSqr(target) > 64.0D * 64.0D) return;

            double y = Math.max(0.0D, Math.min(target.getBbHeight() + 2.0D, this.offY));
            double z = Math.max(-4.0D, Math.min(4.0D, this.offZ));
            int flight = Math.max(0, Math.min(2, this.flight));
            double sideways = Math.max(-3.0D, Math.min(3.0D, this.offX));

            if (this.release) {
                if (!Taming.isOwnedBy(target, player)) return;
                if (target.getPassengers().contains(player)) player.stopRiding();
                RideHandler.clearRideState(target);
                PetVaultBridge.onReleased(player, target);
                Taming.untame(target);
                player.displayClientMessage(Component.translatable("chainbinder.msg.released",
                        target.getDisplayName()).withStyle(ChatFormatting.GRAY), true);
                return;
            }

            if (Taming.isTamed(target)) {
                if (!Taming.isOwnedBy(target, player)) return;
                Taming.apply(target, this.mountable, y, z, sideways, this.follow, flight, this.guard, this.seatYaw);
                if (target.getPassengers().contains(player)) {
                    RideHandler.place(player, target, 1.0F);
                    Net.sendToPlayer(player, new RideOffsetPacket(target.getId(), y, z, sideways, this.seatYaw));
                }
                return;
            }

            if (Tameability.hasOwnTamingSystem(target)) {
                player.displayClientMessage(Component.translatable("chainbinder.msg.already_tameable",
                        target.getDisplayName()).withStyle(ChatFormatting.RED), false);
                return;
            }

            if (!Binding.isBound(target) || !Binding.canBind(target, player)) {
                player.displayClientMessage(Component.translatable("chainbinder.msg.not_bound")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }

            int cap = Config.MAX_TAMED.get();
            if (cap > 0) {
                AABB wide = player.getBoundingBox().inflate(256.0D);
                long count = player.level().getEntitiesOfClass(LivingEntity.class, wide,
                        e -> Taming.isOwnedBy(e, player)).size();
                if (count >= cap) {
                    player.displayClientMessage(Component.translatable("chainbinder.msg.cap", cap)
                            .withStyle(ChatFormatting.RED), true);
                    return;
                }
            }

            Taming.tame(target, player, this.mountable, y, z, sideways, this.follow, flight, this.guard, this.seatYaw);
            Binding.release(target);
            PetVaultBridge.onTamed(player, target);
            target.level().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.NEUTRAL, 1.0F, 1.2F);
            target.level().playSound(null, target.blockPosition(), SoundEvents.CHAIN_BREAK,
                    SoundSource.NEUTRAL, 1.0F, 0.9F);
            player.displayClientMessage(Component.translatable("chainbinder.msg.tamed",
                    target.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
        });
        ctx.get().setPacketHandled(true);
        return true;
    }
}
