import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.client.hud.HudSurfaceRenderer;
import mchorse.bbs_mod.client.hud.PovPointerRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenClip;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Vector4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** GPU crop/color/extent and real film inheritance through native GUI/menu surfaces. */
public final class PovWorldClientCheckPointer
{
    private static final Link TEXTURE = Link.bbs("pov_pointer_test_texture");
    private Replay replay;

    private static void createTexture()
    {
        int alignment = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);
        int rows = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipX = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int skipY = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        try (RenderPassState state = new RenderPassState())
        {
            Texture texture = BBSModClient.getTextures().createTexture(TEXTURE);
            texture.setFilter(GL11.GL_NEAREST);
            ByteBuffer buffer = MemoryUtil.memAlloc(4 * 4 * 4);
            for (int y = 0; y < 4; y++)
            {
                for (int x = 0; x < 4; x++)
                {
                    buffer.put((byte) (x < 2 ? 255 : 0)).put((byte) (x >= 2 ? 255 : 0)).put((byte) (y >= 2 ? 255 : 0)).put((byte) 255);
                }
            }
            buffer.flip();
            Pixels pixels = new Pixels(buffer, 4, 4);
            try
            {
                texture.uploadTexture(pixels);
            }
            finally
            {
                pixels.delete();
            }
        }
        finally
        {
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, alignment);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, rows);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipX);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipY);
        }
    }

    private static int pixel(Link link, int x, int y) throws Exception
    {
        Texture texture = BBSModClient.getFramebuffers().framebuffers.get(link).getMainTexture();
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try (NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            image.mirrorVertically();
            return image.getColor(Math.min(texture.width - 1, x * 2), Math.min(texture.height - 1, y * 2));
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        }
    }

    public void prepare(Replay replay) throws Exception
    {
        this.replay = replay;
        createTexture();
        replay.pov.hud.cursorTexture.insert(0F, TEXTURE);
        replay.pov.hud.cursorCrop.insert(0F, new Vector4f(2F, 0F, 0F, 2F));
        replay.pov.hud.cursorScale.insert(0F, 4F);
        for (PovScreenClip clip : replay.pov.actions.getClips(PovScreenClip.class))
        {
            if (clip instanceof PovGuiClip || clip instanceof PovMenuClip)
            {
                clip.cursorVisible.removeAll();
                clip.cursorVisible.insert(0F, true);
                clip.cursorX.removeAll();
                clip.cursorY.removeAll();
                clip.cursorX.insert(0F, 0.15D);
                clip.cursorY.insert(0F, 0.15D);
            }
        }
        MinecraftClient client = MinecraftClient.getInstance();
        UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
        HudLayout layout = new HudLayout("pointer", 16, 16);
        layout.evaluate(0F, 1F);
        Link surface = Link.bbs("pov_pointer_test_surface");
        HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, surface, layout,
            context -> PovPointerRenderer.draw(context, replay.pov.hud, 0F, 4, 4));
        PovWorldClientCheck.require(pixel(surface, 6, 6) == 0xFF00FF00 && (pixel(surface, 2, 2) >>> 24) == 0,
            "Native pointer texture crop/scale did not paint the selected quadrant and bounds");
        System.out.println("PASS: actual native GPU pointer crop color, scale and transparent exterior");
        verifyDefaultPointer();
    }

    private static void verifyDefaultPointer() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        UIRenderingContext rendering = new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers()));
        HudLayout arrow = new HudLayout("default_pointer", 24, 24);
        arrow.evaluate(0F, 1F);
        Link arrowSurface = Link.bbs("pov_default_pointer_test_surface");
        HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, arrowSurface, arrow,
            context -> PovPointerRenderer.draw(context, null, 0F, 3, 3));
        PovWorldClientCheck.require(pixel(arrowSurface, 3, 3) == 0xFF000000
            && pixel(arrowSurface, 14, 13) == 0xFF000000 && pixel(arrowSurface, 5, 7) == 0xFFFFFFFF
            && pixel(arrowSurface, 3, 18) == 0xFF000000 && (pixel(arrowSurface, 18, 18) >>> 24) == 0
            && (pixel(arrowSurface, 19, 4) >>> 24) == 0,
            "Default pointer did not render the complete BBS atlas region and transparent bounds");
        System.out.println("PASS: actual native GPU default pointer uses the complete BBS cursor icon");
    }

    public void steps(int tick) throws Exception
    {
        if (tick == 182)
        {
            verifyDefaultPointer();
        }
        boolean gui = tick == 116 || tick == 194;
        boolean menu = tick == 105 || tick == 182;
        if (!gui && !menu)
        {
            return;
        }
        PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
        PovScreenClip clip = gui ? this.replay.pov.actions.getClips(PovGuiClip.class).get(tick == 194 ? 1 : 0)
            : this.replay.pov.actions.getClips(PovMenuClip.class).stream().filter(value -> value.type.get().equals("game_menu")).findFirst().orElseThrow();
        float local = clip.sourceTick(frame.tick());
        int x = (int) (clip.cursorX.interpolate(local) * clip.canvasWidth.get()) + 2;
        int y = (int) (clip.cursorY.interpolate(local) * clip.canvasHeight.get()) + 2;
        PovWorldClientCheck.require(pixel(Link.bbs(gui ? "pov_gui_surface" : "pov_menu_surface"), x, y) == 0xFF00FF00,
            "Actual film GUI/menu did not inherit the replay's typed custom pointer");
        System.out.println("PASS: actual film custom pointer inheritance; GUI=" + gui + ", shaders=" + (tick > 120));
    }
}
