package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.panorama.PanoramaLayout;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import net.minecraft.client.Camera;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the world in six directions around the camera and puts them in one sheet, for a 360° video. While it is open it takes the place of the picture of the camera, which only shows the
 * view of the front.
 */
public final class PanoramaCapture implements AutoCloseable
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS 360 video");

    /** Frames that are drawn before the first one of the video: a shader pack needs some to get used to the light. */
    private static final int WARMUP_FRAMES = 30;

    private final Map<PanoramaLayout.Side, SecondarySceneView> views = new EnumMap<>(PanoramaLayout.Side.class);
    private final Position pose = new Position();
    private PanoramaLayout layout;
    private TextureTarget sheet;
    private RenderTarget front;
    private UIFilmPanel panel;
    private PreparedFilmScene prepared;
    private int frames;
    private boolean rendering;
    private boolean filmFrame;
    private boolean failed;

    /** Does nothing when it is already open. */
    public void open(int width)
    {
        if (this.layout != null)
        {
            return;
        }

        this.layout = new PanoramaLayout(width);
        this.sheet = RenderBackend.framebuffer(this.layout.sheetWidth(), this.layout.sheetHeight());
        this.frames = 0;
        this.failed = false;

        for (PanoramaLayout.Side side : PanoramaLayout.Side.values())
        {
            this.views.put(side, SecondarySceneRenderer.get().openSecondaryView());
        }
    }

    public boolean isOpen()
    {
        return this.layout != null;
    }

    /** Whether the world is being drawn for it now. */
    public boolean isRendering()
    {
        return this.rendering;
    }

    /** Whether the film is already in the frame that is going to be drawn, for it not to be put twice. */
    public boolean takeFilmFrame()
    {
        boolean taken = this.filmFrame;

        this.filmFrame = false;

        return taken;
    }

    public boolean hasFailed()
    {
        return this.failed;
    }

    /** Whether the video can start; also when it failed, so that it is told. */
    public boolean isReady()
    {
        return this.failed || this.frames >= WARMUP_FRAMES;
    }

    public PanoramaLayout getLayout()
    {
        return this.layout;
    }

    public int getTexture()
    {
        return RenderBackend.colorTexture(this.sheet);
    }

    /** The sheet is always level: it only turns to the sides with the camera, or the horizon of who looks at the video would be tilted. */
    public void render(Camera camera)
    {
        if (this.failed)
        {
            return;
        }

        this.rendering = true;

        try
        {
            /* The world is not being drawn yet: what is done at its start is needed now, or the sheet would be a frame late */
            ModifierFrameClock.advance();
            BBSRendering.startFilmFrame();
            this.filmFrame = true;

            for (Map.Entry<PanoramaLayout.Side, SecondarySceneView> entry : this.views.entrySet())
            {
                PanoramaLayout.Side side = entry.getKey();

                this.pose.point.set(camera.position().x, camera.position().y, camera.position().z);
                /* BBS stores yaw with a 180-degree offset from Minecraft's camera. */
                this.pose.angle.set(camera.yRot() + 180F + side.yaw, side.pitch, 0F, this.layout.fov());

                SecondarySceneRenderer.get().renderNow(entry.getValue(), this.pose, this.layout.drawnSide(), this.layout.drawnSide(), this::renderScene, () -> this.finish(side, entry.getValue()));
            }

            this.frames += 1;
        }
        catch (RuntimeException failure)
        {
            this.failed = true;
            LOGGER.error("The 360° picture couldn't be drawn", failure);
        }
        finally
        {
            this.rendering = false;
            RenderBackend.bindFramebuffer(RenderBackend.mainFramebuffer());
        }
    }

    private void renderScene(SceneContext context)
    {
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            if (this.panel != panel)
            {
                this.panel = panel;
                this.prepared = new PreparedFilmScene(panel);
            }

            this.prepared.render(context);
        }

        BBSModClient.getFilms().render((LevelRenderContext) context.nativeContext());
    }

    /** The world of a side is drawn, and it is still the one being drawn to. */
    private void finish(PanoramaLayout.Side side, SecondarySceneView view)
    {
        if (side == PanoramaLayout.Side.FRONT)
        {
            /* Before its colors: the ones of the film are put over the whole preview later */
            this.keepFront(view.framebuffer);
        }

        RenderBackend.bindFramebuffer(view.framebuffer);
        BBSRendering.renderColorEffects();

        int size = this.layout.side;
        int x = side.column() * size;
        int y = (PanoramaLayout.ROWS - 1 - side.row()) * size;
        int margin = this.layout.margin;

        blit(view.framebuffer, margin, margin, margin + size, margin + size, this.sheet, x, y, x + size, y + size, GL11.GL_NEAREST);
    }

    private void keepFront(RenderTarget view)
    {
        if (this.front == null)
        {
            this.front = RenderBackend.framebuffer(view.width, view.height);
        }

        blit(view, 0, 0, view.width, view.height, this.front, 0, 0, view.width, view.height, GL11.GL_NEAREST);
    }

    /** Puts the view of the front in the picture of the game. */
    public void show()
    {
        if (this.front == null)
        {
            return;
        }

        RenderTarget front = this.front;
        RenderTarget main = RenderBackend.mainFramebuffer();
        float ratio = (float) main.width / main.height;
        int width = Math.round(ratio > 1F ? front.width : front.width * ratio);
        int height = Math.round(ratio > 1F ? front.height / ratio : front.height);
        int x = (front.width - width) / 2;
        int y = (front.height - height) / 2;

        blit(front, x, y, x + width, y + height, main, 0, 0, main.width, main.height, GL11.GL_LINEAR);
    }

    private static void blit(RenderTarget from, int x1, int y1, int x2, int y2, RenderTarget to, int toX1, int toY1, int toX2, int toY2, int filter)
    {
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);

        RenderBackend.disableScissor();
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, Framebuffer.getMinecraftId(from));
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, Framebuffer.getMinecraftId(to));
        GL30.glBlitFramebuffer(x1, y1, x2, y2, toX1, toY1, toX2, toY2, GL11.GL_COLOR_BUFFER_BIT, filter);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
    }

    @Override
    public void close()
    {
        this.views.values().forEach(SecondarySceneView::close);
        this.views.clear();

        if (this.sheet != null)
        {
            this.sheet.destroyBuffers();
            this.sheet = null;
        }

        if (this.front != null)
        {
            this.front.destroyBuffers();
            this.front = null;
        }

        this.layout = null;
        this.panel = null;
        this.prepared = null;
    }
}
