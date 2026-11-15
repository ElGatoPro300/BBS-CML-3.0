import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import java.nio.file.Files;
import java.nio.file.Path;

/** Runs the shared real editor checks while a film and vanilla/Iris world pipeline remain active. */
public final class PovWorldClientCheckHandEditor
{
    public static void steps(int tick) throws Exception
    {
        if (tick != 105 && tick != 225) return;
        PovClientCheckBonusCache.verify();
        PovClientCheckBonusWindows.verify(tick == 105 ? "vanilla" : "iris");
        MinecraftClient client = MinecraftClient.getInstance();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        double scale = client.getWindow().getScaleFactor();
        Boolean animations = BBSSettings.uiAnimations.getRuntimeValue();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        Path output = Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve(tick == 105 ? "editor-vanilla" : "editor-iris");
        Files.createDirectories(output);
        try (RenderPassState state = new RenderPassState())
        {
            SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true, false);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            try
            {
                client.getWindow().setScaleFactor(1D);
                BBSSettings.uiAnimations.setRuntimeValue(false);
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, -1000F, 1000F), VertexSorter.BY_Z);
                RenderSystem.disableScissor();
                RenderSystem.disableDepthTest();
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                DrawContext draw = new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers());
                UIRenderingContext rendering = new UIRenderingContext(draw);
                UIBaseMenu menu = new UIBaseMenu() {};
                menu.context.setup(rendering);
                PovClientCheckHands.verify(menu, rendering, draw, framebuffer, output, width, height);
                PovClientCheckHeldItems.verify(menu, rendering, draw, framebuffer, output, width, height);
            }
            finally
            {
                client.getWindow().setScaleFactor(scale);
                BBSSettings.uiAnimations.setRuntimeValue(animations);
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(projection, sorter);
                framebuffer.delete();
            }
        }
        System.out.println("PASS: native hand editor in active film/world pipeline; shaders=" + (tick == 225));
    }
}
