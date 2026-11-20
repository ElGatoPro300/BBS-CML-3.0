package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import mchorse.bbs_mod.client.render.Tesselator;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/**
 * Billboard padlock drawn inside a locked model block's F3 debug outline.
 */
public final class ModelBlockLockRenderer
{
    private static final float QUAD_HALF_SIZE = 0.35F;

    public static void renderLocked(ModelBlockEntity entity, PoseStack matrices)
    {
        Minecraft mc = Minecraft.getInstance();

        if (entity == null || !mc.debugEntries.isOverlayVisible() || !BbsOpClientState.isConnected())
        {
            return;
        }

        String id = AssetLockManager.modelBlockId(entity.getLevel(), entity.getBlockPos());

        if (AssetLockClient.get(AssetLockType.MODEL_BLOCK, id) == null
            || (!AssetLockClient.isLockedForSelf(AssetLockType.MODEL_BLOCK, id) && !AssetLockClient.canManage()))
        {
            return;
        }

        render(matrices, mc.gameRenderer.mainCamera());
    }

    private static void render(PoseStack matrices, Camera camera)
    {
        Texture texture = BBSModClient.getTextures().getTexture(Icons.ATLAS, GL11.GL_NEAREST, true);

        if (texture == null || !texture.isValid())
        {
            return;
        }

        Icon icon = Icons.LOCKED;
        float u0 = icon.x / (float) icon.textureW;
        float u1 = (icon.x + icon.w) / (float) icon.textureW;
        float v0 = icon.y / (float) icon.textureH;
        float v1 = (icon.y + icon.h) / (float) icon.textureH;

        matrices.pushPose();
        matrices.translate(0.5F, 0.5F, 0.5F);
        matrices.rotate(camera.rotation());

        try (RenderPassState ignored = new RenderPassState())
        {
            Matrix4f matrix = matrices.last().pose();
            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

            com.mojang.renderpearl.backend.opengl.GlStateManager._enableBlend(0);
            com.mojang.renderpearl.backend.opengl.GlStateManager._blendFuncSeparate(770, 771, 1, 0);
            com.mojang.renderpearl.backend.opengl.GlStateManager._disableCull();
            com.mojang.renderpearl.backend.opengl.GlStateManager._disableDepthTest();
            BBSModClient.getTextures().bindTexture(texture);

            builder.addVertex(matrix, -QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).setUv(u0, v1).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).setUv(u1, v1).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).setUv(u1, v0).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, -QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).setUv(u0, v0).setColor(1F, 1F, 1F, 1F);

            mchorse.bbs_mod.graphics.ImmediateDraw.draw(builder.buildOrThrow(), net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED);
        }
        finally
        {
            matrices.popPose();
        }
    }

    private ModelBlockLockRenderer()
    {}
}
