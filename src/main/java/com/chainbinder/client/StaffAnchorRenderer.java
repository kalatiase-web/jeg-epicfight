package com.chainbinder.client;

import com.chainbinder.Registration;
import com.chainbinder.entity.StaffAnchor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class StaffAnchorRenderer extends EntityRenderer<StaffAnchor> {

    private final ItemRenderer itemRenderer;
    private final ItemStack stack;

    public StaffAnchorRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.stack = new ItemStack(Registration.BINDING_STAFF.get());
    }

    @Override
    public void render(StaffAnchor entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0.0D, 1.05D, 0.0D);
        float spin = (entity.tickCount + partialTick) * 1.2F;
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.mulPose(Axis.ZP.rotationDegrees(4.0F));
        pose.scale(2.6F, 2.6F, 2.6F);
        this.itemRenderer.renderStatic(this.stack, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, entity.level(), 0);
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(StaffAnchor entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
