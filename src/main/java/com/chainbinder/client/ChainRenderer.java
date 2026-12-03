package com.chainbinder.client;

import com.chainbinder.ChainBinder;
import com.chainbinder.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws real chain geometry wrapping every chained mob, anchored into the ground. */
public final class ChainRenderer {

    private static final ResourceLocation CHAIN_TEXTURE =
            new ResourceLocation(ChainBinder.MODID, "textures/entity/chain.png");
    private static final int CHAINS_PER_MOB = 4;
    private static final float HALF_WIDTH = 0.085F;

    public static void render(PoseStack pose, float partialTick, Vec3 camera) {
        if (!Config.RENDER_CHAINS.get()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        AABB area = mc.player.getBoundingBox().inflate(72.0D);
        var targets = mc.level.getEntities((Entity) null, area,
                e -> e instanceof LivingEntity && ClientState.isBound(e.getId()));
        if (targets.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityCutoutNoCull(CHAIN_TEXTURE);
        VertexConsumer consumer = buffers.getBuffer(type);

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = pose.last().pose();

        for (Entity raw : targets) {
            if (!(raw instanceof LivingEntity mob)) continue;
            drawMob(matrix, consumer, mob, partialTick, mc);
        }

        pose.popPose();
        buffers.endBatch(type);
    }

    private static void drawMob(Matrix4f matrix, VertexConsumer consumer, LivingEntity mob,
                                float partialTick, Minecraft mc) {
        double x = Mth.lerp(partialTick, mob.xOld, mob.getX());
        double y = Mth.lerp(partialTick, mob.yOld, mob.getY());
        double z = Mth.lerp(partialTick, mob.zOld, mob.getZ());

        float height = Math.max(0.4F, mob.getBbHeight());
        float width = Math.max(0.3F, mob.getBbWidth());

        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y + height * 0.5D, z));

        int surface = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (int) Math.floor(x), (int) Math.floor(z));
        double groundY = (y - surface) > 24.0D ? y - 3.0D : Math.min(y, surface);

        double spread = width * 0.55D + 0.5D;
        for (int i = 0; i < CHAINS_PER_MOB; i++) {
            double angle = (Math.PI * 2 / CHAINS_PER_MOB) * i + Math.PI / 4;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);

            Vec3 start = new Vec3(x + cos * spread, groundY + 0.02D, z + sin * spread);
            Vec3 end = new Vec3(x + cos * (width * 0.22D), y + height * (i % 2 == 0 ? 0.55D : 0.38D),
                    z + sin * (width * 0.22D));
            segment(matrix, consumer, start, end, light);

            // a short wrap around the body so it reads as bound, not just tethered
            Vec3 wrapA = new Vec3(x + cos * width * 0.55D, y + height * 0.5D, z + sin * width * 0.55D);
            Vec3 wrapB = new Vec3(x - sin * width * 0.55D, y + height * 0.5D, z + cos * width * 0.55D);
            segment(matrix, consumer, wrapA, wrapB, light);
        }
    }

    /** One chain run, built as two crossed strips so it looks solid from every angle. */
    private static void segment(Matrix4f matrix, VertexConsumer consumer, Vec3 from, Vec3 to, int light) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < 0.05D) return;

        Vec3 dir = delta.scale(1.0D / length);
        Vec3 helper = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 a = dir.cross(helper).normalize().scale(HALF_WIDTH);
        Vec3 b = dir.cross(a.normalize()).normalize().scale(HALF_WIDTH);

        float vMax = (float) Math.max(1.0D, length / 0.5D);

        quad(matrix, consumer, from.add(a), from.subtract(a), to.subtract(a), to.add(a), vMax, light, b);
        quad(matrix, consumer, from.add(b), from.subtract(b), to.subtract(b), to.add(b), vMax, light, a);
    }

    private static void quad(Matrix4f matrix, VertexConsumer consumer,
                             Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                             float vMax, int light, Vec3 normal) {
        Vec3 n = normal.normalize();
        vertex(matrix, consumer, p1, 0.0F, 0.0F, light, n);
        vertex(matrix, consumer, p2, 1.0F, 0.0F, light, n);
        vertex(matrix, consumer, p3, 1.0F, vMax, light, n);
        vertex(matrix, consumer, p4, 0.0F, vMax, light, n);
    }

    private static void vertex(Matrix4f matrix, VertexConsumer consumer, Vec3 pos,
                               float u, float v, int light, Vec3 normal) {
        consumer.vertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal((float) normal.x, (float) normal.y, (float) normal.z)
                .endVertex();
    }

    private ChainRenderer() {}
}
