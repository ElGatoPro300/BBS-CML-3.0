package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.InverseView;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.WorldRenderContextImpl;

import net.minecraft.client.Minecraft;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

/** What Fabric says of the world that is being drawn. */
public final class WorldContexts
{
    private WorldContexts()
    {}

    /** How the camera is turned. */
    public static Matrix4f view(WorldRenderContext context)
    {
        return context.positionMatrix();
    }

    /** The one of a layer of the chunks, which Fabric does not tell about. */
    public static WorldRenderContext ofLayer(Matrix4f view)
    {
        WorldRenderContextImpl context = new WorldRenderContextImpl();
        Minecraft client = Minecraft.getInstance();

        context.prepare(
            client.levelRenderer, client.getTimer(), false,
            client.gameRenderer.getMainCamera(), client.gameRenderer, client.gameRenderer.lightTexture(),
            RenderSystem.getProjectionMatrix(), view, client.renderBuffers().bufferSource(), client.getProfiler(), false, client.level
        );

        return context;
    }

    /** What is left to say of the camera before the mod draws in the world. */
    public static void begin(WorldRenderContext context)
    {
        if (context.matrixStack() == null && context instanceof WorldRenderContextImpl impl)
        {
            PoseStack matrices = new PoseStack();

            matrices.mulPose(context.positionMatrix());
            impl.setMatrixStack(matrices);
        }

        InverseView.set(new Matrix3f().rotation(context.camera().rotation()));
        /* The shadow pass of a shader pack looks from elsewhere */
        InverseView.setView(context.positionMatrix());
    }

    /** The world is drawn. */
    public static void end()
    {}
}
