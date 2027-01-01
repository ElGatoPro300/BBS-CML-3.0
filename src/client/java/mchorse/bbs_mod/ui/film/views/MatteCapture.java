package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.ModelGlowRenderer;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.effects.MattePasses;
import mchorse.bbs_mod.ui.film.effects.PostProcessShaderHelper;
import mchorse.bbs_mod.ui.film.effects.UIEffectsRenderer;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;

import org.joml.Matrix4f;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws the film several times in a frame to know how much each pixel lets through, for a video with no background.
 *
 * <p>The transparency comes from the film over black and over white, always without a shader pack: a pack changes the color of what is behind with its light, its fog and its exposure. With a
 * pack, the color comes from two more pictures drawn with it, one of them without the film, which is taken away from the other.
 */
public final class MatteCapture implements AutoCloseable
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS transparent video");

    /** Frames that are drawn before the first one of the video: a shader pack needs some to get used to the light. */
    private static final int WARMUP_FRAMES = 30;
    private static final int WARMUP_FRAMES_PLAIN = 2;
    /** As far as the game draws with the shortest distances. */
    private static final float PACK_BILLBOARD = 256F;
    private static final float CHECKER = 16F;

    private enum Picture
    {
        BLACK, WHITE, COLOR, EMPTY;

        boolean isPlain()
        {
            return this == BLACK || this == WHITE;
        }
    }

    private final Map<Picture, SecondarySceneView> views = new EnumMap<>(Picture.class);
    private final Map<Picture, Texture> pictures = new EnumMap<>(Picture.class);
    private final MattePasses passes = new MattePasses();
    private Texture straight;
    private Texture graded;
    private Texture overBlack;
    private Texture overWhite;
    private Texture result;

    private MatteBackdrop backdrop;
    private UIFilmPanel panel;
    private PreparedFilmScene prepared;
    private boolean open;
    private MatteWorld world;
    private boolean premultiplied;
    private boolean pack;
    private boolean failed;
    private int frames;

    /**
     * Does nothing when it is already open.
     *
     * @param world         what stays of the world
     * @param premultiplied whether the color of the result is already multiplied by its alpha
     */
    public void open(MatteWorld world, boolean premultiplied)
    {
        if (this.open)
        {
            return;
        }

        this.open = true;
        this.world = world;
        this.premultiplied = premultiplied;
        this.failed = false;
        this.frames = 0;

        for (Picture picture : Picture.values())
        {
            SecondarySceneView view = SecondarySceneRenderer.get().openSecondaryView();

            view.plain = picture.isPlain();
            this.views.put(picture, view);
        }
    }

    public boolean isOpen()
    {
        return this.open;
    }

    public boolean hasFailed()
    {
        return this.failed;
    }

    /** Whether the video can start; also when it failed, so that it is told. */
    public boolean isReady()
    {
        return this.failed || this.frames >= (this.pack ? WARMUP_FRAMES : WARMUP_FRAMES_PLAIN);
    }

    /** What is behind the picture that is being drawn now, or {@code null}. */
    public MatteBackdrop getBackdrop()
    {
        return this.backdrop;
    }

    /** Whether the picture that is being drawn now is only to know the transparency. */
    public boolean isPlain()
    {
        return this.backdrop != null && this.backdrop.billboard() <= 0F;
    }

    /** The picture of the last frame. It is only there once {@link #isReady()}. */
    public Texture getTexture()
    {
        return this.result;
    }

    /** Draws the pictures of this frame, in place of the one of the camera. */
    public void render(Camera camera, Matrix4f view, Matrix4f projection)
    {
        if (this.failed)
        {
            return;
        }

        this.pack = BBSRendering.isIrisShadersEnabled();

        try
        {
            this.draw(Picture.BLACK, camera, view, projection);
            this.draw(Picture.WHITE, camera, view, projection);

            if (this.pack)
            {
                this.draw(Picture.COLOR, camera, view, projection);
                this.draw(Picture.EMPTY, camera, view, projection);
            }
        }
        catch (RuntimeException failure)
        {
            this.fail(failure);
        }
        finally
        {
            this.backdrop = null;
            RenderBackend.bindFramebuffer(RenderBackend.mainFramebuffer());
        }
    }

    private void draw(Picture picture, Camera camera, Matrix4f view, Matrix4f projection)
    {
        Framebuffer main = RenderBackend.mainFramebuffer();
        SecondarySceneView scene = this.views.get(picture);

        this.backdrop = new MatteBackdrop(picture == Picture.WHITE ? Colors.WHITE : Colors.A100, this.world, picture.isPlain() ? 0F : PACK_BILLBOARD);
        scene.lens = new SceneViewLens(view, projection);
        scene.pose.point.set(camera.getCameraPos().x, camera.getCameraPos().y, camera.getCameraPos().z);
        /* BBS stores yaw with a 180-degree offset from Minecraft's camera. The roll and the field of view are in the lens */
        scene.pose.angle.set(camera.getYaw() + 180F, camera.getPitch(), 0F, 70F);

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderBegin();
        ModelGlowRenderer.get().beginWorld();
        ModelOutlineRenderer.get().beginWorld();
        SecondarySceneRenderer.get().renderNow(scene, scene.pose, main.textureWidth, main.textureHeight,
            picture == Picture.EMPTY ? (context) -> {} : this::renderScene, () -> this.finish(picture, scene.framebuffer));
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

        BBSModClient.getFilms().render((WorldRenderContext) context.nativeContext());
    }

    /** The world of a picture is drawn, and it is still the one being drawn to. What moves the picture goes in all of them; what only adds light, in the ones that give the color. */
    private void finish(Picture picture, Framebuffer target)
    {
        UIEffectsRenderer effects = BBSRendering.getEffectsRenderer();
        ClipContext context = BBSRendering.getActiveEffectsContext();

        effects.captureSceneDepth(context);

        try (RenderPassState state = new RenderPassState())
        {
            RenderBackend.bindFramebuffer(target);
            ModelGlowRenderer.get().finishWorld();
            ModelOutlineRenderer.get().finishWorld();
        }

        BBSModClient.getSoftTransparency().getScheduler().onWorldRenderEnd();
        RenderBackend.bindFramebuffer(target);
        effects.renderMovingEffects(context);
        this.keep(picture, target);

        if (picture == Picture.BLACK && !this.pack)
        {
            effects.renderLightEffects(context);
            this.keep(Picture.COLOR, target);
        }
        else if (!picture.isPlain())
        {
            effects.renderLightEffects(context);
            this.keep(picture, target);
        }

        effects.forgetSceneDepth();
    }

    private void keep(Picture picture, Framebuffer from)
    {
        this.pictures.put(picture, PostProcessShaderHelper.captureFramebuffer(from, this.pictures.get(picture)));
    }

    /**
     * Puts the pictures of this frame together. What the film draws over the screen is drawn over black and over white too, so any of it gets its own transparency.
     *
     * @param overlays draws the subtitles, the pictures and the HUD of the film
     */
    public void compose(Runnable overlays)
    {
        Framebuffer main = RenderBackend.mainFramebuffer();

        if (this.failed || this.pictures.get(Picture.BLACK) == null)
        {
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            RenderBackend.bindFramebuffer(main);

            UIEffectsRenderer effects = BBSRendering.getEffectsRenderer();
            ClipContext context = BBSRendering.getActiveEffectsContext();
            Texture empty = this.pack ? this.pictures.get(Picture.EMPTY) : null;

            if (!this.passes.extract(this.pictures.get(Picture.BLACK), this.pictures.get(Picture.WHITE), this.pictures.get(Picture.COLOR), empty, false))
            {
                throw new IllegalStateException("The program of the transparency couldn't be compiled");
            }

            this.straight = PostProcessShaderHelper.captureFramebuffer(main, this.straight);
            /* The colors are not proportional: they go over the color alone, and not over what is mixed with black */
            effects.renderAllColors(context);
            this.graded = PostProcessShaderHelper.captureFramebuffer(main, this.graded);

            this.overBlack = this.cover(main, 0F, this.overBlack, effects, context, overlays);
            this.overWhite = this.cover(main, 1F, this.overWhite, effects, context, overlays);
            this.passes.extract(this.overBlack, this.overWhite, this.overBlack, null, this.premultiplied);
            this.result = PostProcessShaderHelper.captureFramebuffer(main, this.result);
            this.passes.overChecker(this.result, CHECKER, this.premultiplied);
            this.frames += 1;
        }
        catch (RuntimeException failure)
        {
            this.fail(failure);
        }
    }

    private Texture cover(Framebuffer main, float background, Texture target, UIEffectsRenderer effects, ClipContext context, Runnable overlays)
    {
        this.passes.overFlat(this.graded, this.straight, background);
        effects.renderCoveringEffects(context);
        overlays.run();

        return PostProcessShaderHelper.captureFramebuffer(main, target);
    }

    private void fail(RuntimeException failure)
    {
        this.failed = true;
        LOGGER.error("The transparent picture couldn't be drawn", failure);
    }

    @Override
    public void close()
    {
        this.views.values().forEach(SecondarySceneView::close);
        this.views.clear();
        this.pictures.values().forEach(Texture::delete);
        this.pictures.clear();

        for (Texture texture : new Texture[] {this.straight, this.graded, this.overBlack, this.overWhite, this.result})
        {
            if (texture != null)
            {
                texture.delete();
            }
        }

        this.straight = this.graded = this.overBlack = this.overWhite = this.result = null;
        this.passes.close();
        this.panel = null;
        this.prepared = null;
        this.open = false;
    }
}
