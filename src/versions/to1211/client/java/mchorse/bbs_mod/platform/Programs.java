package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/** The programs of the game, and the one the draws go with. */
public final class Programs
{
    private Programs()
    {}

    /** @return the program of the game as the shared code knows it */
    public static GpuProgram of(ShaderInstance program)
    {
        return (GpuProgram) (Object) program;
    }

    /** @return the program as the game knows it */
    public static ShaderInstance vanilla(GpuProgram program)
    {
        return (ShaderInstance) (Object) program;
    }

    /** @return the one the next draw goes with, or {@code null} */
    public static GpuProgram current()
    {
        return of(RenderSystem.getShader());
    }

    public static void use(GpuProgram program)
    {
        RenderSystem.setShader(() -> vanilla(program));
    }

    public static void use(Supplier<GpuProgram> program)
    {
        RenderSystem.setShader(() -> vanilla(program.get()));
    }

    /** @return the vertices the program takes */
    public static VertexFormat format(GpuProgram program)
    {
        return vanilla(program).getVertexFormat();
    }

    /** Whether it takes vertices with a position and a texture, and no more (the glint of the game). */
    public static boolean isPositionTexture(GpuProgram program)
    {
        return program != null && format(program) == DefaultVertexFormat.POSITION_TEX;
    }

    public static GpuProgram positionColor()
    {
        return of(GameRenderer.getPositionColorShader());
    }

    public static GpuProgram positionTex()
    {
        return of(GameRenderer.getPositionTexShader());
    }

    public static GpuProgram positionTexColor()
    {
        return of(GameRenderer.getPositionTexColorShader());
    }

    public static GpuProgram particle()
    {
        return of(GameRenderer.getParticleShader());
    }

    public static GpuProgram text()
    {
        return of(GameRenderer.getRendertypeTextShader());
    }

    public static GpuProgram lines()
    {
        return of(GameRenderer.getRendertypeLinesShader());
    }

    public static GpuProgram leash()
    {
        return of(GameRenderer.getRendertypeLeashShader());
    }

    public static GpuProgram entityCutout()
    {
        return of(GameRenderer.getRendertypeEntityCutoutShader());
    }

    public static GpuProgram entityTranslucent()
    {
        return of(GameRenderer.getRendertypeEntityTranslucentShader());
    }

    public static GpuProgram entityTranslucentCull()
    {
        return of(GameRenderer.getRendertypeEntityTranslucentCullShader());
    }

    /** The same for a closed surface, whose far side is not drawn: here the state says it. */
    public static GpuProgram closed(GpuProgram program)
    {
        return program;
    }

    public static GpuProgram itemEntityTranslucentCull()
    {
        return of(GameRenderer.getRendertypeItemEntityTranslucentCullShader());
    }

    public static GpuProgram armorCutoutNoCull()
    {
        return of(GameRenderer.getRendertypeArmorCutoutNoCullShader());
    }

    public static GpuProgram glint()
    {
        return of(GameRenderer.getRendertypeGlintShader());
    }

    public static GpuProgram armorEntityGlint()
    {
        return of(GameRenderer.getRendertypeArmorEntityGlintShader());
    }

    /** The one a shader pack draws the models of the forms with. */
    public static GpuProgram packModel()
    {
        return entityTranslucentCull();
    }

    /** The one a layer that starts to draw has. */
    public static GpuProgram ofLayer(RenderType layer)
    {
        return current();
    }

    /** The one the strips of a movement are drawn with. */
    public static GpuProgram strip()
    {
        return entityTranslucent();
    }

    /** @return the name of the value that says how a program uses the mask of the body, or {@code null} when it does not read it */
    public static String bodyMask(GpuProgram program)
    {
        if (GpuUniform.of(program, "UseMask") != null)
        {
            return "UseMask";
        }

        return GpuUniform.of(program, "UseBodyMask") != null ? "UseBodyMask" : null;
    }

    /** Nothing to do: each program already has the values that were set for it. */
    public static void send(GpuProgram program)
    {}

    /** Whether the shells over an opaque body need its mask under a shader pack: its own pass does not hide every fragment, like the ones of a skin with a cutout layer. */
    public static boolean masksOpaqueBodies()
    {
        return false;
    }
}
