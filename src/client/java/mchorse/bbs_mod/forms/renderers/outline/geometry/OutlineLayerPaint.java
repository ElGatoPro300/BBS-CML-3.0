package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.MaskedModelColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Paints one layer of an outline on a shell that something else draws: the color (solid, gradient, rainbow, the sides of the Faces mode), the image and its six modes, the two passes of
 * the modes that blend, the program of a shader pack (which only reads the color of the vertices, so the gradient and the sides go there), the emission that the pack blooms, the
 * redraws of an effect and the glow. It knows nothing of what the shell is: the caller gives {@link ShellDraw} the geometry, and gets from {@link #vertices} what the vertices of
 * the draw in course have to carry. Shared by the shells of a cubic model and the hull of a mesh (a BOBJ model, a block, an item, a structure). Render thread only.
 */
final class OutlineLayerPaint
{
    /**
     * Draws one piece of geometry of a shell with a program. {@code faces} is the color of each side (four floats a side) to give the vertices instead of the one color, or {@code null}.
     */
    @FunctionalInterface
    interface ShellDraw
    {
        void draw(ShaderProgram program, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, float[] faces);
    }

    private final ShaderProgram program;
    /** Whether the program is the vanilla one of a shader pack: no uniforms of its own, so the color is the one of the vertices. */
    private final boolean pack;
    /** The box of the form, where the gradient is measured. */
    private final ColorBounds bounds;
    private final boolean color;
    /** The color an effect that redraws the form draws with, or {@code null} for the own passes of the outline. */
    private final Color tint;
    private final OutlineGeometryRenderer.Redraw redraw;
    /** The texture of the mask of the silhouette of the body the outline is hidden by, or 0. */
    private final int mask;
    private final int light;
    private final Link texture;
    /** The texture of the game the form draws with (an atlas), for the layers that read an image and have none of their own, or 0. */
    private final int gameTexture;
    /** The matrix of the form: what the stack holds before the transform of any group. */
    private final Matrix4f base;
    /** Whether the shells are the hull of a BOBJ mesh: it is the whole mesh pushed out, so no geometry cuts it to the texels of the image (a shell of cubes is cut by its geometry). */
    private final boolean hull;
    /** The images of the parts of the hull that do not have the texture of the form, or {@code null}. */
    private OutlineHullImages images;
    /** Whether the glow is the redraw of an effect of the form (the tint of the glow of the layer is not in it: the effect brings its own color). */
    private boolean effect;
    /** The gradient the VAO of the layer being drawn gives its vertices, or {@code null}; set by {@link #drawLayer} for the length of one draw. */
    private OutlineGradientPaint.Vertices vertices;
    /** How the body cuts the layer in course (see {@link OutlineCut}). */
    private OutlineCut cut = OutlineCut.NONE;
    /** Whether the draw in course is the second of a gradient that multiplies a texture (see {@link #drawLayer}): full light, and no boost. */
    private boolean multiplying;

    OutlineLayerPaint(ShaderProgram program, boolean pack, ColorBounds bounds, boolean color, Color tint, OutlineGeometryRenderer.Redraw redraw, int mask, int light, Link texture, int gameTexture, Matrix4f base, boolean hull)
    {
        this.program = program;
        this.pack = pack;
        this.bounds = bounds;
        this.color = color;
        this.tint = tint;
        this.redraw = redraw;
        this.mask = mask;
        this.light = light;
        this.texture = texture;
        this.gameTexture = gameTexture;
        this.base = base;
        this.hull = hull;
    }

    /** Sets the images of the parts of the hull, or {@code null} when all of it has the texture of the form. */
    void setImages(OutlineHullImages images)
    {
        this.images = images;
    }

    /** @return whether the layer cuts each part of the hull by an image of its own, and one of them has something to cut */
    private boolean cutsByImages(OutlineGeometryStyle style)
    {
        return this.images != null && style.alphaMask() && style.texture() == null && this.images.isTransparent();
    }

    /** Tells the images of the hull whether the draw has the silhouette of the texture of the form where they have to put their own. */
    private void silhouettes(boolean silhouettes)
    {
        if (this.images != null)
        {
            this.images.setSilhouettes(silhouettes);
        }
    }

    /** @return this painter, for the redraw of an effect of the form (a glow or a luminous paint that a mask or a limb restricts) */
    OutlineLayerPaint asEffect()
    {
        this.effect = true;

        return this;
    }

    /**
     * @return the silhouette the glow is cut by when the layer asks for the transparency, or 0: the one of the atlas (a texture of the game with transparent texels), or the one of the image of the
     *         layer for the hull of a BOBJ mesh, which is the whole mesh pushed out and is not cut to the texels by its geometry (the shells of cubes are): without it the redraw of the glow and
     *         of the luminous base painted the layers the image leaves empty (the invisible overlays of an emoticon), and their bloom stood out of the mesh
     */
    private int glowSilhouette(OutlineGeometryStyle style)
    {
        if (!style.alphaMask())
        {
            return 0;
        }

        if (this.gameTexture > 0 && style.texture() == null)
        {
            return OutlineSilhouette.ofGame(this.gameTexture);
        }

        Link image = this.hull ? this.imageOf(style) : null;

        return image == null ? 0 : OutlineSilhouette.of(image);
    }

    /** @return the gradient the geometry of the layer in course has to give its vertices, or {@code null} */
    OutlineGradientPaint.Vertices vertices()
    {
        return this.vertices;
    }

    /** The image the outline of a style reads: the one it names, or else the texture of the form; {@code null} when there is none. */
    private Link imageOf(OutlineGeometryStyle style)
    {
        return style.texture() != null ? style.texture() : this.texture;
    }

    /** @return whether the layer has an image to read: the one it names, the texture of the form or the texture of the game of a form that draws with one */
    private boolean hasImage(OutlineGeometryStyle style)
    {
        return this.imageOf(style) != null || this.gameTexture > 0 && style.texture() == null;
    }

    /**
     * Binds the image of the outline in the first slot. A shader pack only does what its vanilla program does, which
     * multiplies the image by the color of the vertices: the Replace mode (and a form with no image) gets the white one.
     */
    private void bindImage(OutlineGeometryStyle style)
    {
        Link image = this.imageOf(style);
        boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;

        if (image == null && this.gameTexture > 0 && style.texture() == null && (textured || (!this.pack && style.alphaMask())))
        {
            /* Only the transparency is asked of the atlas (the Replace mode): the silhouette of the atlas, the image the glow and a pack's color are cut by, so the color and the glow of a layer are
             * cut by the same texels. The atlas itself is sampled with its mipmaps, which at a distance average the texels a leaf leaves transparent with the opaque ones and cut the color
             * differently from the glow */
            int silhouette = !textured ? OutlineSilhouette.ofGame(this.gameTexture) : 0;

            ShaderDrawScope.setShaderTexture(0, silhouette != 0 ? silhouette : this.gameTexture);
        }
        else if (image != null && (textured || (!this.pack && style.alphaMask())))
        {
            BBSModClient.getTextures().bindTexture(image);
        }
        else if (this.pack)
        {
            /* White, or the silhouette of the image (white with its alpha) so the color is not drawn where the image is transparent */
            int silhouette = !style.alphaMask() ? 0 : image != null ? OutlineSilhouette.of(image) : style.texture() == null ? OutlineSilhouette.ofGame(this.gameTexture) : 0;

            if (silhouette != 0)
            {
                ShaderDrawScope.setShaderTexture(0, silhouette);
            }
            else
            {
                ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
        }
    }

    /**
     * @param meshed whether the geometry is a mesh, whose sides are in its vertices: the Faces mode then gives the vertices their
     *               colors with the own program too (the shader of the shells of cubes reads the side from the UV)
     */
    void drawLayer(MatrixStack stack, OutlineLayerPaint.ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
    {
        this.cut = OutlineCut.of(this.mask, OutlineGeometryPaint.overBody(style));
        OutlineGeometryPaint.plainUv(this.hull);

        /* The program of a shader pack or of an effect leaves out the fragments the body cuts; the one of the outline is told with the rest of the layer (see paintLayer). The mask by alpha of the glint
         * of a pack has the last texture unit, so the body goes in the one before */
        try (OutlineCut.Scope body = this.pack || this.tint != null ? this.cut.open(this.program, this.redraw == OutlineGeometryRenderer.Redraw.PLAIN ? 1 : 0) : null)
        {
            if (this.multipliesTexture(style))
            {
                this.drawMultiplied(stack, shell, meshed, style, inflate, opacity);
            }
            else if (this.blendsTexture(style))
            {
                this.drawBlended(stack, shell, meshed, style, inflate, opacity);
            }

            else
            {
                this.paintLayer(stack, shell, meshed, style, inflate, opacity);
            }
        }
        finally
        {
            this.vertices = null;
            this.cut = OutlineCut.NONE;
            OutlineGeometryPaint.plainUv(false);
        }
    }

    /**
     * @return whether the layer is a gradient that multiplies the texture of an outline through a program that reads one texture (the vanilla
     *         one of a shader pack, an effect): the gradient has no texture left to be drawn exactly, so it is drawn in a pass of its own
     */
    private boolean multipliesTexture(OutlineGeometryStyle style)
    {
        return this.color && (this.pack || this.tint != null) && this.redraw != OutlineGeometryRenderer.Redraw.PLAIN && this.redraw != OutlineGeometryRenderer.Redraw.GLOW
            && style.textureMode() == OutlineTextureMode.MULTIPLY && this.hasImage(style)
            && style.asGradient(OutlineGeometryPaint.clock(style)) != null;
    }

    /**
     * @return whether the texture of the layer adds to its color, screens it or mixes with it through a program that reads one texture (the
     *         vanilla one of a shader pack, an effect): the color is drawn, and the texture over it with the blending that does the operation
     */
    private boolean blendsTexture(OutlineGeometryStyle style)
    {
        OutlineTextureMode mode = style.textureMode();

        return this.color && (this.pack || this.tint != null) && this.redraw != OutlineGeometryRenderer.Redraw.PLAIN && this.redraw != OutlineGeometryRenderer.Redraw.GLOW
            && (mode == OutlineTextureMode.ADD || mode == OutlineTextureMode.SCREEN || mode == OutlineTextureMode.MIX) && this.hasImage(style);
    }

    /**
     * The color of the layer as it is without the texture, and then the texture drawn over it with the blending of the mode (the same
     * geometry and depth test): Add sums it, Screen is one minus the product of what is left of each, and Mix goes from the color to the
     * texture by the mix amount (a constant for the blending).
     */
    private void drawBlended(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
    {
        this.paintLayer(stack, shell, meshed, style.withoutTexture(), inflate, opacity);

        OutlineGlState saved = OutlineGlState.capture();
        int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
        float[] color = new float[4];

        GL11.glGetFloatv(0x8005, color);
        GlStateManager._enableBlend();

        if (style.textureMode() == OutlineTextureMode.ADD)
        {
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
        }
        else if (style.textureMode() == OutlineTextureMode.SCREEN)
        {
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE);
        }
        else
        {
            GL14.glBlendColor(0F, 0F, 0F, style.textureMix());
            GlStateManager._blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        }

        this.multiplying = true;

        try
        {
            this.paintLayer(stack, shell, meshed, style.textureOnly(), inflate, opacity);
        }
        finally
        {
            this.multiplying = false;
            saved.restore();
            GlStateManager._blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
            GL14.glBlendColor(color[0], color[1], color[2], color[3]);
        }
    }

    /**
     * The texture of the outline lit by the program as it is, and then the gradient multiplying it: the same geometry with the gradient as the
     * texture (exact for every pixel, as without the texture), the blending in multiply and the depth test of the first draw (the color pass writes no depth, so the test cannot ask for the same depth).
     */
    private void drawMultiplied(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
    {
        this.paintLayer(stack, shell, meshed, style.withoutColors(), inflate, opacity);

        OutlineGlState saved = OutlineGlState.capture();
        int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
        this.multiplying = true;

        try
        {
            this.paintLayer(stack, shell, meshed, style.onlyColors(), inflate, opacity);
        }
        finally
        {
            this.multiplying = false;
            saved.restore();
            GlStateManager._blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
        }
    }

    /**
     * The Gradient mode through a program that only reads the color of the vertices (a shader pack, an effect): the vertices of a cube
     * shell, and the ones of the hull of a BOBJ mesh, carry the color of their place along the gradient. A mob and anything the vertices cannot show take the first color.
     *
     * @return the colors to give, or {@code null} when the layer does not take this route
     */
    private OutlineGradientPaint.Vertices gradientVertices(MatrixStack stack, OutlineGeometryStyle style, float inflate, float opacity, boolean image)
    {
        OutlineGradient spread = style.asGradient(OutlineGeometryPaint.clock(style));

        if (!this.color || spread == null || !(this.pack || this.tint != null))
        {
            return null;
        }

        Matrix4f groupToModel = new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix());
        Vector4f row = OutlineGradientPaint.row(spread, grown(this.bounds, inflate), groupToModel);
        boolean imageOnly = image && style.textureMode() == OutlineTextureMode.TEXTURE;

        /* The gradient as the texture takes the place of the image: the transparent texels are left out by the geometry of the shell, which is
         * not made over them (see OutlineShellClip), so the texture does not need to discard them */
        boolean byTexture = !(image && style.textureMode() != OutlineTextureMode.REPLACE);

        /* The gradient as the texture would take the place of the silhouette of the atlas, which is what a shader pack cuts the outline to the texels by: the geometry of a hull is not cut
         * (a shell of cubes is), so the gradient goes by the color of the vertices there and the silhouette stays bound */
        if (byTexture && this.pack && this.gameTexture > 0 && style.alphaMask() && style.texture() == null && OutlineSilhouette.ofGame(this.gameTexture) != 0)
        {
            byTexture = false;
        }

        /* The same for the hull of a BOBJ mesh, whose image is a texture of its own and not the atlas of the game: with the gradient as the texture the silhouette of that image is not bound, and the
         * hull would be painted over every layer the image leaves empty (the invisible overlay layers, the hoods) */
        Link silhouetteImage = this.imageOf(style);

        if (byTexture && this.pack && this.hull && (this.cutsByImages(style) || style.alphaMask() && silhouetteImage != null && OutlineSilhouette.of(silhouetteImage) != 0))
        {
            byTexture = false;
        }

        return new OutlineGradientPaint.Vertices(spread, row, opacity, this.tint == null ? 1F : this.tint.r, this.tint == null ? 1F : this.tint.g, this.tint == null ? 1F : this.tint.b, imageOnly, byTexture);
    }

    /** The box of the form grown by the width of a layer (model pixels), so the coordinate of the gradient covers the whole of the outline. */
    private static ColorBounds grown(ColorBounds bounds, float inflate)
    {
        double by = inflate / 16D;
        /* A little more: the top and the bottom of the shell stand at exactly 1 and 0, where the colors repeat, so the first color would show
         * on one of them (and the texture of the gradient would blend its two ends there) */
        double along = by + bounds.sizeY() * 0.004D;

        return new ColorBounds(bounds.minX() - by, bounds.minY() - along, bounds.minZ() - by, bounds.maxX() + by, bounds.maxY() + along, bounds.maxZ() + by);
    }

    private void paintLayer(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
    {
        float[] color = {1F, 1F, 1F, 1F};
        float[] faces = null;
        boolean image = this.hasImage(style);

        this.silhouettes(false);

        /* An effect that brings its own textures (the glint) keeps them: the shell gives it the opacity of the layer and nothing else */
        if (this.redraw == OutlineGeometryRenderer.Redraw.PLAIN)
        {
            float[] faded = OutlineGeometryPaint.flat(style, opacity, false);

            if (faded != null)
            {
                shell.draw(this.program, stack, this.tint.r, this.tint.g, this.tint.b, faded[3], this.light, OverlayTexture.DEFAULT_UV, null);
            }

            return;
        }

        /* The glow: the color of the layer (the sides, in the Faces mode) times the tint, which carries the brightness, at full light, on the
         * white image: the glow of the outline is of the color of the outline */
        if (this.redraw == OutlineGeometryRenderer.Redraw.GLOW)
        {
            float tr = this.tint.r * (this.effect ? 1F : (style.glowTint() >> 16 & 255) / 255F);
            float tg = this.tint.g * (this.effect ? 1F : (style.glowTint() >> 8 & 255) / 255F);
            float tb = this.tint.b * (this.effect ? 1F : (style.glowTint() & 255) / 255F);
            /* The glow leaves out the texels the texture leaves transparent, as the color does: the silhouette (white with the alpha of the atlas) is the image of the draw */
            int cut = this.glowSilhouette(style);
            boolean cutsByImages = this.cutsByImages(style);

            this.silhouettes(cutsByImages);


            ShaderProgram capture = this.program == BBSShaders.getGlowCapture() && OutlineGeometryPaint.varies(style, meshed) ? BBSShaders.getOutlineGeometryCapture() : null;

            /* The capture of the halo of a layer whose color varies: the own program, so the halo has the color of each fragment */
            if (capture != null)
            {
                float[] own = OutlineGeometryPaint.apply(capture, style, opacity, () -> new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()), this.bounds);

                if (own != null)
                {
                    OutlineGeometryPaint.noTexture(capture);

                    if (cut != 0 || cutsByImages)
                    {
                        OutlineGeometryPaint.clip(capture);
                    }

                    this.cut.apply(capture);
                    OutlineGeometryPaint.lit(capture, false);
                    OutlineGeometryPaint.capture(capture, true);

                    if (cut != 0)
                    {
                        ShaderDrawScope.setShaderTexture(0, cut);
                    }
                    else
                    {
                        ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
                    }

                    try
                    {
                        shell.draw(capture, stack, own[0] * tr, own[1] * tg, own[2] * tb, own[3], LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, null);
                    }
                    finally
                    {
                        OutlineGeometryPaint.capture(capture, false);
                        OutlineCut.NONE.apply(capture);
                    }
                }

                return;
            }

            float[] visible = OutlineGeometryPaint.flat(style, opacity, false);
            float[] sides = style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, opacity, false) : null;

            if (visible != null || sides != null)
            {
                if (sides != null)
                {
                    for (int side = 0; side < sides.length; side += 4)
                    {
                        sides[side] *= tr;
                        sides[side + 1] *= tg;
                        sides[side + 2] *= tb;
                    }
                }

                if (cut != 0)
                {
                    ShaderDrawScope.setShaderTexture(0, cut);
                }
                else
                {
                    ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
                }

                shell.draw(this.program, stack, (sides != null ? 1F : visible[0]) * tr, (sides != null ? 1F : visible[1]) * tg, (sides != null ? 1F : visible[2]) * tb, sides != null ? opacity : visible[3], LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, sides);
            }

            return;
        }

        this.bindImage(style);
        this.silhouettes(this.pack && style.textureMode() == OutlineTextureMode.REPLACE && this.cutsByImages(style));
        this.vertices = this.gradientVertices(stack, style, inflate, opacity, image);
        boolean ownColors = false;

        /* The Faces mode through a program that only reads the color of the vertices: the vertices carry the color of their side */
        if (this.color && style.mode() == OutlineGeometryColorMode.FACES && (this.pack || this.tint != null || meshed))
        {
            faces = OutlineGeometryPaint.sides(style, opacity, image);

            if (faces == null)
            {
                return;
            }

            OutlineGeometryPaint.plain(this.program);

            /* The own program draws the sides of a mesh (the hull of a BOBJ model) from the colors of its vertices: inside a framebuffer form it writes those colors as emission too, as it does
             * with the colors it paints itself (see OutlineGeometryPaint#emission) */
            if (!this.pack && this.tint == null)
            {
                OutlineGeometryPaint.emission(this.program, style);
                ownColors = true;
            }
        }
        else if (this.vertices != null)
        {
            if (!this.vertices.gradient().isVisible() || opacity <= 0F)
            {
                return;
            }

            OutlineGeometryPaint.plain(this.program);

            /* The coordinate in the UV and the gradient as the image: the color of each pixel, not an interpolation between vertices */
            if (this.vertices.byTexture())
            {
                ShaderDrawScope.setShaderTexture(0, OutlineGradientTexture.of(this.vertices.gradient()));
                color = new float[] {1F, 1F, 1F, opacity};
            }
        }
        else if (this.color)
        {
            color = this.pack
                ? OutlineGeometryPaint.flat(style, opacity, image)
                : OutlineGeometryPaint.apply(this.program, style, opacity, () -> new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()), grown(this.bounds, inflate));
            /* The own program was painted for this layer: inside a framebuffer form it may write its own colors as emission (see OutlineGeometryPaint#emission) */
            ownColors = !this.pack;

            if (color == null)
            {
                OutlineGeometryPaint.emissionOff(this.program);

                return;
            }
        }
        else
        {
            OutlineGeometryPaint.plain(this.program);
        }

        /* An effect that redraws the form: the color of the layer times its tint, through the program of the effect */
        if (this.tint != null)
        {
            /* In the first draw a luminous layer ignores the light of the form, as its own pass does */
            int lit = this.redraw == OutlineGeometryRenderer.Redraw.FIRST && style.luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : this.light;

            if (faces != null)
            {
                for (int side = 0; side < faces.length; side += 4)
                {
                    faces[side] *= this.tint.r;
                    faces[side + 1] *= this.tint.g;
                    faces[side + 2] *= this.tint.b;
                }
            }

            float[] shown = {color[0] * this.tint.r, color[1] * this.tint.g, color[2] * this.tint.b, color[3]};

            /* Inside a framebuffer form the program of the model writes the colors of a layer that varies over the model as its emission (the own program of the outline, which does it otherwise,
             * does not draw the shells of a form with a color effect) */
            boolean emits = this.redraw == OutlineGeometryRenderer.Redraw.FIRST && OutlineGeometryPaint.modelEmission(this.program, style);

            try
            {
                /* The program of the model lights what it draws (the shade of the side and the lightmap): a luminous layer is drawn in it without both, as in its own program */
                /* (the flag of the shell says it is the one for a program that only reads the color of the vertices, which the redraws always ask for: whether there is a pack is the other question) */
                if (style.luminous() && !VanillaFormColorPass.usesPack())
                {
                    float[] sides = faces;

                    BBSRendering.runFramebufferContentUnlit(() -> shell.draw(this.program, stack, shown[0], shown[1], shown[2], shown[3], lit, OverlayTexture.DEFAULT_UV, sides));

                    return;
                }

                /* Under a pack the first draw of a form with a tint, a paint or a grade carries the outline through the program of the pack, which would shade it by its normals and leave it darker than the
                 * outline of a form with no such effect (the own pass gives it the emission boost): the layer gets the same boost, and the tint of the glow, here too */
                float emission = this.redraw == OutlineGeometryRenderer.Redraw.FIRST && VanillaFormColorPass.usesPack() ? OutlineGeometryRenderer.emissionOf(style, opacity) : 0F;
                boolean boosted = emission > 0F && PackEmission.supports(this.program);

                if (boosted && faces == null && (this.vertices == null || this.vertices.byTexture()))
                {
                    shown[0] *= (style.glowTint() >> 16 & 255) / 255F;
                    shown[1] *= (style.glowTint() >> 8 & 255) / 255F;
                    shown[2] *= (style.glowTint() & 255) / 255F;
                }

                try (PackEmission boost = boosted ? new PackEmission(this.program, emission) : null)
                {
                    shell.draw(this.program, stack, shown[0], shown[1], shown[2], shown[3], lit, OverlayTexture.DEFAULT_UV, faces);
                }
            }
            finally
            {
                if (emits)
                {
                    OutlineGeometryPaint.modelEmissionOff(this.program);
                }
            }

            return;
        }

        if (!this.pack)
        {
            OutlineGeometryPaint.texture(this.program, style, image, !this.color);
            /* The depth pass never needs the light */
            OutlineGeometryPaint.lit(this.program, this.color && !style.luminous());
            this.cut.apply(this.program);
        }

        int light = this.color && !style.luminous() && !this.multiplying ? this.light : LightmapTextureManager.MAX_LIGHT_COORDINATE;

        /* Luminous under a shader pack: the redraw of the luminous paint of the color modifiers, if the program of the pack takes it;
         * a textured outline keeps the texture instead, since that redraw is one flat color */
        /* The emission boost: the pack blooms the layer in its color (the program takes the uniform only if an adapter patched it) */
        /* The boost follows the opacity of the layer: a luminous outline that fades with the form keeps its brightness otherwise (the pack adds the emission to the light of the pixel, which blends with
         * the alpha but saturates), and it looked almost opaque down to the opacity where the route after the frame, with no boost, takes over */
        float emission = this.pack && this.color ? OutlineGeometryRenderer.emissionOf(style, opacity) : 0F;
        boolean boosted = emission > 0F && PackEmission.supports(this.program);

        if (this.pack && this.color && faces == null && this.vertices == null && !boosted && style.luminous() && !(image && style.textureMode() != OutlineTextureMode.REPLACE) && MaskedModelColorPass.supportsRedraw(this.program))
        {
            SurfaceColor paint = new SurfaceColor(color[0], color[1], color[2], 1F, SpatialColorMask.DISABLED);
            MatrixStack root = new MatrixStack();
            float alpha = color[3];

            root.peek().getPositionMatrix().set(this.base);
            MaskedModelColorPass.renderSurface(paint, 3, ColorPassPlan.EMPTY, null, root, () -> this.program, ColorShaders.ENTITY, (selected) ->
                shell.draw(selected.get(), stack, 1F, 1F, 1F, alpha, light, OverlayTexture.DEFAULT_UV, null));

            return;
        }

        try (PackEmission boost = boosted ? new PackEmission(this.program, emission) : null)
        {
            /* With the bloom of the pack the glow is the color of what is drawn: the tint of the glow tints the outline too */
            float scale = boosted && (this.vertices == null || this.vertices.byTexture()) && faces == null ? 1F : 0F;
            float tr = scale == 0F ? 1F : (style.glowTint() >> 16 & 255) / 255F;
            float tg = scale == 0F ? 1F : (style.glowTint() >> 8 & 255) / 255F;
            float tb = scale == 0F ? 1F : (style.glowTint() & 255) / 255F;

            /* Only a layer the own program was painted for writes its colors as emission; the depth pass and the plain draws write none (the flag of an earlier layer must not reach them) */
            if (!ownColors)
            {
                OutlineGeometryPaint.emissionOff(this.program);
            }

            try
            {
                shell.draw(this.program, stack, color[0] * tr, color[1] * tg, color[2] * tb, color[3], light, OverlayTexture.DEFAULT_UV, faces);
            }
            finally
            {
                /* The emission belongs to this draw alone: the depth pass of the shells, drawn after the body, took it and painted the outline white in the emission of a framebuffer form (section 18 of the blueprint) */
                OutlineGeometryPaint.emissionOff(this.program);
            }
        }
    }
}
