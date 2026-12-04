package com.chainbinder.client;

import com.chainbinder.ChainBinder;
import com.chainbinder.net.AbilityPacket;
import com.chainbinder.net.JumpPacket;
import com.chainbinder.net.Net;
import com.chainbinder.ride.RideHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ChainBinder.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientForgeEvents {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        while (ClientSetup.ABILITY_KEY.consumeClick()) {
            Net.sendToServer(new AbilityPacket(AbilityPacket.USE));
        }
        while (ClientSetup.RECALL_KEY.consumeClick()) {
            Net.sendToServer(new AbilityPacket(AbilityPacket.RECALL));
        }

        // seat the local player exactly where the server seats them
        Entity vehicle = mc.player.getVehicle();
        if (vehicle instanceof LivingEntity mob && vehicle.getId() == ClientState.rideVehicleId) {
            if (mob.getControllingPassenger() != mc.player) {
                mob.setYRot(mc.player.getYRot());
                mob.yRotO = mob.getYRot();
                mob.setYHeadRot(mc.player.getYRot());
                mob.yBodyRot = mc.player.getYRot();
                Vec3 seat = RideHandler.seatPos(mob, ClientState.rideOffY, ClientState.rideOffZ, ClientState.rideOffX, 1.0F);
                mc.player.setPos(seat.x, seat.y, seat.z);
                // sit the way the seat was designed, not always facing the mob's nose
                mc.player.yBodyRot = mob.getYRot() + ClientState.rideYaw;
                mc.player.yBodyRotO = mc.player.yBodyRot;
            }

            boolean jump = mc.options.keyJump.isDown();
            if (jump != ClientState.lastJump) {
                ClientState.lastJump = jump;
                Net.sendToServer(new JumpPacket(jump));
            }
        } else {
            if (vehicle == null && ClientState.rideVehicleId != -1) ClientState.rideVehicleId = -1;
            if (ClientState.lastJump) {
                ClientState.lastJump = false;
                Net.sendToServer(new JumpPacket(false));
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        ChainRenderer.render(event.getPoseStack(), event.getPartialTick(),
                event.getCamera().getPosition());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientState.clear();
    }

    private ClientForgeEvents() {}
}
