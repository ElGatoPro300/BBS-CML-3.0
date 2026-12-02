import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneView;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.rule.GameRules;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.programs.IrisProgram;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Exercises completed secondary world images with the real pack pipeline. */
public final class SecondaryCameraClientCheck implements BBSAddonMod
{
    private static final String MODEL = "__secondary_camera_check";
    private static final Link WHITE = Link.bbs("__secondary_camera_check/white.png");
    private boolean started;
    private int frames;
    private int phase;
    private int mode;
    private SecondarySceneView view;
    private ModelInstance instance;
    private Object primaryPipeline;
    private boolean callback;
    private boolean requested;
    private long expectedFrames;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void checkQueueScope() throws Exception
    {
        SoftTransparency soft = BBSModClient.getSoftTransparency();
        List<SoftBatch.Entry<SoftDrawEntry>> original = soft.getQueue().hold();
        List<SoftBatch.Entry<SoftDrawEntry>> originalPost = soft.getPostComposite().hold();
        boolean world = BBSRendering.renderingWorld;
        try
        {
            BBSRendering.renderingWorld = false;
            SoftDrawSpec spec = new SoftDrawSpec(SoftSortKey.of(0D, 0D), false);
            soft.getQueue().submit(spec, () -> { throw new AssertionError("Primary draw leaked into secondary view"); });
            soft.getPostComposite().submit(spec, () -> { throw new AssertionError("Primary post draw leaked into secondary view"); });
            Constructor<?> constructor = Class.forName("mchorse.bbs_mod.ui.film.views.SceneWorldPass").getDeclaredConstructor();
            constructor.setAccessible(true);
            try (AutoCloseable pass = (AutoCloseable) constructor.newInstance())
            {
                require(BBSRendering.renderingWorld, "World scope not entered");
                require(soft.getQueue().isEmpty() && soft.getPostComposite().isEmpty(), "Primary queues not isolated");
                soft.getQueue().submit(spec, () -> {});
                soft.getPostComposite().submit(spec, () -> {});
            }
            require(!BBSRendering.renderingWorld, "World scope not restored after unfinished pass");
            require(soft.getQueue().hold().size() == 1 && soft.getPostComposite().hold().size() == 1, "Unfinished secondary draws escaped their view");
            System.out.println("PASS: secondary queue isolation and unfinished pass cleanup");
        }
        finally
        {
            soft.getQueue().beginFrame();
            soft.getPostComposite().beginFrame();
            soft.getQueue().restore(original);
            soft.getPostComposite().restore(originalPost);
            BBSRendering.renderingWorld = world;
        }
    }

    private static void checkShadow()
    {
        try
        {
            MinecraftClient client = MinecraftClient.getInstance();
            ActorEntity actor = new ActorEntity(BBSMod.ACTOR_ENTITY, client.world);
            ActorEntityRenderer renderer = (ActorEntityRenderer) client.getEntityRenderDispatcher().getRenderer(actor);
            ActorEntityRenderer.ActorEntityRenderState state = renderer.createRenderState();
            state.customShadowRadius = 1F;
            Method method = ActorEntityRenderer.class.getDeclaredMethod("getShadowRadius", ActorEntityRenderer.ActorEntityRenderState.class);
            method.setAccessible(true);
            float radius = (Float) method.invoke(renderer, state);
            require(radius == (BBSRendering.isIrisShadersEnabled() ? 0F : 1F), "Secondary vanilla blob shadow policy differs from primary");
        }
        catch (ReflectiveOperationException failure)
        {
            throw new AssertionError(failure);
        }
    }

    private void setup() throws Exception
    {
        try (TextureUploadState state = new TextureUploadState())
        {
            Texture texture = BBSModClient.getTextures().createTexture(WHITE);
            texture.bind();
            Pixels pixels = Pixels.fromSize(4, 4);
            for (int x = 0; x < 4; x++)
            {
                for (int y = 0; y < 4; y++)
                {
                    pixels.setColor(x, y, Color.white());
                }
            }
            pixels.rewindBuffer();
            texture.uploadTexture(pixels);
        }
        checkQueueScope();
        MolangParser parser = new MolangParser();
        String source = "{\"texture_size\":[16,16],\"parts\":[{\"name\":\"test\",\"shapes\":[{\"type\":\"plane\",\"from\":[-6,-6,0],\"to\":[6,6,0]}]}]}";
        this.instance = new ModelInstance(MODEL,
            MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8), parser, null).model(), new Animations(parser), WHITE);
        this.instance.culling = false;
        this.instance.setup();
        BBSModClient.getModels().models.put(MODEL, this.instance);
    }

    private void request(MinecraftClient client)
    {
        this.primaryPipeline = Iris.getPipelineManager().getPipelineNullable();
        this.callback = false;
        if (this.view == null)
        {
            this.view = SecondarySceneRenderer.get().openSecondaryView();
        }
        this.expectedFrames = this.view.getFrames() + 1L;
        this.requested = true;
        double x = client.player.getX();
        double y = client.player.getY() + 8D;
        double z = client.player.getZ();
        Position pose = new Position((float) x, (float) y, (float) z + 4F, 0F, 0F, 0F, 70F);
        ModelForm form = new ModelForm();
        form.model.set(MODEL);
        form.color.set(new Color().set(1F, 0.01F, 0.01F, this.mode == 1 ? 0.5F : 1F));
        form.noshadingOpacity.set(this.mode == 2);
        this.view.requestFrame(pose, 320, 180, 60, scene ->
        {
            if (!BBSRendering.isIrisShadowPass())
            {
                require(BBSRendering.isRenderingWorld(), "Secondary world flag missing");
                require(BBSRendering.isRenderingOffscreen() && !BBSRendering.isRenderingIsolatedContent(), "Secondary view confused with isolated form capture");
                if (BBSRendering.isIrisShadersEnabled())
                {
                    require(BBSRendering.getEntityTranslucentProgram() instanceof IrisProgram, "Secondary model bypasses Iris");
                    require(Iris.getPipelineManager().getPipelineNullable() != this.primaryPipeline, "Secondary camera reused primary pipeline");
                }
                BBSRendering.renderOffscreen(() ->
                {
                    require(BBSRendering.isRenderingIsolatedContent(), "Nested form capture lost isolation");
                    require(!(BBSRendering.getEntityTranslucentProgram() instanceof IrisProgram), "Nested form capture uses world shaders");
                });
                checkShadow();
                this.callback = true;
            }
            MatrixStack stack = scene.matrixStack();
            stack.push();
            try
            {
                stack.translate(x - scene.camera().getCameraPos().x, y - scene.camera().getCameraPos().y, z - scene.camera().getCameraPos().z);
                FormUtilsClient.render(form, new FormRenderingContext().set(FormRenderType.ENTITY, new StubEntity(), stack,
                    LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0F).camera(scene.camera()));
            }
            finally
            {
                stack.pop();
            }
        });
    }

    private void checkImage()
    {
        require(this.callback, "Secondary scene callback did not run");
        require(Iris.getPipelineManager().getPipelineNullable() == this.primaryPipeline, "Primary pipeline was not restored");
        SimpleFramebuffer image = this.view.getLastImage();
        require(image != null, "Secondary image unavailable");
        int count = 0;
        try (RenderPassState state = new RenderPassState(true))
        {
            Framebuffer.bindMinecraft(image);
            GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            ByteBuffer pixels = BufferUtils.createByteBuffer(320 * 180 * 4);
            try (PixelReadScope read = new PixelReadScope())
            {
                GL11.glReadPixels(0, 0, 320, 180, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            for (int y = 55; y < 125; y++)
            {
                for (int x = 120; x < 200; x++)
                {
                    int i = (y * 320 + x) * 4;
                    int r = Byte.toUnsignedInt(pixels.get(i));
                    int g = Byte.toUnsignedInt(pixels.get(i + 1));
                    int b = Byte.toUnsignedInt(pixels.get(i + 2));
                    if (r > 32 && r > g * 2 && r > b * 2)
                    {
                        count++;
                    }
                }
            }
        }
        System.out.println("SECONDARY mode=" + this.mode + " shaders=" + BBSRendering.isIrisShadersEnabled() + " redPixels=" + count);
        require(count > 20, "Model missing from completed secondary image");
        this.view.suspend();
        this.requested = false;
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.getOverlay() == null)
            {
                require(client.runDirectory.getName().equals("secondary-camera-run"), "Use disposable secondary-camera-run directory");
                this.started = true;
                client.createIntegratedServerLoader().createAndStart("secondary-" + System.currentTimeMillis(),
                    new LevelInfo("Secondary camera", GameMode.CREATIVE, false, Difficulty.PEACEFUL, true,
                        new GameRules(FeatureFlags.DEFAULT_ENABLED_FEATURES), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(1L, false, false), WorldPresets::createDemoOptions, client.currentScreen);
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
                this.frames = 0;
                this.mode = 0;
            }
            else if (this.phase == 3)
            {
                client.scheduleStop();
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(context ->
        {
            if (SecondarySceneRenderer.get().isRendering() || this.phase == 1 || this.phase == 3 || ++this.frames < 90)
            {
                return;
            }
            try
            {
                if (this.instance == null)
                {
                    this.setup();
                }
                if (!this.requested)
                {
                    this.request(MinecraftClient.getInstance());
                }
                else
                {
                    require(this.view.getStatus() != SecondarySceneView.Status.FAILED, "Secondary view failed");
                    if (this.view.getFrames() < this.expectedFrames)
                    {
                        require(this.frames < 300, "Secondary frame timed out");
                        return;
                    }
                    this.checkImage();
                    if (++this.mode == 3)
                    {
                        this.view.close();
                        this.view = null;
                        System.out.println("PASS: secondary models, alpha, unshaded forms and primary pipeline restoration; shaders=" + BBSRendering.isIrisShadersEnabled());
                        this.phase = this.phase == 0 ? 1 : 3;
                    }
                }
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                if (this.view != null)
                {
                    this.view.close();
                }
                this.phase = 3;
            }
        });
    }
}
