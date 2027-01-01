package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.sodium.SodiumUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

/** Minecraft world and camera rendering adapters. */
public final class SceneRenderBackend
{
    public static float delta()
    {
        return Minecraft.getInstance().getFrameTime();
    }

    public static float delta(SceneContext context)
    {
        return context.delta();
    }

    public static void frustum(Camera camera, Matrix4f view, Matrix4f projection)
    {
        PoseStack stack = new PoseStack();

        stack.mulPoseMatrix(view);
        Minecraft.getInstance().levelRenderer.prepareCullFrustum(stack, camera.getPosition(), projection);
    }

    public static void fog(Camera camera, float delta)
    {
        Minecraft client = Minecraft.getInstance();

        FogRenderer.setupColor(camera, delta, client.level, client.options.renderDistance().get(), 0F);
        FogRenderer.levelFogColor();
    }

    public static void renderWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        float delta = delta();
        fog(camera, delta);
        Minecraft client = Minecraft.getInstance();
        PoseStack stack = new PoseStack();

        stack.mulPoseMatrix(view);
        view.normal(stack.last().normal());
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f(view).invert());
        client.levelRenderer.renderLevel(stack, delta, Util.getNanos(), false, camera, client.gameRenderer,
            client.gameRenderer.lightTexture(), projection);
    }

    /** Draws the world where things look the same from anywhere, so nothing can be left out by where the camera is. */
    public static void renderParallelWorld(Camera camera, Matrix4f view, Matrix4f projection)
    {
        Minecraft client = Minecraft.getInstance();
        boolean culling = client.smartCull;
        boolean faces = BBSRendering.isSodiumLoaded() && SodiumUtils.setBlockFaceCulling(false);

        client.smartCull = false;

        try
        {
            renderWorld(camera, view, projection);
        }
        finally
        {
            client.smartCull = culling;

            if (faces)
            {
                SodiumUtils.setBlockFaceCulling(true);
            }
        }
    }

    public static final class CameraState implements AutoCloseable
    {
        private final Matrix3f inverse = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());

        @Override
        public void close()
        {
            RenderSystem.setInverseViewRotationMatrix(this.inverse);
        }
    }

    public static void worldChanges(Runnable changed, Runnable unloaded)
    {
        ClientLevel[] last = new ClientLevel[1];

        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (client.level != last[0])
            {
                last[0] = client.level;
                changed.run();

                if (client.level == null)
                {
                    unloaded.run();
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() ->
        {
            last[0] = null;
            changed.run();
            unloaded.run();
        }));
    }

    public static Vec3 cameraPosition(Camera camera)
    {
        return camera.getPosition();
    }

    public static Vec3 previousPosition(Entity entity)
    {
        return new Vec3(entity.xo, entity.yo, entity.zo);
    }

    public static Screen currentScreen()
    {
        return Minecraft.getInstance().screen;
    }

    public static Matrix4f cameraView(Camera camera, float roll)
    {
        return new Matrix4f()
            .rotateZ((float) Math.toRadians(roll))
            .rotateX((float) Math.toRadians(camera.getXRot()))
            .rotateY((float) Math.toRadians(camera.getYRot() + 180F));
    }

    private SceneRenderBackend()
    {}
}
