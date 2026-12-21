package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;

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
        Texture texture = BBSModClient.getTextures().getTexture(Icons.ATLAS, FilterMode.NEAREST, true);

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

            GlState._enableBlend();
            GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);
            GlState._disableCull();
            GlState._disableDepthTest();
            BBSModClient.getTextures().bindTexture(texture);

            builder.addVertex(matrix, -QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).setUv(u0, v1).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).setUv(u1, v1).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).setUv(u1, v0).setColor(1F, 1F, 1F, 1F);
            builder.addVertex(matrix, -QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).setUv(u0, v0).setColor(1F, 1F, 1F, 1F);

            ImmediateDraw.draw(builder.buildOrThrow(), BbsRenderPipelines.GUI_TEXTURED.pipeline());
        }
        finally
        {
            matrices.popPose();
        }
    }

    private ModelBlockLockRenderer()
    {}
}
