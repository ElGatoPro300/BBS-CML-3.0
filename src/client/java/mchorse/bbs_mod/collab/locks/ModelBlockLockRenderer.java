package mchorse.bbs_mod.collab.locks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/**
 * Billboard padlock drawn inside a locked model block's F3 debug outline.
 */
public final class ModelBlockLockRenderer
{
    private static final float QUAD_HALF_SIZE = 0.35F;

    public static void renderLocked(ModelBlockEntity entity, MatrixStack matrices)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (entity == null || !mc.getDebugHud().shouldShowDebugHud() || !BbsOpClientState.isConnected())
        {
            return;
        }

        String id = AssetLockManager.modelBlockId(entity.getWorld(), entity.getPos());

        if (AssetLockClient.get(AssetLockType.MODEL_BLOCK, id) == null
            || (!AssetLockClient.isLockedForSelf(AssetLockType.MODEL_BLOCK, id) && !AssetLockClient.canManage()))
        {
            return;
        }

        render(matrices, mc.gameRenderer.getCamera());
    }

    private static void render(MatrixStack matrices, Camera camera)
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

        matrices.push();
        matrices.translate(0.5F, 0.5F, 0.5F);
        matrices.multiply(camera.getRotation());

        try (RenderPassState ignored = new RenderPassState())
        {
            Matrix4f matrix = matrices.peek().getPositionMatrix();
            BufferBuilder builder = Tessellator.getInstance().getBuffer();

            builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            BBSModClient.getTextures().bindTexture(texture);

            builder.vertex(matrix, -QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).texture(u0, v1).color(1F, 1F, 1F, 1F).next();
            builder.vertex(matrix, QUAD_HALF_SIZE, -QUAD_HALF_SIZE, 0F).texture(u1, v1).color(1F, 1F, 1F, 1F).next();
            builder.vertex(matrix, QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).texture(u1, v0).color(1F, 1F, 1F, 1F).next();
            builder.vertex(matrix, -QUAD_HALF_SIZE, QUAD_HALF_SIZE, 0F).texture(u0, v0).color(1F, 1F, 1F, 1F).next();

            BufferRenderer.drawWithGlobalProgram(builder.end());
        }
        finally
        {
            matrices.pop();
        }
    }

    private ModelBlockLockRenderer()
    {}
}
