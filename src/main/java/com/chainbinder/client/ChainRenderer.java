package com.chainbinder.client;

import com.chainbinder.ChainBinder;
import com.chainbinder.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The chains.
 *
 * Each one sprouts out of the ground and spirals up around the mob, growing over about two thirds
 * of a second from the moment it takes hold. Strand count, thickness, how far out they bite into
 * the ground and how many times they wrap all scale with the size of what is being held, so a
 * spider gets a few fine chains and something enormous gets a cage.
 */
public final class ChainRenderer {

    private static final ResourceLocation CHAIN_TEXTURE =
            new ResourceLocation(ChainBinder.MODID, "textures/entity/chain.png");

    /** Ticks for a chain to climb from the ground to the top of its wrap. */
    private static final float GROW_TICKS = 14.0F;
    private static final int STEPS = 22;

    public static void render(PoseStack pose, float partialTick, Vec3 camera) {
        if (!Config.RENDER_CHAINS.get()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        AABB area = mc.player.getBoundingBox().inflate(72.0D);
        var targets = mc.level.getEntities((Entity) null, area,
                e -> e instanceof LivingEntity && ClientState.isBound(e.getId()));
        if (targets.isEmpty()) return;

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType glow = RenderType.entityTranslucentEmissive(CHAIN_TEXTURE);
        VertexConsumer consumer = buffers.getBuffer(glow);

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f matrix = pose.last().pose();

        for (Entity raw : targets) {
            if (raw instanceof LivingEntity mob) drawMob(matrix, consumer, mob, partialTick, mc);
        }

        pose.popPose();
        buffers.endBatch(glow);
    }

    private static void drawMob(Matrix4f matrix, VertexConsumer consumer, LivingEntity mob,
                                float partialTick, Minecraft mc) {
        double x = Mth.lerp(partialTick, mob.xOld, mob.getX());
        double y = Mth.lerp(partialTick, mob.yOld, mob.getY());
        double z = Mth.lerp(partialTick, mob.zOld, mob.getZ());

        float h = Math.max(0.5F, mob.getBbHeight());
        float w = Math.max(0.3F, mob.getBbWidth());

        float age = ClientState.boundFor(mob.getId()) + partialTick;
        float grow = Mth.clamp(age / GROW_TICKS, 0.0F, 1.0F);
        grow = grow * grow * (3.0F - 2.0F * grow);          // ease out, so it lands rather than snaps
        if (grow <= 0.01F) return;

        int strands = Mth.clamp(3 + (int) (h * 0.9F), 3, 9);
        float thickness = Mth.clamp(0.045F + w * 0.07F, 0.045F, 0.34F);
        double groundRadius = w * 0.75D + 0.85D;
        double bodyRadius = w * 0.55D + 0.1D;
        double turns = 1.1D + h * 0.38D;

        int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y + h * 0.5D, z));
        int rgb = ClientState.colourOf(mob.getId());
        int surface = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (int) Math.floor(x), (int) Math.floor(z));
        double groundY = (y - surface) > 24.0D ? y - 2.5D : Math.min(y, surface);

        // a slow shimmer so the chains look alive rather than welded in place
        double shimmer = Math.sin((mc.level.getGameTime() + partialTick) * 0.09D) * 0.035D;

        for (int s = 0; s < strands; s++) {
            double base = (Math.PI * 2 / strands) * s;

            List<Vec3> path = new ArrayList<>(STEPS + 2);
            // the spike that bites into the ground
            path.add(new Vec3(x + Math.cos(base) * groundRadius, groundY - 0.35D,
                    z + Math.sin(base) * groundRadius));

            for (int i = 0; i <= STEPS; i++) {
                double t = (i / (double) STEPS) * grow;
                double ease = t * t * (3.0D - 2.0D * t);
                double radius = Mth.lerp(ease, groundRadius, bodyRadius) + shimmer;
                double angle = base + t * turns * Math.PI * 2;
                double py = Mth.lerp(t, groundY, y + h * 0.94D);
                path.add(new Vec3(x + Math.cos(angle) * radius, py, z + Math.sin(angle) * radius));
            }

            for (int i = 0; i < path.size() - 1; i++) {
                segment(matrix, consumer, path.get(i), path.get(i + 1), light, thickness, rgb);
            }
        }
    }

    /** One link run, two crossed strips so it reads as solid from every angle. */
    private static void segment(Matrix4f matrix, VertexConsumer consumer, Vec3 from, Vec3 to,
                                int light, float half, int rgb) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < 0.001D) return;

        Vec3 dir = delta.scale(1.0D / length);
        Vec3 helper = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 a = dir.cross(helper).normalize().scale(half);
        Vec3 b = dir.cross(a.normalize()).normalize().scale(half);

        float vMax = (float) Math.max(0.5D, length / (half * 2.6D));

        quad(matrix, consumer, from.add(a), from.subtract(a), to.subtract(a), to.add(a), vMax, light, b, rgb);
        quad(matrix, consumer, from.add(b), from.subtract(b), to.subtract(b), to.add(b), vMax, light, a, rgb);
    }

    private static void quad(Matrix4f matrix, VertexConsumer consumer,
                             Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                             float vMax, int light, Vec3 normal, int rgb) {
        Vec3 n = normal.normalize();
        vertex(matrix, consumer, p1, 0.0F, 0.0F, light, n, rgb);
        vertex(matrix, consumer, p2, 1.0F, 0.0F, light, n, rgb);
        vertex(matrix, consumer, p3, 1.0F, vMax, light, n, rgb);
        vertex(matrix, consumer, p4, 0.0F, vMax, light, n, rgb);
    }

    private static void vertex(Matrix4f matrix, VertexConsumer consumer, Vec3 pos,
                               float u, float v, int light, Vec3 normal, int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        consumer.vertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z)
                .color(r, g, b, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal((float) normal.x, (float) normal.y, (float) normal.z)
                .endVertex();
    }

    private ChainRenderer() {}
}
