package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.impl.client.rendering.WorldRenderContextImpl;

import net.minecraft.client.Minecraft;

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
        return context.matrixStack().last().pose();
    }

    /** The one of a layer of the chunks, which Fabric does not tell about. */
    public static WorldRenderContext ofLayer(PoseStack stack)
    {
        WorldRenderContextImpl context = new WorldRenderContextImpl();
        Minecraft client = Minecraft.getInstance();

        context.prepare(
            client.levelRenderer, stack, client.getFrameTime(), client.getFrameTimeNs(), false,
            client.gameRenderer.getMainCamera(), client.gameRenderer, client.gameRenderer.lightTexture(),
            RenderSystem.getProjectionMatrix(), client.renderBuffers().bufferSource(), null, false, client.level
        );

        return context;
    }

    /** What is left to say of the camera before the mod draws in the world. */
    public static void begin(WorldRenderContext context)
    {}

    /** The world is drawn: what is lit from here on is not turned with its camera. */
    public static void end()
    {
        BBSRendering.camera.identity();
    }
}
