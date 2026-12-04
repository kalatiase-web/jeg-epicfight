package com.chainbinder.item;

import com.chainbinder.Config;
import com.chainbinder.Registration;
import com.chainbinder.bind.Binding;
import com.chainbinder.entity.StaffAnchor;
import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.tame.Tameability;
import com.chainbinder.tame.Taming;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

public class BindingStaffItem extends Item {

    public final StaffTier tier;

    public BindingStaffItem(StaffTier tier) {
        super(new Item.Properties().stacksTo(1).rarity(tier.rarity).fireResistant());
        this.tier = tier;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }

        // find the floor under the player so the staff really sinks into the ground
        Vec3 from = player.position();
        Vec3 to = from.add(0.0D, -6.0D, 0.0D);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        Vec3 pos = hit.getType() == HitResult.Type.BLOCK
                ? new Vec3(from.x, hit.getLocation().y, from.z)
                : from;

        StaffAnchor anchor = new StaffAnchor(level, player,
                Math.min(this.tier.holdTicks, Config.ANCHOR_DURATION.get()), this.tier);
        anchor.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0.0F);
        level.addFreshEntity(anchor);

        level.playSound(null, BlockPos.containing(pos), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 0.6F);
        level.playSound(null, BlockPos.containing(pos), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.4F);

        player.getCooldowns().addCooldown(this,
                Math.min(this.tier.holdTicks, Config.ANCHOR_DURATION.get()) + this.tier.cooldown);
        player.swing(hand, true);
        player.displayClientMessage(Component.translatable("chainbinder.msg.anchor_placed")
                .withStyle(ChatFormatting.AQUA), true);

        return InteractionResultHolder.consume(stack);
    }

    /** Right-clicking a chained mob with the staff opens the taming UI. */
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }

        if (Taming.isTamed(target)) {
            if (!Taming.isOwnedBy(target, player)) {
                player.displayClientMessage(Component.translatable("chainbinder.msg.not_yours")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            Net.sendToPlayer(sp, OpenTameScreenPacket.settings(target));
            return InteractionResult.SUCCESS;
        }

        if (Tameability.hasOwnTamingSystem(target)) {
            player.displayClientMessage(Component.translatable("chainbinder.msg.already_tameable",
                    target.getDisplayName()).withStyle(ChatFormatting.RED), false);
            player.level().playSound(null, target.blockPosition(),
                    net.minecraft.sounds.SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS,
                    0.8F, 1.0F);
            return InteractionResult.FAIL;
        }

        if (!Binding.isBound(target)) {
            player.displayClientMessage(Component.translatable("chainbinder.msg.not_bound")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!Binding.canBind(target, player)) {
            player.displayClientMessage(Component.translatable("chainbinder.msg.cannot_tame")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        Net.sendToPlayer(sp, OpenTameScreenPacket.firstTime(target));
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("chainbinder.tip.tier", this.tier.tier, this.tier.power)
                .withStyle(style -> style.withColor(this.tier.colour)));
        tip.add(Component.translatable("chainbinder.tip.staff1").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("chainbinder.tip.staff2",
                Math.min(this.tier.radius, Config.RADIUS.get())).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("chainbinder.tip.strength").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.translatable("chainbinder.tip.staff3").withStyle(ChatFormatting.DARK_AQUA));
    }
}
