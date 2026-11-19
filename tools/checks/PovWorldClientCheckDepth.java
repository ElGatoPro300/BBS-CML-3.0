import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.depth.PovHandDepth;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/** Real depth/color occlusion, viewport capture, multi-pass preservation and inactive cleanup. */
public final class PovWorldClientCheckDepth
{
    private static final float[] WORLD = {0.4F, 1F, 0.9F, 0.3F, 1F};
    private static final float[] REPLAYS = {0.4F, 0.4F, 0.9F, 0.2F, 1F};
    private static final float[] LATER = {0.2F, 0.3F, 0.8F, 0.1F, 0.3F};

    public void steps(int tick) throws Exception
    {
        if (tick != 98 && tick != 174) return;
        PovHandDepth actual = PovHandDepth.of(MinecraftClient.getInstance().gameRenderer);
        Field ready = PovHandDepth.class.getDeclaredField("handsReady");
        ready.setAccessible(true);
        PovWorldClientCheck.require(actual.isActive() && ready.getBoolean(actual),
            "Actual vanilla/Iris film hand hooks did not run a complete selective-depth scope");
        try (RenderPassState state = new RenderPassState(); PovHandDepth depth = new PovHandDepth())
        {
            SimpleFramebuffer framebuffer = new SimpleFramebuffer(9, 4, true, false);
            Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorter sorter = RenderSystem.getVertexSorting();
            RenderSystem.getModelViewStack().pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorter.BY_Z);
            try
            {
                for (boolean iris : new boolean[] {false, true})
                {
                    for (boolean later : new boolean[] {false, true})
                    {
                        for (int mode = 0; mode < 4; mode++) verifyMode(framebuffer, depth, mode, iris, later);
                    }
                    verifyAccumulated(framebuffer, depth, iris);
                }
                verifyStaleAndCleanup(framebuffer, depth);
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorter);
                framebuffer.delete();
            }
        }
        PovWorldClientCheck.require(GL11.glGetError() == GL11.GL_NO_ERROR, "Native selective hand depth generated an OpenGL error");
        System.out.println("PASS: real GPU selective world/replay hand occlusion, compressed multi-pass hands, viewport/resize/inactive restoration; shaders=" + (tick == 174));
    }

    private static PovPlaybackFrame frame(int mode)
    {
        Replay replay = new Replay("depth-fixture");
        replay.pov.hand.worldInteraction.insert(0F, (mode & 1) != 0);
        replay.pov.hand.replayInteraction.insert(0F, (mode & 2) != 0);
        return new PovPlaybackFrame(null, replay, null, 0F, null);
    }

    private static void target(SimpleFramebuffer framebuffer)
    {
        framebuffer.beginWrite(true);
        RenderSystem.disableScissor();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        GL11.glClearColor(0F, 0F, 1F, 1F);
        GL11.glClearDepth(1D);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        RenderSystem.viewport(2, 1, 5, 2);
    }

    private static void writeDepth(float[] values)
    {
        RenderSystem.depthMask(true);
        for (int x = 0; x < values.length; x++)
        {
            RenderSystem.enableScissor(2 + x, 1, 1, 2);
            GL11.glClearDepth(values[x]);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        }
        RenderSystem.disableScissor();
        GL11.glClearDepth(1D);
    }

    private static void capture(SimpleFramebuffer framebuffer, PovHandDepth depth, PovPlaybackFrame frame)
    {
        depth.beginWorld(frame);
        target(framebuffer);
        writeDepth(WORLD);
        depth.captureWorld();
        writeDepth(REPLAYS);
        depth.captureReplays();
    }

    private static void hand(float value, int color)
    {
        BBSRendering.renderOffscreen(() ->
        {
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            float z = value * 2F - 1F;
            builder.vertex(-1F, -1F, z).color(color);
            builder.vertex(3F, -1F, z).color(color);
            builder.vertex(-1F, 3F, z).color(color);
            BufferRenderer.drawWithGlobalProgram(builder.end());
        });
    }

    private static int red(int x)
    {
        ByteBuffer pixel = BufferUtils.createByteBuffer(4);
        GL11.glReadPixels(2 + x, 1, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
        return pixel.get(0) & 255;
    }

    private static float depth(int x)
    {
        FloatBuffer pixel = BufferUtils.createFloatBuffer(1);
        GL11.glReadPixels(2 + x, 1, 1, 1, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, pixel);
        return pixel.get(0);
    }

    private static void verifyMode(SimpleFramebuffer framebuffer, PovHandDepth depth, int mode, boolean iris, boolean later)
    {
        PovPlaybackFrame frame = frame(mode);
        capture(framebuffer, depth, frame);
        if (later)
        {
            writeDepth(LATER);
            depth.captureScene();
        }
        if (!iris) writeDepth(new float[] {1F, 1F, 1F, 1F, 1F});
        float handDepth = iris ? 0.5125F : 0.6F;
        try (PovHandDepth.Scope scope = depth.beginHands(frame, iris))
        {
            if (mode == 0)
            {
                PovWorldClientCheck.require(scope == null && !depth.isActive(), "Default hand rendering unexpectedly allocated or installed an interaction pass");
                return;
            }
            PovWorldClientCheck.require(scope != null, "Selective depth scope was not created for valid frame captures");
            hand(handDepth, 0xFFFF0000);
        }
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer.fbo);
        for (int x = 0; x < WORLD.length; x++)
        {
            boolean worldBlocks = (mode & 1) != 0 && Math.min(WORLD[x], later ? LATER[x] : 1F) < 0.6F;
            boolean replayBlocks = (mode & 2) != 0 && REPLAYS[x] < WORLD[x] - 0.00001F && REPLAYS[x] < 0.6F;
            boolean visible = !worldBlocks && !replayBlocks;
            PovWorldClientCheck.require((red(x) > 200) == visible, "Wrong actual hand occlusion at pixel " + x + ", mode=" + mode + ", iris=" + iris);
            float scene = later ? LATER[x] : REPLAYS[x];
            float expected = visible ? iris ? handDepth : Math.min(scene, handDepth) : scene;
            PovWorldClientCheck.require(Math.abs(depth(x) - expected) < 0.00001F, "Hand scope did not restore untouched scene depth or preserve visible hands");
        }
    }

    private static void verifyAccumulated(SimpleFramebuffer framebuffer, PovHandDepth depth, boolean iris)
    {
        PovPlaybackFrame frame = frame(1);
        capture(framebuffer, depth, frame);
        float near = iris ? 0.475F : 0.3F;
        float far = iris ? 0.5125F : 0.6F;
        try (PovHandDepth.Scope scope = depth.beginHands(frame, iris))
        {
            hand(near, 0xFFFF0000);
        }
        try (PovHandDepth.Scope scope = depth.beginHands(frame, iris))
        {
            hand(far, 0xFF00FF00);
        }
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer.fbo);
        PovWorldClientCheck.require(red(1) > 200 && red(2) > 200, "A later hand pass erased earlier solid-hand occlusion");
        boolean caught = false;
        try (PovHandDepth.Scope scope = depth.beginHands(frame, iris))
        {
            throw new IllegalStateException("expected-render-failure");
        }
        catch (IllegalStateException expected)
        {
            caught = true;
        }
        PovWorldClientCheck.require(caught && red(1) > 200, "Hand scope failed to restore a pass that threw");
    }

    private static void verifyStaleAndCleanup(SimpleFramebuffer framebuffer, PovHandDepth depth) throws Exception
    {
        PovPlaybackFrame frame = frame(1);
        capture(framebuffer, depth, frame);
        RenderSystem.viewport(0, 0, 9, 4);
        PovWorldClientCheck.require(depth.beginHands(frame, false) == null, "Hand depth reused captures from a differently sized viewport");
        depth.beginWorld(frame);
        PovWorldClientCheck.require(depth.beginHands(frame, false) == null, "A new world frame reused stale scene captures");
        Field world = PovHandDepth.class.getDeclaredField("world");
        world.setAccessible(true);
        Object target = world.get(depth);
        Field storage = target.getClass().getDeclaredField("buffer");
        storage.setAccessible(true);
        Framebuffer owned = (Framebuffer) storage.get(target);
        int framebufferId = owned.id;
        int textureId = owned.getMainTexture().id;
        depth.beginWorld(null);
        PovWorldClientCheck.require(!depth.isActive() && !GL30.glIsFramebuffer(framebufferId) && !GL11.glIsTexture(textureId),
            "Leaving native POV retained live GPU depth resources");
    }
}
