package com.chainbinder.client;

import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.net.TameChoicePacket;
import com.chainbinder.tame.Taming;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Taming / mount UI.
 *
 * The mob's real model is drawn in a viewport you can spin on both axes and zoom into, with your
 * own player model shown sitting wherever the seat currently is. Clicking the model puts the seat
 * exactly where you clicked: the click is run back through the same transform the model was drawn
 * with, so the point you pick is the point on the body you can see, from any angle.
 */
public class TameScreen extends Screen {

    private static final int PANEL_W = 392;
    private static final int PANEL_H = 272;

    private static final int BG = 0xEE0D1115;
    private static final int VIEW_BG = 0xFF141A20;
    private static final int EDGE = 0xFF3FE8D0;
    private static final int EDGE_SOFT = 0x553FE8D0;
    private static final int MARKER = 0xFFFFD24A;

    private final LivingEntity target;
    private final boolean settingsMode;
    private final double autoY;
    private final double autoZ;
    private final boolean autoFlies;

    private boolean mountable;
    private boolean follow;
    private boolean guard;
    private int flight;
    private double offY;
    private double offZ;
    private double offX;
    private float seatYaw;

    private float viewYaw = 90.0F;
    private float viewPitch = 0.0F;
    private float zoom = 1.0F;
    private float baseScale = 16.0F;
    private boolean showRider = true;
    private float panX;
    private float panY;

    private Button mountButton;
    private Button flightButton;
    private Button followButton;
    private Button guardButton;
    private Button riderButton;
    private Button facingButton;

    private int viewX0, viewY0, viewX1, viewY1;
    private float scale;
    private int originX, originY;

    /** The exact transform the model was last drawn with; marker and picking both go through it. */
    private Matrix4f viewMatrix;

    public TameScreen(LivingEntity target, OpenTameScreenPacket packet) {
        super(Component.translatable(packet.settingsMode
                ? "chainbinder.screen.settings" : "chainbinder.screen.tame", target.getDisplayName()));
        this.target = target;
        this.settingsMode = packet.settingsMode;
        this.mountable = packet.mountable;
        this.follow = packet.follow;
        this.guard = packet.guard;
        this.flight = packet.flight;
        this.offY = packet.offY;
        this.offZ = packet.offZ;
        this.offX = packet.offX;
        this.seatYaw = packet.seatYaw;
        this.autoY = packet.autoY;
        this.autoZ = packet.autoZ;
        this.autoFlies = packet.autoFlies;
    }

    private int left() { return (this.width - PANEL_W) / 2; }
    private int top() { return (this.height - PANEL_H) / 2; }

    @Override
    protected void init() {
        int x0 = left();
        int y0 = top();

        this.viewX0 = x0 + 12;
        this.viewY0 = y0 + 30;
        this.viewX1 = x0 + 212;
        this.viewY1 = y0 + 226;

        float h = Math.max(0.5F, this.target.getBbHeight());
        float w = Math.max(0.5F, this.target.getBbWidth());
        float byHeight = (this.viewY1 - this.viewY0 - 30) / h;
        float byWidth = (this.viewX1 - this.viewX0 - 24) / Math.max(w, h * 0.35F);
        this.baseScale = Math.max(4.0F, Math.min(byHeight, byWidth));
        this.scale = this.baseScale * this.zoom;
        this.originX = (this.viewX0 + this.viewX1) / 2 + (int) this.panX;
        this.originY = this.viewY1 - 24 + (int) this.panY;

        int bx = x0 + 220;
        int bw = 160;
        int by = y0 + 32;

        this.mountButton = this.addRenderableWidget(Button.builder(mountLabel(), b -> {
            this.mountable = !this.mountable;
            this.mountButton.setMessage(mountLabel());
        }).bounds(bx, by, bw, 20).build());

        this.flightButton = this.addRenderableWidget(Button.builder(flightLabel(), b -> {
            this.flight = (this.flight + 1) % 3;
            this.flightButton.setMessage(flightLabel());
        }).bounds(bx, by + 22, bw, 20).build());

        this.followButton = this.addRenderableWidget(Button.builder(followLabel(), b -> {
            this.follow = !this.follow;
            this.followButton.setMessage(followLabel());
        }).bounds(bx, by + 44, bw, 20).build());

        this.guardButton = this.addRenderableWidget(Button.builder(guardLabel(), b -> {
            this.guard = !this.guard;
            this.guardButton.setMessage(guardLabel());
        }).bounds(bx, by + 66, bw, 20).build());

        this.riderButton = this.addRenderableWidget(Button.builder(riderLabel(), b -> {
            this.showRider = !this.showRider;
            this.riderButton.setMessage(riderLabel());
        }).bounds(bx, by + 88, bw, 20).build());

        this.facingButton = this.addRenderableWidget(Button.builder(facingLabel(), b -> {
            this.seatYaw = (this.seatYaw + 90.0F) % 360.0F;
            this.facingButton.setMessage(facingLabel());
        }).bounds(bx, by + 110, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.view"), b -> {
            this.viewYaw = 90.0F;
            this.viewPitch = 0.0F;
            this.zoom = 1.0F;
            this.panX = 0.0F;
            this.panY = 0.0F;
            this.scale = this.baseScale;
            this.originX = (this.viewX0 + this.viewX1) / 2;
            this.originY = this.viewY1 - 24;
        }).bounds(bx, by + 132, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.auto"), b -> {
            this.offY = this.autoY;
            this.offZ = this.autoZ;
            this.offX = 0.0D;
        }).bounds(bx, by + 154, bw, 20).build());

        // quick starting points, worked out from the mob's own proportions
        int px = this.viewX0;
        int pw = (this.viewX1 - this.viewX0 - 9) / 4;
        double bodyH = this.target.getBbHeight();
        double bodyW = this.target.getBbWidth();
        addPreset(px, this.viewY1 + 18, pw, "chainbinder.screen.preset.back", bodyH * 0.78D, -bodyW * 0.12D, 0.0D);
        addPreset(px + pw + 3, this.viewY1 + 18, pw, "chainbinder.screen.preset.neck", bodyH * 0.86D, bodyW * 0.30D, 0.0D);
        addPreset(px + (pw + 3) * 2, this.viewY1 + 18, pw, "chainbinder.screen.preset.head", bodyH * 0.98D, bodyW * 0.45D, 0.0D);
        addPreset(px + (pw + 3) * 3, this.viewY1 + 18, pw, "chainbinder.screen.preset.side", bodyH * 0.72D, 0.0D, bodyW * 0.55D);

        this.addRenderableWidget(Button.builder(Component.translatable(this.settingsMode
                ? "chainbinder.screen.save" : "chainbinder.screen.confirm"), b -> {
            send(false);
            this.onClose();
        }).bounds(bx, by + 180, bw, 20).build());

        if (this.settingsMode) {
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.release")
                    .withStyle(ChatFormatting.RED), b -> {
                send(true);
                this.onClose();
            }).bounds(bx, by + 202, (bw / 2) - 2, 20).build());
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.cancel"),
                    b -> this.onClose()).bounds(bx + (bw / 2) + 2, by + 202, (bw / 2) - 2, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.cancel"),
                    b -> this.onClose()).bounds(bx, by + 202, bw, 20).build());
        }
    }

    private void addPreset(int x, int y, int w, String key, double oy, double oz, double ox) {
        this.addRenderableWidget(Button.builder(Component.translatable(key), b -> {
            this.offY = oy;
            this.offZ = oz;
            this.offX = ox;
            this.mountable = true;
            this.mountButton.setMessage(mountLabel());
        }).bounds(x, y, w, 18).build());
    }

    private Component facingLabel() {
        String key = switch (Math.round(this.seatYaw / 90.0F) % 4) {
            case 1 -> "chainbinder.screen.facing.left";
            case 2 -> "chainbinder.screen.facing.back";
            case 3 -> "chainbinder.screen.facing.right";
            default -> "chainbinder.screen.facing.forward";
        };
        return Component.translatable(key).withStyle(ChatFormatting.GRAY);
    }

    private void send(boolean release) {
        Net.sendToServer(new TameChoicePacket(this.target.getId(), this.mountable,
                this.offY, this.offZ, this.follow, release, this.flight, this.guard, this.offX, this.seatYaw));
    }

    private Component mountLabel() {
        return Component.translatable(this.mountable
                        ? "chainbinder.screen.mountable.on" : "chainbinder.screen.mountable.off")
                .withStyle(this.mountable ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    private Component followLabel() {
        return Component.translatable(this.follow
                        ? "chainbinder.screen.follow.on" : "chainbinder.screen.follow.off")
                .withStyle(this.follow ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    private Component guardLabel() {
        return Component.translatable(this.guard
                        ? "chainbinder.screen.guard.on" : "chainbinder.screen.guard.off")
                .withStyle(this.guard ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    private Component riderLabel() {
        return Component.translatable(this.showRider
                        ? "chainbinder.screen.rider.on" : "chainbinder.screen.rider.off")
                .withStyle(ChatFormatting.GRAY);
    }

    private Component flightLabel() {
        String key = switch (this.flight) {
            case Taming.FLIGHT_ALWAYS -> "chainbinder.screen.flight.always";
            case Taming.FLIGHT_NEVER -> "chainbinder.screen.flight.never";
            default -> this.autoFlies ? "chainbinder.screen.flight.auto_yes" : "chainbinder.screen.flight.auto_no";
        };
        return Component.translatable(key).withStyle(this.flight == Taming.FLIGHT_NEVER
                ? ChatFormatting.GRAY : ChatFormatting.AQUA);
    }

    /* ------------------------------------------------------------------ picking */

    private boolean inView(double mx, double my) {
        return mx >= this.viewX0 && mx <= this.viewX1 && my >= this.viewY0 && my <= this.viewY1;
    }

    /** Where the seat point lands on screen, through the model's own transform. */
    private Vector3f seatOnScreen() {
        if (this.viewMatrix == null) return null;
        Vector3f p = new Vector3f((float) this.offX, (float) this.offY, (float) this.offZ);
        this.viewMatrix.transformPosition(p);
        return p;
    }

    /**
     * Run the click back through the inverse of the model's transform, keeping the depth the seat
     * already had. That way the two axes you can see follow the mouse and the one you cannot see
     * stays put, so you spin the model and refine from another angle.
     */
    private void pick(double mx, double my) {
        if (this.viewMatrix == null) return;
        Vector3f current = seatOnScreen();
        if (current == null) return;

        Vector3f click = new Vector3f((float) mx, (float) my, current.z);
        new Matrix4f(this.viewMatrix).invert().transformPosition(click);

        double limit = Math.max(2.0D, this.target.getBbWidth() * 2.0D);
        this.offX = Math.max(-limit, Math.min(limit, click.x));
        this.offZ = Math.max(-limit, Math.min(limit, click.z));
        this.offY = Math.max(0.0D, Math.min(this.target.getBbHeight() + 1.5D, click.y));

        this.mountable = true;
        this.mountButton.setMessage(mountLabel());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (inView(mx, my) && button == 0) {
            pick(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && inView(mx, my)) {
            pick(mx, my);
            return true;
        }
        if (button == 1 || button == 2) {
            if (hasShiftDown() || button == 2) {
                // slide the model around inside the viewport
                this.panX += (float) dx;
                this.panY += (float) dy;
                this.originX = (this.viewX0 + this.viewX1) / 2 + (int) this.panX;
                this.originY = this.viewY1 - 24 + (int) this.panY;
            } else {
                this.viewYaw = (this.viewYaw + (float) dx * 1.5F) % 360.0F;
                this.viewPitch = Mth.clamp(this.viewPitch + (float) dy * 1.5F, -89.0F, 89.0F);
            }
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (inView(mx, my)) {
            this.zoom = (float) Math.max(0.2D, Math.min(12.0D, this.zoom * Math.pow(1.15D, delta)));
            this.scale = this.baseScale * this.zoom;
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        double step = (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? 0.01D : 0.05D;
        switch (key) {
            case GLFW.GLFW_KEY_UP -> { this.offY = Math.min(this.target.getBbHeight() + 1.5D, this.offY + step); return true; }
            case GLFW.GLFW_KEY_DOWN -> { this.offY = Math.max(0.0D, this.offY - step); return true; }
            case GLFW.GLFW_KEY_RIGHT -> { this.offZ += step; return true; }
            case GLFW.GLFW_KEY_LEFT -> { this.offZ -= step; return true; }
            case GLFW.GLFW_KEY_PAGE_UP -> { this.offX += step; return true; }
            case GLFW.GLFW_KEY_PAGE_DOWN -> { this.offX -= step; return true; }
            case GLFW.GLFW_KEY_Q -> { this.viewYaw = (this.viewYaw - 15.0F) % 360.0F; return true; }
            case GLFW.GLFW_KEY_E -> { this.viewYaw = (this.viewYaw + 15.0F) % 360.0F; return true; }
            default -> { }
        }
        return super.keyPressed(key, scan, mods);
    }

    /* ------------------------------------------------------------------ drawing */

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(0, 0, this.width, this.height, 0x90000000);

        int x0 = left();
        int y0 = top();
        int x1 = x0 + PANEL_W;
        int y1 = y0 + PANEL_H;

        gui.fill(x0, y0, x1, y1, BG);
        gui.fill(x0, y0, x1, y0 + 1, EDGE);
        gui.fill(x0, y1 - 1, x1, y1, EDGE_SOFT);
        gui.fill(x0, y0, x0 + 1, y1, EDGE_SOFT);
        gui.fill(x1 - 1, y0, x1, y1, EDGE_SOFT);

        gui.drawCenteredString(this.font, this.title, this.width / 2, y0 + 10, 0xFF3FE8D0);

        gui.fill(this.viewX0, this.viewY0, this.viewX1, this.viewY1, VIEW_BG);
        gui.fill(this.viewX0, this.viewY0, this.viewX1, this.viewY0 + 1, EDGE_SOFT);
        gui.fill(this.viewX0, this.viewY1 - 1, this.viewX1, this.viewY1, EDGE_SOFT);
        gui.fill(this.viewX0, this.viewY0, this.viewX0 + 1, this.viewY1, EDGE_SOFT);
        gui.fill(this.viewX1 - 1, this.viewY0, this.viewX1, this.viewY1, EDGE_SOFT);

        gui.enableScissor(this.viewX0 + 1, this.viewY0 + 1, this.viewX1 - 1, this.viewY1 - 1);
        drawModel(gui, partialTick);
        drawSeatMarker(gui);
        gui.disableScissor();

        super.render(gui, mouseX, mouseY, partialTick);

        String nums = String.format("h %.2f  fwd %.2f  side %.2f   %.1fx", this.offY, this.offZ, this.offX, this.zoom);
        gui.drawCenteredString(this.font, Component.literal(nums).withStyle(ChatFormatting.GRAY),
                (this.viewX0 + this.viewX1) / 2, this.viewY1 + 5, 0xFF8FA3AC);
        gui.drawCenteredString(this.font, Component.translatable("chainbinder.screen.pick_hint")
                .withStyle(ChatFormatting.DARK_GRAY), this.width / 2, y1 - 12, 0xFF66777E);
    }

    private void drawModel(GuiGraphics gui, float partialTick) {
        PoseStack pose = gui.pose();
        try {
            float bodyYaw = Mth.rotLerp(partialTick, this.target.yBodyRotO, this.target.yBodyRot);

            pose.pushPose();
            pose.translate(this.originX, this.originY, 80.0F);
            pose.scale(this.scale, -this.scale, this.scale);
            pose.mulPose(Axis.XP.rotationDegrees(this.viewPitch));
            pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - 180.0F + this.viewYaw));

            // capture the exact transform so the marker and the picking agree with what is drawn
            this.viewMatrix = new Matrix4f(pose.last().pose());

            Lighting.setupForEntityInInventory();
            EntityRenderDispatcher dispatcher = this.minecraft.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            MultiBufferSource.BufferSource buffers = this.minecraft.renderBuffers().bufferSource();
            dispatcher.render(this.target, 0.0D, 0.0D, 0.0D, 0.0F, partialTick, pose, buffers, 15728880);

            if (this.showRider && this.minecraft.player != null) {
                pose.pushPose();
                pose.translate(this.offX, this.offY, this.offZ);
                float riderYaw = Mth.rotLerp(partialTick,
                        this.minecraft.player.yBodyRotO, this.minecraft.player.yBodyRot);
                pose.mulPose(Axis.YP.rotationDegrees(riderYaw - 180.0F - this.seatYaw));
                dispatcher.render(this.minecraft.player, 0.0D, 0.0D, 0.0D, 0.0F, partialTick,
                        pose, buffers, 15728880);
                pose.popPose();
            }

            buffers.endBatch();
            dispatcher.setRenderShadow(true);
            Lighting.setupFor3DItems();
            pose.popPose();
        } catch (Exception ignored) {
            // some modded renderers refuse to draw outside the world; fall back to an outline
            int w = (int) (this.target.getBbWidth() * this.scale);
            int h = (int) (this.target.getBbHeight() * this.scale);
            gui.fill(this.originX - w / 2, this.originY - h, this.originX + w / 2, this.originY, 0x33FFFFFF);
        }
    }

    private void drawSeatMarker(GuiGraphics gui) {
        Vector3f p = seatOnScreen();
        if (p == null) return;
        int sx = (int) Math.round(p.x);
        int sy = (int) Math.round(p.y);
        gui.fill(sx - 7, sy, sx + 8, sy + 1, MARKER);
        gui.fill(sx, sy - 7, sx + 1, sy + 8, MARKER);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
