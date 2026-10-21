import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GuiTriangleMesh;
import mchorse.bbs_mod.graphics.line.LineBuilder;
import mchorse.bbs_mod.graphics.line.SolidColorLineRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.stb.STBImageWrite;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** GPU checks cover deferred curves, independent strips and contextual menu layering. */
public final class InterpolationVisualCheck implements BBSAddonMod
{
    private boolean tested;

    private static void capture(String name) throws Exception
    {
        Minecraft client = Minecraft.getInstance();
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        int pixelWidth = client.getWindow().getWidth();
        int pixelHeight = client.getWindow().getHeight();
        int scale = client.getWindow().getGuiScale();
        TextureTarget target = new TextureTarget("interpolation visual check", pixelWidth, pixelHeight, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        try (HudRenderScope scope = new HudRenderScope(); HudGuiRenderer gui = new HudGuiRenderer())
        {
            gui.render(target.getColorTextureView(), width, height, batcher ->
            {
                batcher.box(0, 0, width, height, 0xFF202020);
                UIBaseMenu menu = new UIBaseMenu() {};
                UIRenderingContext rendering = new UIRenderingContext(batcher.getContext());
                rendering.batcher = batcher;
                menu.context.setup(rendering);
                menu.resize(width, height);
                menu.context.pushViewport(menu.viewport);
                try
                {
                    UIInterpolationContextMenu picker = new UIInterpolationContextMenu(new Interpolation("fixture", Interpolations.MAP, Interpolations.ELASTIC_OUT));
                    picker.xy(10, 10);
                    menu.main.add(picker);
                    menu.resize(width, height);
                    picker.render(menu.context);
                    LineBuilder<Void> lines = new LineBuilder<>(2F);
                    lines.add(200F, 50F).add(300F, 50F);
                    lines.push();
                    lines.add(200F, 100F).add(300F, 100F);
                    lines.render(batcher, SolidColorLineRenderer.get(0F, 1F, 0F, 1F));
                    batcher.box(240, 40, 260, 60, 0xFFFF0000);
                    GuiTriangleMesh triangles = new GuiTriangleMesh();
                    for (int offset : new int[] {0, 100})
                    {
                        triangles.addVertex(200F + offset, 160F, 0F).setColor(0xFF00FFFF);
                        triangles.addVertex(240F + offset, 160F, 0F).setColor(0xFF00FFFF);
                        triangles.addVertex(220F + offset, 200F, 0F).setColor(0xFF00FFFF);
                    }
                    batcher.drawTriangleMesh(triangles);
                    GuiTriangleMesh reflected = new GuiTriangleMesh();
                    reflected.addVertex(0F, 160F, 0F).setColor(0xFF00FFFF);
                    reflected.addVertex(40F, 160F, 0F).setColor(0xFF00FFFF);
                    reflected.addVertex(20F, 200F, 0F).setColor(0xFF00FFFF);
                    batcher.getContext().pose().pushMatrix();
                    try
                    {
                        batcher.getContext().pose().translate(400F, 0F).scale(-1F, 1F);
                        batcher.drawTriangleMesh(reflected);
                    }
                    finally
                    {
                        batcher.getContext().pose().popMatrix();
                    }
                    rendering.executeRunnables();
                }
                finally
                {
                    menu.context.popViewport();
                }
            });
            Framebuffer.bindMinecraft(target);
            ByteBuffer pixels = BufferUtils.createByteBuffer(pixelWidth * pixelHeight * 4);
            GL11.glReadPixels(0, 0, pixelWidth, pixelHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            Path path = Path.of("../build/interpolation-visual-check/" + name + ".png");
            Files.createDirectories(path.getParent());
            STBImageWrite.stbi_flip_vertically_on_write(true);
            STBImageWrite.stbi_write_png(path.toString(), pixelWidth, pixelHeight, 4, pixels, pixelWidth * 4);
            STBImageWrite.stbi_flip_vertically_on_write(false);
            for (int lineY : new int[] {50, 100})
            {
                for (int lineX = 202; lineX < 298; lineX++)
                {
                    if (lineY == 50 && lineX >= 240 && lineX < 260) continue;
                    int pixel = pixelIndex(lineX, lineY, pixelWidth, pixelHeight, scale);
                    if (Byte.toUnsignedInt(pixels.get(pixel + 1)) < 200)
                        throw new AssertionError("Missing line segment at " + lineX + "," + lineY);
                }
            }
            int gap = pixelIndex(250, 75, pixelWidth, pixelHeight, scale);
            if (Byte.toUnsignedInt(pixels.get(gap + 1)) > 100) throw new AssertionError("Independent strips connected across the gap");
            int overlay = pixelIndex(250, 50, pixelWidth, pixelHeight, scale);
            if (Byte.toUnsignedInt(pixels.get(overlay)) < 200 || Byte.toUnsignedInt(pixels.get(overlay + 1)) > 30)
                throw new AssertionError("Curve drew above a later GUI element");
            boolean curveStart = false;
            for (int graphY = 20; graphY < 100; graphY++)
            {
                int pixel = pixelIndex(22, graphY, pixelWidth, pixelHeight, scale);
                curveStart |= Byte.toUnsignedInt(pixels.get(pixel + 2)) > Byte.toUnsignedInt(pixels.get(pixel)) + 40;
            }
            if (!curveStart) throw new AssertionError("Interpolation lost its first visible segment");
            for (int triangleX : new int[] {220, 320, 380})
            {
                int pixel = pixelIndex(triangleX, 170, pixelWidth, pixelHeight, scale);
                if (Byte.toUnsignedInt(pixels.get(pixel + 1)) < 200 || Byte.toUnsignedInt(pixels.get(pixel + 2)) < 200)
                    throw new AssertionError("Triangle list lost geometry");
            }
            if (GL11.glGetError() != GL11.GL_NO_ERROR) throw new AssertionError("OpenGL error");
        }
        finally
        {
            target.destroyBuffers();
            Framebuffer.bindMinecraft(Minecraft.getInstance().gameRenderer.mainRenderTarget());
        }
        System.out.println("PASS: interpolation curves, disconnected strips and deferred layering " + name);
    }

    private static int pixelIndex(int x, int y, int width, int height, int scale)
    {
        return (x * scale + scale / 2 + (height - 1 - y * scale - scale / 2) * width) * 4;
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.gui.overlay() != null) return;
            this.tested = true;
            boolean shaders = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            try
            {
                capture(System.getProperty("bbs.interpolationCheck.name", "plain"));
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getPipelineManager().destroyPipeline();
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                capture("shaders");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: interpolation visual regression");
                error.printStackTrace();
            }
            finally
            {
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(shaders);
                client.stop();
            }
        }));
    }
}
