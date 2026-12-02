package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;

import java.util.function.Predicate;

/**
 * The style of the glint that the layers of {@link GlintLayers} draw. The layers are shared and cached, and the render
 * system draws them later (when the vertex consumers are flushed), so the style travels in this holder: it is set for the
 * length of a draw by {@link #run} and read when the layer begins to draw. Render thread only.
 */
public final class GlintContext
{
    private static GlintStyle current;
    private static Predicate<String> hostFilter;
    private static boolean drawing;
    private static float[] previousColor;

    private GlintContext()
    {}

    /** @return whether a glint draw is in progress */
    public static boolean isActive()
    {
        return current != null;
    }

    /**
     * @param host the bones whose equipment (what a bone carries: armor, held items, the head item) this draw is for, or
     *             {@code null} for all of it
     * @return whether the equipment hosted by a bone is drawn now: always outside a glint redraw
     */
    public static boolean acceptsHost(String bone)
    {
        return current == null || hostFilter == null || hostFilter.test(bone);
    }

    /** @return whether the style of the glint draw in progress reads the space of the form (the draw may write the UV for it) */
    public static boolean isFormMapping()
    {
        return current != null && current.mapping() == GlintMapping.FORM;
    }

    /** Runs a draw whose glint layers show {@code style}. */
    public static void run(GlintStyle style, Runnable draw)
    {
        run(style, null, draw);
    }

    /** Runs a draw whose glint layers show {@code style}, for the equipment hosted by the bones {@code host} accepts. */
    public static void run(GlintStyle style, Predicate<String> host, Runnable draw)
    {
        GlintStyle previous = current;
        Predicate<String> previousHost = hostFilter;

        current = style;
        hostFilter = host;

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
            hostFilter = previousHost;
        }
    }

    public static boolean isDrawing()
    {
        return drawing;
    }

    static Matrix4f textureMatrix(GlintFamily family)
    {
        GlintStyle style = current;

        return style == null ? new Matrix4f() : GlintUniforms.matrix(style, family);
    }

    static float strengthScale(GlintStyle style)
    {
        double globalStrength = MinecraftClient.getInstance().options.getGlintStrength().getValue();

        return globalStrength <= 0.001D ? 0F : GlintUniforms.strength(style) / (float) globalStrength;
    }

    /** Called when a glint layer begins to draw: the texture matrix, the image, the strength and the tint of the style. */
    static void begin(GlintFamily family)
    {
        GlintStyle style = current;

        if (style == null)
        {
            return;
        }

        int tint = GlintUniforms.tint(style);
        float scale = strengthScale(style);

        drawing = true;
        previousColor = ShaderDrawScope.getColorArray();
        ShaderDrawScope.setTextureMatrix(GlintUniforms.matrix(style, family));

        if (style.texture() != null)
        {
            /* The layer binds the image of vanilla; the image of the style takes its place (the next layer binds its own again) */
            ShaderDrawScope.setShaderTexture(0, GlintModelPass.textureId(style, family));
        }

        ShaderDrawScope.setColor(
            (tint >> 16 & 255) / 255F * scale,
            (tint >> 8 & 255) / 255F * scale,
            (tint & 255) / 255F * scale,
            (tint >>> 24) / 255F
        );
    }

    /** Called when a glint layer is done: puts back what {@link #begin} changed. */
    static void end()
    {
        drawing = false;
        ShaderDrawScope.resetTextureMatrix();

        if (previousColor != null)
        {
            ShaderDrawScope.setColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
            previousColor = null;
        }
    }
}
