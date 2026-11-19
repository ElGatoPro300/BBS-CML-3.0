import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.ui.UIColorEffectsEditor;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.structure.StructureManager;
import mchorse.bbs_mod.forms.structure.StructureRenderData;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.editors.forms.UIStructureForm;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.colors.Color;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.stb.STBImageWrite;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Real layer draws exercise atlas isolation, masks, glow, persistence and picking. */
public final class FormColorClientCheck implements BBSAddonMod
{
    private boolean tested;
    private int glErrors;

    private static void require(boolean valid, String message)
    {
        if (!valid)
        {
            throw new AssertionError(message);
        }
    }

    private static byte[] draw(Form form, boolean picking, String capture)
    {
        SimpleFramebuffer target = new SimpleFramebuffer(256, 256, true, false);

        try (RenderPassState state = new RenderPassState())
        {
            target.setClearColor(0F, 0F, 0F, 0F);
            target.clear(false);
            target.beginWrite(true);
            RenderSystem.disableScissor();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.setShaderFogStart(1000F);
            RenderSystem.setShaderFogEnd(2000F);
            RenderSystem.setShaderLights(new Vector3f(0F, 1F, 0F), new Vector3f(0F, 1F, 0F));
            MatrixStack stack = new MatrixStack();
            stack.translate(0F, -0.35F, 0F);
            stack.multiply(new Quaternionf().rotationXYZ(0.2F, 0.3F, 0F));
            FormRenderingContext context = new FormRenderingContext().set(null, new StubEntity(), stack,
                0xF000F0, OverlayTexture.DEFAULT_UV, 0F).inUI();

            if (picking)
            {
                StencilMap stencil = new StencilMap();
                stencil.setup();
                context.stencilMap(stencil);
            }

            BBSRendering.renderOffscreen(() -> FormUtilsClient.render(form, context));
            require(Arrays.equals(RenderSystem.getShaderColor(), new float[] {1F, 1F, 1F, 1F}), "Shader color leaked");
            require(GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == target.fbo, "Framebuffer leaked");
            ByteBuffer pixels = BufferUtils.createByteBuffer(256 * 256 * 4);
            GL11.glReadPixels(0, 0, 256, 256, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

            if (capture != null)
            {
                STBImageWrite.stbi_write_png("../build/form-color-check/" + capture + ".png", 256, 256, 4, pixels, 256 * 4);
            }

            byte[] result = new byte[pixels.capacity()];
            pixels.get(result);
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error during " + form.getClass().getSimpleName());

            return result;
        }
        finally
        {
            target.delete();
        }
    }

    private static int changed(byte[] a, byte[] b)
    {
        int changed = 0;

        for (int i = 0; i < a.length; i += 4)
        {
            if ((a[i + 3] & 255) > 30 && (Math.abs((a[i] & 255) - (b[i] & 255)) > 10
                || Math.abs((a[i + 1] & 255) - (b[i + 1] & 255)) > 10
                || Math.abs((a[i + 2] & 255) - (b[i + 2] & 255)) > 10))
            {
                changed++;
            }
        }

        return changed;
    }

    private static void check(Form form, String suffix)
    {
        String name = form.getClass().getSimpleName() + suffix;
        form.colorEffects.set(ColorEffects.DEFAULT);
        byte[] neutral = draw(form, false, name + "-neutral");
        ColorEffects dark = new ColorEffects(-1F, 1F, 0F, 1F);
        form.colorEffects.set(dark);
        byte[] graded = draw(form, false, name + "-grade");
        int global = changed(neutral, graded);
        require(global > 100, name + " global grading did not affect geometry: " + global);

        SpatialColorMask mask = new SpatialColorMask(true, SpatialColorMask.Shape.BOX,
            new SpatialColorMask.Vector(-0.5F, 0F, 0F), SpatialColorMask.Vector.ZERO,
            new SpatialColorMask.Vector(1F, 10F, 10F), 0F);
        form.colorEffects.set(new ColorEffects(-1F, 1F, 0F, 1F, mask));
        int masked = changed(neutral, draw(form, false, name + "-mask"));
        require(masked > 20 && masked < global - 20, name + " mask failed: " + masked + "/" + global);
        form.colorEffects.set(new ColorEffects(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED,
            new SurfaceColor(0F, 1F, 0F, 1F, mask), SurfaceColor.DISABLED));
        require(changed(neutral, draw(form, false, name + "-paint")) > 20, name + " paint missing");
        form.colorEffects.set(new ColorEffects(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED,
            SurfaceColor.DISABLED, new SurfaceColor(0F, 1F, 0F, 1F, mask, 3F)));
        require(changed(neutral, draw(form, false, name + "-glow")) > 20, name + " glow missing");

        form.colorEffects.set(dark);
        Form copy = FormUtils.copy(form);
        require(copy.colorEffects.get().equals(dark), name + " effect failed to round-trip");
        byte[] picking = draw(form, true, null);
        form.colorEffects.set(ColorEffects.DEFAULT);
        require(Arrays.equals(picking, draw(form, true, null)), name + " effects altered picking");
        require(Arrays.equals(neutral, draw(form, false, null)), name + " effect leaked into neutral draw");
        System.out.println("PASS form color " + name + " global=" + global + " masked=" + masked);
    }

    private static void checkForms(String suffix)
    {
        String id = StructureManager.nextPreviewId();
        StructureManager.setPreview(StructureRenderData.create(id, new Vec3i(2, 1, 1), Map.of(
            new BlockPos(0, 0, 0), Blocks.WHITE_WOOL.getDefaultState(),
            new BlockPos(1, 0, 0), Blocks.RED_WOOL.getDefaultState()), Map.of()));
        StructureForm structure = new StructureForm();
        structure.structure.set(id);
        UIStructureForm editor = new UIStructureForm();
        editor.startEdit(structure);
        require(editor.defaultPanel.options.getChildren(UIColorEffectsEditor.class).size() == 1, "Structure color controls missing or duplicated");
        BlockForm block = new BlockForm();
        block.blockState.set(Blocks.WHITE_WOOL.getDefaultState());
        ItemForm item = new ItemForm();
        item.stack.set(new ItemStack(Items.WHITE_WOOL));
        BillboardForm billboard = new BillboardForm();
        billboard.texture.set(Link.assets("textures/error.png"));
        ExtrudedForm extruded = new ExtrudedForm();
        extruded.texture.set(Link.assets("textures/error.png"));
        LabelForm label = new LabelForm();
        label.text.set("Color effects");
        label.color.set(new Color(0.5F, 0.5F, 0.5F, 1F));

        FluidForm fluid = new FluidForm();
        fluid.mode.set(2);
        fluid.radius.set(0.6F);
        FramebufferForm framebuffer = new FramebufferForm();
        framebuffer.width.set(128);
        framebuffer.height.set(128);
        BodyPart part = new BodyPart("");
        BillboardForm child = new BillboardForm();
        child.texture.set(billboard.texture.get());
        part.setForm(child);
        framebuffer.parts.addBodyPart(part);

        for (Form form : List.of(structure, block, item, billboard, extruded, label, fluid, framebuffer))
        {
            check(form, suffix);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null)
            {
                return;
            }

            this.tested = true;
            Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
            VertexSorter sorter = RenderSystem.getVertexSorting();
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-1.5F, 1.5F, -1.5F, 1.5F, -500F, 500F), VertexSorter.BY_Z);
            boolean enabled = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);

            try
            {
                Files.createDirectories(Path.of("../build/form-color-check"));
                while (GL11.glGetError() != GL11.GL_NO_ERROR) {}
                Iris.getIrisConfig().setShadersEnabled(false);
                Iris.getPipelineManager().destroyPipeline();
                GL43.glDebugMessageCallback((src, type, id, severity, length, message, user) ->
                {
                    if (type == GL43.GL_DEBUG_TYPE_ERROR)
                    {
                        System.err.println(GLDebugMessageCallback.getMessage(length, message));
                        this.glErrors++;
                    }
                }, 0L);
                GL11.glEnable(GL43.GL_DEBUG_OUTPUT_SYNCHRONOUS);
                checkForms("-plain");
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3_IRLights");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline unavailable");
                checkForms("-iris-preview");
                require(this.glErrors == 0, "OpenGL debug errors: " + this.glErrors);
                Files.writeString(Path.of("../build/form-color-check/PASS.txt"), "Form color client checks passed.");
            }
            catch (Throwable failure)
            {
                System.err.println("FAIL form color client check");
                failure.printStackTrace();
            }
            finally
            {
                StructureManager.setPreview(null);
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(enabled);
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorter);
                client.getFramebuffer().beginWrite(true);
                client.scheduleStop();
            }
        }));
    }
}
