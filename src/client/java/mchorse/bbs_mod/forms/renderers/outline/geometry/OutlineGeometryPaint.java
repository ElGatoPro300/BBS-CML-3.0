package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.RenderClock;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineFace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinepercube.OutlinePerCube;

import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Sets the uniforms of the shell program for the style of a layer, and tells the color the vertices of that layer carry. */
final class OutlineGeometryPaint
{
    /** A texture that is white everywhere: the vanilla program multiplies it by the color of the vertices. */
    static final Identifier WHITE = Identifier.ofVanilla("textures/misc/white.png");

    private OutlineGeometryPaint()
    {}

    /**
     * The color of the vertices when the shell is drawn with a vanilla program, as under a shader pack: that program has none
     * of the uniforms of the own one, so every mode is reduced to one color. The Rainbow is one color that changes with the clock
     * (no gradient), and the Faces mode shows the first side that has some color.
     *
     * @return the color (red, green, blue, alpha) of the vertices, or {@code null} when the layer draws nothing
     */
    static float[] flat(OutlineGeometryStyle style, float opacity)
    {
        int argb = style.baseColor();

        if (style.mode() == OutlineGeometryColorMode.FACES)
        {
            argb = 0;

            for (OutlineFace face : OutlineFace.values())
            {
                if ((style.faces().get(face) >>> 24) > 0)
                {
                    argb = style.faces().get(face);

                    break;
                }
            }
        }

        float alpha = (argb >>> 24) / 255F * opacity;

        if (alpha <= 0F)
        {
            return null;
        }

        if (style.mode() == OutlineGeometryColorMode.RAINBOW)
        {
            float seconds = style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F;
            float hue = (float) (style.rainbowPhase() - Math.floor(style.rainbowPhase())) - seconds * style.rainbowSpeed() * 0.25F;

            return new float[] {rainbow(hue, 0F), rainbow(hue, 2F / 3F), rainbow(hue, 1F / 3F), alpha};
        }

        return new float[] {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, alpha};
    }

    /**
     * The same for the vanilla program of a shader pack with the outline textured: the program multiplies the texture by the color
     * of the vertices, so the Texture mode asks for a white color (the texture only) and the modes the program cannot do are
     * the Multiply one.
     */
    static float[] flat(OutlineGeometryStyle style, float opacity, boolean textured)
    {
        float[] color = flat(style, opacity);

        if (color != null && textured && style.textureMode() == OutlineTextureMode.TEXTURE)
        {
            color[0] = 1F;
            color[1] = 1F;
            color[2] = 1F;
        }

        return color;
    }

    /**
     * The colors of the six sides for a program that reads the color of the vertices (a shader pack, an effect, the hull of a mesh): the
     * color of each side with the opacity multiplied into its alpha, and white where the image alone is shown.
     *
     * @return four floats a side, or {@code null} when no side is visible
     */
    static float[] sides(OutlineGeometryStyle style, float opacity, boolean textured)
    {
        float[] faces = new float[OutlineFace.values().length * 4];
        boolean visible = false;
        boolean imageOnly = textured && style.textureMode() == OutlineTextureMode.TEXTURE;

        for (OutlineFace face : OutlineFace.values())
        {
            int argb = style.faces().get(face);
            float alpha = (argb >>> 24) / 255F * opacity;
            int at = face.ordinal() * 4;

            faces[at] = imageOnly ? 1F : (argb >> 16 & 255) / 255F;
            faces[at + 1] = imageOnly ? 1F : (argb >> 8 & 255) / 255F;
            faces[at + 2] = imageOnly ? 1F : (argb & 255) / 255F;
            faces[at + 3] = alpha;
            visible |= alpha > 0F;
        }

        return visible ? faces : null;
    }

    /** The clock of the rainbow, in seconds: the frame of the modifier, or the real clock. */
    static float clock(OutlineGeometryStyle style)
    {
        return style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F;
    }

    /** One channel of the rainbow: the same function as the shader. */
    private static float rainbow(float hue, float shift)
    {
        float x = hue + shift;
        float fraction = x - (float) Math.floor(x);

        return Math.max(0F, Math.min(1F, Math.abs(fraction * 6F - 3F) - 1F));
    }

    /** The program draws the color of its vertices: the depth pass. */
    static void plain(ShaderProgram program)
    {
        setInt(program, "Mode", 0);
    }

    /**
     * @return whether the color of a layer varies over the model in a way only the own program can draw (a gradient, the rainbow over the
     *         model, the sides of cubes), so the capture of its halo is made with that program
     */
    static boolean varies(OutlineGeometryStyle style, boolean meshed)
    {
        return style.mode() == OutlineGeometryColorMode.GRADIENT
            || style.mode() == OutlineGeometryColorMode.RAINBOW && style.rainbowGradient()
            || style.mode() == OutlineGeometryColorMode.FACES && !meshed;
    }

    /**
     * Inside a framebuffer form, a luminous layer (or one with a glow) whose color varies over the model writes its own colors as emission: the program of the outline gets the strength and
     * {@link FramebufferEmission#outlineEmits} tells {@code onProgram} to open the second attachment for it. Any other layer asks for none.
     */
    static void emission(ShaderProgram program, OutlineGeometryStyle style)
    {
        float strength = EMISSION_STRENGTH * ((style.luminous() ? 1F : 0F) + Math.max(0F, style.glow()));
        /* Only the program of the outline that paints the buffer emits: the one that captures a halo writes into the target of the glow, and would leave the flag on for the draws after it */
        boolean emits = FramebufferEmission.filling() && strength > 0F && varies(style, false) && program == BBSShaders.getOutlineGeometry();

        if (program == BBSShaders.getOutlineGeometry())
        {
            FramebufferEmission.outlineEmits(emits);
        }

        setFloat(program, "EmissionOut", emits ? strength : 0F);
    }

    /**
     * Inside a framebuffer form, a luminous layer (or one with a glow) whose color varies over the model and is drawn by the program of the model (the first draw of a form with a tint, a paint or a
     * grade) writes the color it draws as emission, through the {@code OutlineEmission} of {@code model.fsh}.
     *
     * @return whether it was asked, to be taken back with {@link #modelEmissionOff} after the draw
     */
    static boolean modelEmission(ShaderProgram program, OutlineGeometryStyle style)
    {
        float strength = EMISSION_STRENGTH * ((style.luminous() ? 1F : 0F) + Math.max(0F, style.glow()));

        if (!FramebufferEmission.filling() || strength <= 0F || !varies(style, false) || program != BBSShaders.getModel())
        {
            return false;
        }

        setFloat(program, "OutlineEmission", strength);
        FramebufferEmission.noteEmission();

        return true;
    }

    static void modelEmissionOff(ShaderProgram program)
    {
        setFloat(program, "OutlineEmission", 0F);
    }

    /** The own program writes no emission any more (see {@link #apply}): the layers that follow do not ask for it. */
    static void emissionOff(ShaderProgram program)
    {
        FramebufferEmission.outlineEmits(false);
        setFloat(program, "EmissionOut", 0F);
    }

    /** Tells the own program to write the radiance of a halo instead of the color of the outline. */
    static void capture(ShaderProgram program, boolean on)
    {
        setInt(program, "Capture", on ? 1 : 0);
    }

    /**
     * @return whether a luminous layer is given a fixed upward normal: only without a shader pack, where the own program ignores the normals anyway. Under a pack the layer keeps the real
     *         normals of its faces, as the shells of the model forms do (their normals are in the mesh), so every family lights its luminous outline the same way
     */
    static boolean upNormals(boolean luminous)
    {
        return luminous && !VanillaFormColorPass.usesPack();
    }

    /** Tells the own program whether the outline is lit like the model. */
    static void lit(ShaderProgram program, boolean lit)
    {
        setInt(program, "Lit", lit ? 1 : 0);
    }

    /** Tells the own program whether to discard what the mask of the silhouette of the body covers. */
    static void mask(ShaderProgram program, boolean on)
    {
        setInt(program, "UseMask", on ? 1 : 0);
        setFloat(program, "MaskedOpacity", 0F);
    }

    /**
     * How much of the outline of a layer shows over the body: 0 for one that goes around the form, 1 for one that goes around every cube (it needs no mask at all), and the opacity of the inner
     * lines in between. The program of a shader pack that was not patched (see {@link PackBodyMask}) cannot fade them, so there the value goes to the nearest end.
     */
    static float overBody(OutlineGeometryStyle style)
    {
        float over = style.perCube();

        if (over <= OutlinePerCube.AROUND_FORM || over >= OutlinePerCube.AROUND_CUBES || !VanillaFormColorPass.usesPack() || PackBodyMask.supports(BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)))
        {
            return over;
        }

        return Math.round(over);
    }

    /** @return whether the inner lines of a layer are between the two ends, which is the only case that needs the mask and a pass of the depth before the color */
    static boolean fades(OutlineGeometryStyle style)
    {
        float over = overBody(style);

        return over > 0F && over < 1F;
    }

    /** The mask of the program of a shader pack that is hiding the shell being drawn (see {@link #groupMask}), or {@code null}. */
    private static PackBodyMask packMask;
    /** How much of the layer being drawn shows over the bodies of its group (see {@link #overBody}). */
    private static float layerOver;

    /** Runs the draw of a layer of a flat form, whose pieces are cut by the group of the form one by one (see {@link #groupMask}), with what the layer shows over the bodies. */
    static void layer(OutlineGeometryStyle style, Runnable draw)
    {
        float previous = layerOver;

        layerOver = overBody(style);

        try
        {
            draw.run();
        }
        finally
        {
            layerOver = previous;
        }
    }

    /**
     * Hides what the silhouette of the group of forms the draw belongs to covers (see {@link OutlineGroupShells}): the shell of a flat form discards its fragments where any body
     * of the group is. The own program of the outline reads it as it reads the silhouette of a mob; the program of a shader pack reads it where it was patched for it (see
     * {@link PackBodyMask}), and where it was not the shell is hidden by the depth only. A layer that goes around every cube is cut by nothing (see {@link #layer}).
     *
     * @return whether the mask was set, to be taken off with {@link #groupMaskOff} after the draw
     */
    static boolean groupMask(ShaderProgram program)
    {
        if (layerOver >= 1F)
        {
            return false;
        }

        OutlineCut cut = OutlineCut.of(OutlineGroupShells.premask(), layerOver);

        if (cut.isNone())
        {
            return false;
        }

        if (program.getUniform("UseMask") != null)
        {
            cut.apply(program);

            return true;
        }

        packMask = cut.pack(program, 0);

        return packMask != null;
    }

    /**
     * Makes the silhouette of the group of forms a flat form belongs to, when some layer needs it: making it draws other forms, which leave the program and the textures of the draw it interrupts
     * changed, so it is made before a draw starts.
     */
    static void prepareGroup(List<OutlineGeometryLayer> layers)
    {
        if (OutlineGroupShells.usesPremask() && layers.stream().anyMatch((layer) -> overBody(layer.style()) < 1F))
        {
            OutlineGroupShells.premask();
        }
    }

    /** @return how the group of forms a flat form belongs to cuts the glint over one of its layers */
    static OutlineCut groupCut(OutlineGeometryStyle style)
    {
        float over = overBody(style);

        return over >= 1F ? OutlineCut.NONE : OutlineCut.of(OutlineGroupShells.premask(), over);
    }

    static void groupMaskOff(ShaderProgram program)
    {
        if (packMask != null)
        {
            packMask.close();
            packMask = null;

            return;
        }

        RenderSystem.setShaderTexture(3, 0);
        mask(program, false);
    }

    /**
     * Tells the programs of the outline whether the UV of what is drawn next is the plain one of a mesh. In the shells of the cubes the U carries the side of the cube on top of the one of the
     * texture, which is between 0 and 1; the one of a mesh often goes past it, as its texture repeats.
     */
    static void plainUv(boolean plain)
    {
        for (ShaderProgram program : new ShaderProgram[] {BBSShaders.getOutlineGeometry(), BBSShaders.getOutlineGeometryCapture()})
        {
            if (program != null)
            {
                setInt(program, "PlainUv", plain ? 1 : 0);
            }
        }
    }

    /** The program reads no texture at all (a mob, whose shell is not textured yet). */
    static void noTexture(ShaderProgram program)
    {
        mask(program, false);
        setInt(program, "TextureMode", 0);
        setInt(program, "TextureAlpha", 0);
    }

    /** The program leaves out the transparent texels of the texture (and combines nothing). */
    static void clip(ShaderProgram program)
    {
        setInt(program, "TextureMode", 0);
        setInt(program, "TextureAlpha", 1);
    }

    /** The program reads the texture only to leave out its transparent texels: the silhouette of a flat form, grown by the width. */
    static void silhouette(ShaderProgram program)
    {
        mask(program, false);
        setInt(program, "TextureMode", 0);
        setInt(program, "TextureAlpha", 1);
    }

    /**
     * The same for a textured outline: the texture carries the color of the image past its edge, and the program combines it with the color as the style
     * says (the transparent texels are left out in every mode).
     */
    static void silhouette(ShaderProgram program, OutlineGeometryStyle style)
    {
        mask(program, false);
        setInt(program, "TextureMode", style.textureMode().ordinal());
        setFloat(program, "TextureMix", style.textureMix());
        setInt(program, "TextureAlpha", 1);
    }

    /**
     * Tells the own program how to read the texture that is bound.
     *
     * @param available whether a texture is bound (the style names one, or the form has one)
     * @param depth     the depth pass only needs to leave out the transparent texels, it never combines colors
     */
    static void texture(ShaderProgram program, OutlineGeometryStyle style, boolean available, boolean depth)
    {
        boolean combine = available && !depth && style.textureMode() != OutlineTextureMode.REPLACE;

        setInt(program, "TextureMode", combine ? style.textureMode().ordinal() : 0);
        setFloat(program, "TextureMix", style.textureMix());
        setInt(program, "TextureAlpha", available && style.alphaMask() ? 1 : 0);
    }

    /** The strength of the emission an outline layer writes with its own colors, per unit of its luminous base (1) and of its glow: the same as the flat redraw of a layer of one color gives, so a gradient blooms as much as a solid color (it was this way when the bloom of the billboards worked). */
    private static final float EMISSION_STRENGTH = 1F;

    /**
     * @param opacity       the opacity of the form, which the alpha of the style is multiplied by
     * @param groupToModel  the matrix that takes a position of the geometry to the space of the form, read only with the
     *                      gradient of the rainbow; {@code null} when the geometry has no such space (a mob), and then the
     *                      rainbow has no gradient; the Gradient mode needs it too
     * @param bounds        the box of the form, which the coordinate of the gradient is measured in; {@code null} like the matrix
     * @return the color (red, green, blue, alpha) the vertices of the layer carry, or {@code null} when the layer draws nothing
     */
    static float[] apply(ShaderProgram program, OutlineGeometryStyle style, float opacity, Supplier<Matrix4f> groupToModel, ColorBounds bounds)
    {
        boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
        boolean rainbow = style.mode() == OutlineGeometryColorMode.RAINBOW;

        /* Inside a framebuffer form a luminous layer whose color varies over the model writes its own colors as emission (see FramebufferEmission#outlineEmits) */
        emission(program, style);

        /* A geometry with no space of the form (a mob) has no gradient: it takes the first color */
        OutlineGradient spread = groupToModel != null && bounds != null ? style.asGradient(clock(style)) : null;
        boolean colored = spread != null;

        setInt(program, "Mode", faces ? 1 : colored ? 3 : rainbow ? 2 : 0);

        if (colored)
        {
            /* The colors are the gradient's, with their alphas; the opacity of the form is the alpha of the draw */
            if (!spread.isVisible() || opacity <= 0F)
            {
                return null;
            }

            OutlineGradientPaint.upload(program, spread, bounds, groupToModel.get());

            return new float[] {1F, 1F, 1F, opacity};
        }

        if (rainbow)
        {
            /* The rainbow has the color of the shader; the alpha of the main color and the opacity of the form are the draw's */
            float alpha = (style.color() >>> 24) / 255F * opacity;

            if (alpha <= 0F)
            {
                return null;
            }

            boolean gradient = style.rainbowGradient() && groupToModel != null;

            /* The frame of the modifier (it stops when the timeline does and an export is the same every time), or the real clock */
            setFloat(program, "Seconds", style.deterministic() ? style.tick() / 20F : RenderClock.measuringTimeMs() / 1000F);
            setQuad(program, "Rainbow", style.rainbowSpeed(), style.rainbowScale(), gradient ? 1F : 0F, (float) (style.rainbowPhase() - Math.floor(style.rainbowPhase())));

            if (gradient)
            {
                setMatrix(program, "GroupToModel", groupToModel.get());
            }

            return new float[] {1F, 1F, 1F, alpha};
        }

        if (faces)
        {
            /* The sides carry their own colors; the opacity of the form is the alpha of the draw */
            for (OutlineFace face : OutlineFace.values())
            {
                int argb = style.faces().get(face);

                setColor(program, "FaceColor" + face.ordinal(), (argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, (argb >>> 24) / 255F);
            }

            return new float[] {1F, 1F, 1F, opacity};
        }

        int argb = style.baseColor();
        float alpha = (argb >>> 24) / 255F * opacity;

        return alpha <= 0F ? null : new float[] {(argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F, (argb & 255) / 255F, alpha};
    }

    /**
     * Returns the vanilla entity shader program of a shader pack for a shell pass: cutout when every drawn layer is opaque
     * (or when writing depth only), so packs with {@code gbuffers_entities_translucent} still discard transparent silhouette
     * texels instead of rendering the full cube; translucent only when a layer actually requires partial alpha.
     */
    static ShaderProgram packProgram(boolean opaque)
    {
        if (opaque)
        {
            ShaderProgram cutout = BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ENTITY_CUTOUT);

            if (cutout != null)
            {
                return cutout;
            }
        }

        return BBSShaders.program(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL);
    }

    /** @return whether a layer drawn at the given opacity is fully opaque on every visible part */
    static boolean isOpaque(OutlineGeometryStyle style, float opacity)
    {
        if (opacity < 0.999F)
        {
            return false;
        }

        if (style.mode() == OutlineGeometryColorMode.FACES)
        {
            for (OutlineFace face : OutlineFace.values())
            {
                int alpha = style.faces().get(face) >>> 24;

                if (alpha > 0 && alpha < 255)
                {
                    return false;
                }
            }

            return true;
        }

        if (style.mode() == OutlineGeometryColorMode.GRADIENT)
        {
            for (OutlineGradient.Stop stop : style.gradient().stops())
            {
                if ((stop.argb() >>> 24) < 255)
                {
                    return false;
                }
            }

            return true;
        }

        return (style.baseColor() >>> 24) >= 255;
    }

    /** @return whether every layer in the list is fully opaque at the given opacity */
    static boolean isOpaque(List<OutlineGeometryLayer> layers, float opacity)
    {
        if (opacity < 0.999F)
        {
            return false;
        }

        for (OutlineGeometryLayer layer : layers)
        {
            if (!isOpaque(layer.style(), opacity))
            {
                return false;
            }
        }

        return true;
    }

    /** @return whether every accepted layer in the table is fully opaque at the given opacity */
    static boolean isOpaque(OutlineGeometryTable table, float opacity, Predicate<OutlineGeometryStyle> only)
    {
        if (opacity < 0.999F)
        {
            return false;
        }

        return !table.hasStyle((style) -> (only == null || only.test(style)) && !isOpaque(style, opacity));
    }

    private static void setInt(ShaderProgram program, String name, int value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void setFloat(ShaderProgram program, String name, float value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void setQuad(ShaderProgram program, String name, float x, float y, float z, float w)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(x, y, z, w);
        }
    }

    private static void setMatrix(ShaderProgram program, String name, Matrix4f matrix)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(matrix);
        }
    }

    private static void setColor(ShaderProgram program, String name, float r, float g, float b, float a)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(r, g, b, a);
        }
    }
}
