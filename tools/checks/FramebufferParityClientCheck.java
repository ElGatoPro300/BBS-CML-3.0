import mchorse.bbs_mod.BBSModClient;
import com.mojang.renderpearl.api.GpuFormat;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawEntry;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureUploadState;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.rendering.soft.SoftBatch;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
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

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/** Readback checks in a disposable world, with and without a live Iris pipeline. */
public final class FramebufferParityClientCheck implements BBSAddonMod
{
    private static final Link IMAGE = Link.bbs("__framebuffer_parity/red.png");
    private boolean started;
    private int frames;
    private int phase;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static void texture(Link link, int color)
    {
        try (TextureUploadState state = new TextureUploadState())
        {
            Texture texture = BBSModClient.getTextures().createTexture(link);
            texture.bind();
            Pixels pixels = Pixels.fromSize(16, 16);
            for (int x = 0; x < 16; x++)
            {
                for (int y = 0; y < 16; y++) pixels.setColor(x, y, new Color().set(color));
            }
            pixels.rewindBuffer();
            texture.uploadTexture(pixels);
        }
    }

    private static FramebufferForm form(Form child, int size)
    {
        FramebufferForm form = new FramebufferForm();
        form.width.set(size);
        form.height.set(size);
        form.scale.set(1F);
        BodyPart part = new BodyPart("0");
        part.setForm(child);
        form.parts.addBodyPart(part);
        return form;
    }

    private static int[] draw(FramebufferForm form, boolean bodyPart)
    {
        return draw(form, bodyPart, false);
    }

    private static int[] draw(FramebufferForm form, boolean bodyPart, boolean picking)
    {
        return draw(form, bodyPart, picking, null);
    }

    private static int[] draw(FramebufferForm form, boolean bodyPart, boolean picking, Camera camera)
    {
        return draw(form, bodyPart, picking, camera, 0F);
    }

    private static int[] draw(FramebufferForm form, boolean bodyPart, boolean picking, Camera camera, float headPitch)
    {
        TextureTarget output = new TextureTarget("framebuffer parity", 128, 128, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        try (RenderPassState state = new RenderPassState(true))
        {
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), -1F, 1F, -1F, 1F, -10F, 10F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            try
            {
                Framebuffer.bindMinecraft(output);
                GlStateManager._disableScissorTest();
                GlStateManager._colorMask(15);
                GL11.glColorMask(true, true, true, true);
                GlStateManager._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {(float) DepthConvention.FARTHEST});
                FormRenderingContext context = new FormRenderingContext().set(null, new StubEntity(), new PoseStack(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0F);
                context.bodyPartNesting = bodyPart ? 1 : 0;
                context.stack.rotate(Axis.XP.rotationDegrees(headPitch));
                if (camera != null)
                {
                    context.camera.copy(camera);
                    context.modelRenderer = true;
                    context.world = new PoseStack();
                }
                if (picking)
                {
                    StencilMap map = new StencilMap();
                    map.objectIndex = 73;
                    map.increment = false;
                    context.stencilMap(map);
                }
                SoftTransparency soft = BBSModClient.getSoftTransparency();
                List<SoftBatch.Entry<SoftDrawEntry>> held = soft.getQueue().beginFlush();
                List<SoftBatch.Entry<SoftDrawEntry>> post = soft.getPostComposite().beginFlush();
                try
                {
                    new FramebufferFormRenderer(form).renderBodyParts(context);

                }
                finally
                {
                    soft.getQueue().endFlush();
                    soft.getPostComposite().endFlush();
                    soft.getQueue().restore(held);
                    soft.getPostComposite().restore(post);
                }
                Framebuffer.bindMinecraft(output);
                ByteBuffer pixels = BufferUtils.createByteBuffer(128 * 128 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 128, 128, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int count = 0;
                int maximum = 0;
                int alpha = 0;
                for (int i = 0; i < 128 * 128; i++)
                {
                    int red = Byte.toUnsignedInt(pixels.get(i * 4));
                    if (red > 16 && red > Byte.toUnsignedInt(pixels.get(i * 4 + 1)) * 2)
                    {
                        count++;
                        maximum = Math.max(maximum, red);
                        alpha = Math.max(alpha, Byte.toUnsignedInt(pixels.get(i * 4 + 3)));
                    }
                }
                return new int[] {count, maximum, alpha};
            }
            finally
            {
                RenderSystem.getModelViewStack().popMatrix();
            }
        }
        finally
        {
            output.destroyBuffers();
        }
    }

    private static void check()
    {
        texture(IMAGE, 0xFFFF0000);
        texture(Link.bbs("__framebuffer_parity/red_s.png"), 0x80804000);
        texture(Link.bbs("__framebuffer_parity/red_n.png"), 0xFFBF80FF);
        BillboardForm image = new BillboardForm();
        image.texture.set(IMAGE);
        image.shading.set(false);
        FramebufferForm frame = form(image, 64);
        frame.noshadingOpacity.set(true);
        int[] opaque = draw(frame, false);
        System.out.println("FRAMEBUFFER opaque=" + Arrays.toString(opaque));
        require(opaque[0] > 100 && opaque[1] > 240, "Unshaded framebuffer lost its opaque red contents");
        texture(IMAGE, 0x80FF0000);
        int[] transparent = draw(frame, false);
        require(transparent[0] > 100 && transparent[2] > 20 && transparent[2] < 220,
            "Framebuffer lost fractional alpha");
        texture(IMAGE, 0xFFFF0000);
        FramebufferForm nested = form(frame, 96);
        nested.noshadingOpacity.set(true);
        int[] recursive = draw(nested, false);
        require(recursive[0] > 100 && recursive[1] > 240, "Nested framebuffer lost its contents or applied extra shading");
        System.out.println("PASS: framebuffer opaque, alpha and nested contents; shaders=" + BBSRendering.isIrisShadersEnabled());
        int[] picked = draw(frame, false, true);
        require(picked[0] > 100 && Math.abs(picked[1] - 73) <= 1, "Framebuffer did not preserve the child picking ID");
        System.out.println("PASS: framebuffer composition preserves encoded picking IDs");
        frame.noshadingOpacity.set(false);
        int[] lit = draw(frame, true);
        if (!BBSRendering.isIrisShadersEnabled())
        {
            require(lit[0] > 100 && lit[1] < opaque[1] - 5, "Framebuffer body part did not receive entity lighting");
            System.out.println("PASS: framebuffer body-part lighting differs from the unshaded quad");
            int[] raised = draw(frame, true, false, null, -50F);
            int[] lowered = draw(frame, true, false, null, 50F);
            System.out.println("FRAMEBUFFER head attachment raised=" + raised[1] + " lowered=" + lowered[1]);
            require(raised[1] > lit[1] + 10 && lowered[1] < lit[1] - 10,
                "Head-attached framebuffer receives reversed face lighting");
            image.shading.set(true);
            frame.cameraContent.set(true);
            int minimum = 255;
            int maximum = 0;
            for (int angle : new int[] {-50, 0, 50})
            {
                Camera camera = new Camera();
                double pitch = Math.toRadians(angle);
                camera.position.set(0D, Math.sin(pitch) * 5D, Math.cos(pitch) * 5D);
                int[] sample = draw(frame, false, false, camera);
                require(sample[0] > 100, "Camera-oriented content disappeared at pitch " + angle);
                minimum = Math.min(minimum, sample[1]);
                maximum = Math.max(maximum, sample[1]);
                System.out.println("FRAMEBUFFER pitch=" + angle + " red=" + sample[1]);
            }
            require(maximum - minimum <= 2, "Camera pitch changed content brightness: " + minimum + ".." + maximum);
            System.out.println("PASS: framebuffer content lighting stays stable above, in front and below");
            checkModel();
        }
        else
        {
            FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
            Framebuffer target = pool.get(64, 64);
            try
            {
                require(target.textures.size() >= 4, "PBR attachments were not allocated");
                target.bind();
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT1);
                ByteBuffer pixels = BufferUtils.createByteBuffer(64 * 64 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int emission = 0;
                for (int i = 0; i < 64 * 64; i++) emission = Math.max(emission, Byte.toUnsignedInt(pixels.get(i * 4)));
                require(emission > 16, "PBR emission attachment received no content");
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT2);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int smoothness = 0;
                int reflectance = 0;
                for (int i = 0; i < 64 * 64; i++)
                {
                    smoothness = Math.max(smoothness, Byte.toUnsignedInt(pixels.get(i * 4)));
                    reflectance = Math.max(reflectance, Byte.toUnsignedInt(pixels.get(i * 4 + 1)));
                }
                require(Math.abs(smoothness - 128) <= 2 && Math.abs(reflectance - 64) <= 2,
                    "Framebuffer changed specular channels: " + smoothness + ", " + reflectance);
                GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT3);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 64, 64, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int normal = 0;
                for (int i = 0; i < 64 * 64; i++) normal = Math.max(normal, Math.abs(Byte.toUnsignedInt(pixels.get(i * 4)) - 128));
                require(normal > 20, "Framebuffer normal attachment kept only its flat default");
                System.out.println("PASS: framebuffer attachments preserve emission, specular values and a non-flat normal");
            }
            finally
            {
                pool.release(target);
            }
        }
    }

    private static void checkModel()
    {
        String name = "__framebuffer_parity_model";
        MolangParser parser = new MolangParser();
        String source = "{\"texture_size\":[16,16],\"parts\":[{\"name\":\"test\",\"shapes\":[{\"type\":\"plane\",\"from\":[-6,-6,0],\"to\":[6,6,0]}]}]}";
        ModelInstance instance = new ModelInstance(name,
            MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8), parser, null).model(), new Animations(parser), IMAGE);
        instance.culling = false;
        instance.setup();
        BBSModClient.getModels().models.put(name, instance);
        try
        {
            ModelForm model = new ModelForm();
            model.model.set(name);
            FramebufferForm frame = form(model, 64);
            frame.cameraContent.set(true);
            int minimum = 255;
            int maximum = 0;
            for (int angle : new int[] {-70, -50, 0, 50, 70})
            {
                Camera camera = new Camera();
                double pitch = Math.toRadians(angle);
                camera.position.set(0D, Math.sin(pitch) * 5D, Math.cos(pitch) * 5D);
                int[] sample = draw(frame, false, false, camera);
                require(sample[0] > 100, "Model disappeared at pitch " + angle);
                minimum = Math.min(minimum, sample[1]);
                maximum = Math.max(maximum, sample[1]);
                System.out.println("FRAMEBUFFER model pitch=" + angle + " red=" + sample[1]);
            }
            require(maximum - minimum <= 2, "Camera pitch changed model brightness: " + minimum + ".." + maximum);
            System.out.println("PASS: camera-oriented model framebuffer lighting stays stable");
        }
        finally
        {
            BBSModClient.getModels().models.remove(name);
            instance.delete();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (!this.started && client.gui.overlay() == null)
            {
                require(client.gameDirectory.getName().equals("framebuffer-parity-run"), "Use a disposable framebuffer-parity-run directory");
                this.started = true;
                client.createWorldOpenFlows().createFreshLevel("framebuffer-parity-" + System.currentTimeMillis(),
                    new LevelSettings("Framebuffer parity", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true,
                        WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions, client.gui.screen());
            }
            else if (this.phase == 1)
            {
                BBSRendering.toggleIrisShaders();
                this.phase = 2;
                this.frames = 0;
            }
            else if (this.phase == 3) client.stop();
        });
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(context ->
        {
            if (++this.frames < 90 || this.phase == 1 || this.phase == 3) return;
            try (RenderPassState state = new RenderPassState(true))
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
