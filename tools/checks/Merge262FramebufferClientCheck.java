import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImageWrite;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Real form draws verify both sides of a nested framebuffer boundary. */
public final class Merge262FramebufferClientCheck implements BBSAddonMod
{
    private static final String MODEL = "__framebuffer_outline_check";
    private static final Link TEXTURE = Link.bbs(MODEL + ".png");
    private boolean tested;

    private static void require(boolean value, String message)
    {
        if (!value)
        {
            throw new AssertionError(message);
        }
    }

    private static FramebufferForm wrap(Form child, int width, int height)
    {
        FramebufferForm form = new FramebufferForm();
        form.width.set(width);
        form.height.set(height);
        form.scale.set(1F);
        BodyPart part = new BodyPart("");
        part.setForm(child);
        form.parts.addBodyPart(part);
        return form;
    }

    private static ModelForm style(boolean enabled, int color)
    {
        ModelForm form = new ModelForm();
        OutlineModifier modifier = new OutlineModifier();
        modifier.enabled.set(enabled);
        modifier.setColor(color);
        modifier.thickness.set(4F);
        form.modifiers.addModifier(modifier);
        return form;
    }

    private static int[] draw(boolean parent, boolean inner, boolean nested, boolean world, String suffix) throws Exception
    {
        ModelForm model = style(inner, 0xFFFF0000);
        model.model.set(MODEL);
        model.lighting.set(0F);
        FramebufferForm form = wrap(model, 192, 128);
        if (nested)
        {
            form = wrap(form, 128, 192);
        }
        Framebuffer target = new Framebuffer().deleteTextures();
        Texture colorTarget = new Texture();
        colorTarget.setSize(256, 256);
        colorTarget.setFilter(GL11.GL_NEAREST);
        target.attach(colorTarget, GL30.GL_COLOR_ATTACHMENT0);
        target.attach(new Renderbuffer());
        target.resize(256, 256);
        ModelOutlineRenderer outlines = ModelOutlineRenderer.get();
        try
        {
            GlStateManager._depthMask(true);
            GlStateManager._colorMask(15);
            GL11.glClearColor(0F, 0F, 0F, 0F);
            target.applyClear();
            target.apply();
            GlStateManager._disableScissorTest();
            GlStateManager._enableDepthTest();
            DepthConvention.depthCloserOrEqual();
            GlStateManager._depthMask(true);
            GlStateManager._disableCull();



            if (world)
            {
                outlines.beginWorld();
            }
            try (ModelOutlineRenderer.Scope scope = outlines.begin(style(parent, 0xFFFFFFFF), !world, false))
            {
                FormRenderingContext context = new FormRenderingContext().set(null, new StubEntity(), new PoseStack(), 0xF000F0, OverlayTexture.NO_OVERLAY, 0F);
                context.ui = !world;
                context.stack.translate(0.25F, 0F, 0F);
                int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
                FormUtilsClient.render(form, context);
                require(!GL11.glIsEnabled(GL11.GL_CULL_FACE), "Framebuffer draw leaked face culling");
                require(GL11.glGetInteger(GL11.GL_CULL_FACE_MODE) == cullFace, "Framebuffer draw changed the culled face");
            }
            if (world)
            {
                outlines.finishWorld();
            }
            require(GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == target.id, "Framebuffer binding leaked: parent=" + parent + " inner=" + inner + " nested=" + nested + " world=" + world + " expected=" + target.id + " actual=" + GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING));
            ByteBuffer pixels = BufferUtils.createByteBuffer(256 * 256 * 4);
            try (PixelReadScope read = new PixelReadScope())
            {
                GL11.glReadPixels(0, 0, 256, 256, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            int[] counts = new int[3];
            for (int i = 0; i < 256 * 256; i++)
            {
                int r = Byte.toUnsignedInt(pixels.get(i * 4));
                int g = Byte.toUnsignedInt(pixels.get(i * 4 + 1));
                int b = Byte.toUnsignedInt(pixels.get(i * 4 + 2));
                int a = Byte.toUnsignedInt(pixels.get(i * 4 + 3));
                if (a < 30)
                {
                    continue;
                }
                require(i % 256 > 100 && i % 256 < 220 && i / 256 > 75 && i / 256 < 181,
                    "Outline escaped the projected opaque content");
                if (r > 200 && g > 200 && b > 200) counts[0]++;
                if (r > 100 && g < 40 && b < 40) counts[1]++;
                if (g > 80 && b > 80 && r < 40) counts[2]++;
            }
            Path path = Path.of("../build/framebuffer-outline-check/" + parent + "-" + inner + "-" + nested + "-" + world + suffix + ".png");
            Files.createDirectories(path.getParent());
            STBImageWrite.stbi_write_png(path.toString(), 256, 256, 4, pixels, 256 * 4);
            require(counts[2] > 50, "Missing framebuffer content");
            require(parent ? counts[0] > 20 : counts[0] == 0, "Parent outline: " + counts[0]);
            require(inner ? counts[1] > 10 : counts[1] == 0, "Internal outline: " + counts[1]);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
            return counts;
        }
        finally
        {
            target.delete();
        }
    }

    private static void check(String suffix) throws Exception
    {
        for (boolean world : new boolean[] {false, true})
        {
            for (boolean nested : new boolean[] {false, true})
            {
                draw(false, false, nested, world, suffix);
                draw(true, false, nested, world, suffix);
                draw(false, true, nested, world, suffix);
                draw(true, true, nested, world, suffix);
            }
        }
        System.out.println("PASS: framebuffer parent/internal outlines, nested targets and world/UI scopes " + suffix);
    }

    private static void armPreview(String suffix)
    {
        ModelInstance model = BBSModClient.getModels().getModel(MODEL);
        ArmorSlot originalMain = model.fpMain;
        ArmorSlot originalOffhand = model.fpOffhand;
        ArmorSlot slot = new ArmorSlot();
        slot.group = model.getModel().getAllGroups().iterator().next().id;
        model.fpMain = slot;
        model.fpOffhand = slot;
        Framebuffer target = new Framebuffer().deleteTextures();
        Texture texture = new Texture();
        texture.setSize(256, 256);
        target.attach(texture, GL30.GL_COLOR_ATTACHMENT0);
        target.attach(new Renderbuffer());
        target.resize(256, 256);
        ModelForm form = style(false, 0xFFFFFFFF);
        form.model.set(MODEL);
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(form);
        try
        {
            for (InteractionHand hand : InteractionHand.values())
            {
                target.applyClear();
                target.apply();
                require(renderer.renderArmPreview(new PoseStack(), LightTexture.FULL_BRIGHT, null, hand),
                    "Arm preview rejected a valid hand slot");
                require(GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == target.id,
                    "Arm preview escaped its editor framebuffer");
                ByteBuffer pixels = BufferUtils.createByteBuffer(256 * 256 * 4);
                try (PixelReadScope read = new PixelReadScope())
                {
                    GL11.glReadPixels(0, 0, 256, 256, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                }
                int opaque = 0;
                for (int i = 3; i < pixels.capacity(); i += 4)
                {
                    if (Byte.toUnsignedInt(pixels.get(i)) > 30) opaque++;
                }
                require(opaque > 50, "Arm preview did not draw into its target");
            }
            System.out.println("PASS: both arm previews retain the editor target " + suffix);
        }
        finally
        {
            model.fpMain = originalMain;
            model.fpOffhand = originalOffhand;
            target.delete();
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.gui.overlay() != null)
            {
                return;
            }
            this.tested = true;
            boolean enabled = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            Matrix4f projection = new Matrix4f(BBSRendering.getProjectionMatrix());
            ProjectionType sorter = RenderSystem.getProjectionType();
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();

            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(),-1F, 1F, -1F, 1F, -500F, 500F), ProjectionType.ORTHOGRAPHIC);
            Texture texture = null;
            ModelInstance instance = null;
            try
            {
                BBSModClient.getTextures().getError();
                Pixels pixels = Pixels.fromSize(16, 16);
                try
                {
                    for (int px = 0; px < 16; px++)
                    {
                        for (int py = 0; py < 16; py++)
                        {
                            boolean opaque = px >= 4 && px < 12 && py >= 4 && py < 12;

                            pixels.setColor(px, py, new Color().set(opaque ? 0xFF00FFFF : 0x00000000));
                        }
                    }
                    pixels.rewindBuffer();
                    texture = new Texture();
                    GlStateManager._bindTexture(texture.id);
                    texture.setFilter(GL11.GL_NEAREST);
                    texture.uploadTexture(pixels);
                    BBSModClient.getTextures().textures.put(TEXTURE, texture);
                }
                finally
                {
                    pixels.delete();
                }
                MolangParser parser = new MolangParser();
                String source = "{\"texture_size\":[16,16],\"parts\":[{\"name\":\"test\",\"shapes\":[{\"type\":\"plane\",\"from\":[-6,-6,0],\"to\":[6,6,0]}]}]}";
                instance = new ModelInstance(MODEL, MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8), parser, null).model(), new Animations(parser), TEXTURE);
                instance.culling = false;
                BBSModClient.getModels().models.put(MODEL, instance);
                Iris.getIrisConfig().setShadersEnabled(false);
                Iris.getPipelineManager().destroyPipeline();
                check("-plain");
                armPreview("-plain");
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3_IRLights");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline unavailable");
                check("-shaders");
                armPreview("-shaders");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: framebuffer outline regression");
                error.printStackTrace();
            }
            finally
            {
                BBSModClient.getModels().models.remove(MODEL);
                BBSModClient.getTextures().textures.remove(TEXTURE);
                if (instance != null) instance.delete();
                if (texture != null) texture.delete();
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(enabled);
                RenderSystem.getModelViewStack().popMatrix();

                BBSRendering.setProjectionMatrix(projection, sorter);
                Framebuffer.bindMinecraft(client.gameRenderer.mainRenderTarget());
                client.stop();
            }
        }));
    }
}
