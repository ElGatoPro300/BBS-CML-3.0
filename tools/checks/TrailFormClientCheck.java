import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.TrailForm;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.TrailFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.InverseView;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;

/** Real trail sampling and native/Iris vertex-color checks in a disposable client. */
public final class TrailFormClientCheck implements BBSAddonMod
{
    private static final Link WHITE = Link.bbs("__trail_check/white.png");
    private boolean started;
    private int frames;
    private int phase;

    private static final class Probe extends TrailFormRenderer
    {
        private Probe(TrailForm form)
        {
            super(form);
        }

        private void sample(FormRenderingContext context)
        {
            this.render3D(context);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static Object field(String name, Object owner) throws Exception
    {
        Field field = TrailFormRenderer.class.getDeclaredField(name);
        field.setAccessible(true);

        return field.get(owner);
    }

    private static void checkSampling() throws Exception
    {
        TrailForm form = new TrailForm();
        form.length.set(0F);
        Probe renderer = new Probe(form);
        Vector3d target = new Vector3d(5D, 8D, 12D);
        Matrix3f savedInverse = new Matrix3f(InverseView.get());

        RenderSystem.getModelViewStack().pushMatrix();
        try
        {
            for (int i = 0; i < 8; i++)
            {
                Matrix4f view = new Matrix4f().rotateX(i * 0.17F).rotateY(i * 0.31F);
                RenderSystem.getModelViewStack().set(view);
                /* Deliberately leave the shared matrix as an unrelated UI preview would. */
                InverseView.set(new Matrix3f().rotationZ(0.8F));
                FormRenderingContext context = new FormRenderingContext().set(FormRenderType.MODEL_BLOCK,
                    new StubEntity(), new PoseStack(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, 0F);
                context.camera.position.set(i * 0.7D, 3D - i * 0.2D, -4D);
                context.camera.view.set(view).invert();
                context.stack.translate(target.x - context.camera.position.x,
                    target.y - context.camera.position.y, target.z - context.camera.position.z);
                form.billboard.set(i % 2 == 0);
                renderer.sample(context);
                Map<?, ?> records = (Map<?, ?>) field("record", renderer);
                ArrayDeque<?> points = (ArrayDeque<?>) records.get(FormRenderType.MODEL_BLOCK);
                TrailFormRenderer.Trail point = (TrailFormRenderer.Trail) points.getLast();
                require(point.top.distance(new Vector3d(target).add(0D, 1D, 0D)) < 0.0001D,
                    "Camera movement changed the stored trail top: " + point.top);
                require(point.bottom.distance(new Vector3d(target).add(0D, -1D, 0D)) < 0.0001D,
                    "Camera movement changed the stored trail bottom: " + point.bottom);
                renderer.tick(context.entity);
            }
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
            InverseView.set(savedInverse);
        }
        System.out.println("PASS: trail samples stay in world space while the camera moves and the UI inverse view is stale");
    }

    private static void whiteTexture()
    {
        Texture texture = BBSModClient.getTextures().createTexture(WHITE);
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

    private static int[] pixel(RenderPipeline shader, float red, float green, float alpha)
    {
        ModelVAO mesh = new ModelVAO(new ModelVAOData(
            new float[] {-0.9F, -0.9F, 0F, 0.9F, -0.9F, 0F, 0F, 0.9F, 0F},
            new float[] {0F, 0F, 1F, 0F, 0F, 1F, 0F, 0F, 1F},
            new float[] {1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F, 1F},
            new float[] {0.5F, 0.5F, 0.5F, 0.5F, 0.5F, 0.5F}));
        try (RenderPassState state = new RenderPassState(); GameCanvas canvas = new GameCanvas("trail vertex color", 32, BBSRendering.isIrisShadersEnabled()))
        {
            canvas.bind();
            require(!BBSRendering.isIrisShadersEnabled() || RenderPearlDraw.isPackDraw(shader), "Trail world program bypasses Iris");
            canvas.clear();
            BBSModClient.getTextures().bindTexture(WHITE);
            BBSRendering.setProjectionMatrix(new Matrix4f(), ProjectionType.ORTHOGRAPHIC);
            try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f()))
            {
                GlState._disableCull();
                GlState._disableBlend();
                GlState._enableDepthTest();
                mesh.render(DefaultVertexFormat.POSITION_TEX_COLOR, red, green, 0.05F, alpha, 0, 0);
            }
            ByteBuffer data = canvas.read();
            int center = (16 * 32 + 16) * 4;
            return new int[] {Byte.toUnsignedInt(data.get(center)), Byte.toUnsignedInt(data.get(center + 1)),
                Byte.toUnsignedInt(data.get(center + 2)), Byte.toUnsignedInt(data.get(center + 3))};
        }
        finally
        {
            mesh.delete();
        }
    }

    private static void check() throws Exception
    {
        boolean world = BBSRendering.renderingWorld;
        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.renderingWorld = true;
            checkSampling();
            whiteTexture();
            RenderPipeline pipeline = (RenderPipeline) field("TRAIL_PIPELINE", null);
            RenderPipeline shader = BBSRendering.resolveImmediatePipeline(pipeline);
            require(shader != null, "Trail program unavailable");
            int[] red = pixel(shader, 0.9F, 0.05F, 1F);
            int[] green = pixel(shader, 0.05F, 0.9F, 1F);
            int[] faded = pixel(shader, 0.9F, 0.05F, 0.5F);
            System.out.println("TRAIL colors red=" + Arrays.toString(red) + " green="
                + Arrays.toString(green) + " faded=" + Arrays.toString(faded));
            require(red[0] > red[1] * 2 && red[0] > 16, "Trail shader lost the red vertex tint");
            require(green[1] > green[0] * 2 && green[1] > 16, "Trail shader lost the green vertex tint");
            require(faded[3] > 20 && faded[3] < 220, "Trail shader lost vertex alpha");
            System.out.println("PASS: trail program preserves vertex tint and alpha; shaders=" + BBSRendering.isIrisShadersEnabled());
            if (!BBSRendering.isIrisShadersEnabled())
            {
                checkRibbon(false);
                checkRibbon(true);
            }
        }
        finally
        {
            BBSRendering.renderingWorld = world;
        }
    }

    @SuppressWarnings("unchecked")
    private static void checkRibbon(boolean additive) throws Exception
    {
        TrailForm form = new TrailForm();
        form.texture.set(WHITE);
        form.length.set(1F);
        form.paused.set(true);
        form.additive.set(additive);
        form.startColor.set(new Color().set(1F, 0F, 0F, 0.5F));
        form.endColor.set(new Color().set(0F, 1F, 0F, 0.5F));
        Probe renderer = new Probe(form);
        renderer.tick(null);
        ArrayDeque<TrailFormRenderer.Trail> points = new ArrayDeque<>();
        for (int i = 0; i < 2; i++)
        {
            TrailFormRenderer.Trail point = new TrailFormRenderer.Trail();
            point.tick = i;
            point.top = new Vector3d(i == 0 ? -0.7D : 0.7D, 0.7D, 0D);
            point.bottom = new Vector3d(point.top.x, -0.7D, 0D);
            points.add(point);
        }
        Map<FormRenderType, ArrayDeque<TrailFormRenderer.Trail>> records =
            (Map<FormRenderType, ArrayDeque<TrailFormRenderer.Trail>>) field("record", renderer);
        records.put(FormRenderType.ENTITY, points);
        TextureTarget target = new TextureTarget("trail ribbon", 32, 32, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        try (RenderPassState state = new RenderPassState())
        {
            RenderSystem.getModelViewStack().pushMatrix().identity();
            try
            {
                BBSRendering.setProjectionMatrix(new Matrix4f(), ProjectionType.ORTHOGRAPHIC);
                Framebuffer.bindMinecraft(target);
                GlState._disableScissorTest();
                GlState._disableCull();
                GameCanvas.clear(target);
                Boolean depthWrite = GlState.getDepthWriteOverride();
                FormRenderingContext context = new FormRenderingContext().set(FormRenderType.ENTITY,
                    new StubEntity(), new PoseStack(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, 0F);
                renderer.sample(context);
                require(points.size() == 2, "Paused Trail changed its history");
                require(Objects.equals(GlState.getDepthWriteOverride(), depthWrite), "Additive Trail leaked its depth mask");
                ByteBuffer data = GameCanvas.color(target);
                int left = (16 * 32 + 8) * 4;
                int right = (16 * 32 + 24) * 4;
                require(Byte.toUnsignedInt(data.get(left + 1)) > Byte.toUnsignedInt(data.get(left)),
                    "Old end of Trail lost its green gradient");
                require(Byte.toUnsignedInt(data.get(right)) > Byte.toUnsignedInt(data.get(right + 1)),
                    "New end of Trail lost its red gradient");
                require(Byte.toUnsignedInt(data.get(right + 3)) > 20 && Byte.toUnsignedInt(data.get(right + 3)) < 220,
                    "Trail ribbon lost fractional alpha");
                System.out.println("PASS: full Trail ribbon preserves gradient, pause, alpha and depth state; additive=" + additive);
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
        }
        finally
        {
            target.destroyBuffers();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("trail-parity-run"), "Use a disposable trail-parity-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("trail-parity-" + System.currentTimeMillis(),
                    new LevelSettings("Trail parity", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
                this.frames = 0;
            }
            else if (this.phase == 3)
            {
                client.stop();
            }
        });
        LevelRenderEvents.END_MAIN.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3)
            {
                return;
            }
            try
            {
                check();
                this.phase = this.phase == 0 ? 1 : 3;
            }
            catch (Throwable failure)
            {
                failure.printStackTrace();
                this.phase = 3;
            }
        });
    }
}
