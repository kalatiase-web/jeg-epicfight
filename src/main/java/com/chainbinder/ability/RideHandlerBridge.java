package com.chainbinder.ability;

import com.chainbinder.ride.RideHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Tiny shim so the ability code can re-seat a rider after a teleport. */
final class RideHandlerBridge {
    static void replace(Player player, LivingEntity mob) {
        RideHandler.place(player, mob);
    }
    private RideHandlerBridge() {}
}
