package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The glint over the forms made of blocks (a structure, a block) drawn by vertex consumers with the atlas of the blocks. A style that reads the UV of the model goes through the glint layer of vanilla, as the other
 * forms drawn by vertex consumers do (each face of the atlas has its own piece of the pattern). A style that reads the space
 * of the form is drawn with the own program of the glint, the one of the models, so the pattern is one continuous mask over
 * the whole form instead of restarting on each face of the atlas. A shader pack draws the program of its own, which only reads the
 * UV, so there every style takes the layer of vanilla.
 */
public final class GlintAtlasPass
{
    private GlintAtlasPass()
    {}

    /**
     * @param root    the stack of the form before any block moves it: the origin of the space of the form
     * @param soft    whether the form writes no depth (it is drawn by the soft queues)
     * @param light   the light of the form
     * @param vanilla draws the structure again through the provider of {@link FormUtilsClient#getProvider()} and flushes it
     * @param own     draws the structure again with the layers it asks for, flushes it, and runs {@code setup} after each
     *                layer starts to draw (to put the textures and the normals the own program needs)
     */
    public static void render(GlintTable table, float opacity, MatrixStack root, boolean soft, int light, Runnable vanilla, OwnDraw own)
    {
        if (table == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();
        int atlas = MinecraftClient.getInstance().getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE).getGlId();

        for (GlintStyle style : table.formStyles())
        {
            GlintStyle faded = style.faded(opacity);

            if (!faded.isVisible())
            {
                continue;
            }

            if (GlintModelPass.hasOwnProgram())
            {
                GlintModelPass.layer(faded, GlintFamily.ENTITY, opacity, root, atlas, light, (program, color, illumination) ->
                {
                    int glint = GlintModelPass.textureId(faded, GlintFamily.ENTITY);

                    own.draw(program.get(), faded, glint, atlas);
                });
            }
            else
            {
                /* The entity layer is pulled toward the camera (view offset), so an equal depth test would never pass: less-or-equal */
                redrawVanilla(provider, faded, atlas, root, vanilla);
            }
        }
    }

    /**
     * The glint with the layer of vanilla, which a shader pack replaces by its own and which only reads the UV. The Form mapping is
     * given to it as the UV (see {@link GlintFormUvConsumer}); the UV mapping gets the size of {@link #uvScaled}.
     */
    private static void redrawVanilla(CustomVertexConsumerProvider provider, GlintStyle style, int atlas, MatrixStack root, Runnable vanilla)
    {
        /* The glint program of the pack, when the patch of GlintAlphaMask reached it, cuts the texels the atlas leaves transparent (the glint layer that replaces each layer of the blocks
         * carries its texture, and draws the faces that look at the viewer only) and makes the Form mapping itself, so the UV of the vertices stays the texel. Where it did not, the
         * glint is the one of the pack, and the Form mapping is the UV the consumer writes */
        boolean shader = GlintAlphaMask.supports(GlintAlphaMask.programOf(GlintFamily.ENTITY));

        if (style.mapping() != GlintMapping.FORM)
        {
            GlintContext.run(uvScaled(style, atlas), () -> GlintLayers.withMasks(() -> GlintVanillaPass.redraw(provider, GlintFamily.ENTITY, true, vanilla)));

            return;
        }

        Matrix4f toForm = new Matrix4f(root.peek().getPositionMatrix());
        Matrix3f normalToForm = new Matrix3f(root.peek().getNormalMatrix());

        if (Math.abs(toForm.determinant()) < 1.0E-8F || Math.abs(normalToForm.determinant()) < 1.0E-8F)
        {
            GlintContext.run(uvScaled(style, atlas), () -> GlintLayers.withMasks(() -> GlintVanillaPass.redraw(provider, GlintFamily.ENTITY, true, vanilla)));

            return;
        }

        toForm.invert();
        normalToForm.invert();

        if (!shader)
        {
            provider.setSubstitute((buffer) -> new GlintFormUvConsumer(buffer, toForm, normalToForm));
        }

        try
        {
            GlintContext.run(style, () -> GlintLayers.withMasks(() -> GlintAlphaMask.withFormMatrix(shader ? toForm : null, () -> GlintVanillaPass.redraw(provider, GlintFamily.ENTITY, true, vanilla))));
        }
        finally
        {
            if (!shader)
            {
                provider.setSubstitute(null);
            }
        }
    }

    private static GlintStyle uvScaled(GlintStyle style, int atlas)
    {
        return GlintUvScale.scaled(style, atlas);
    }

    /**
     * The glint of every whole-form style with the own program, for a form that draws vanilla layers with different textures (a mob):
     * the draw reads the mask from the texture each layer binds.
     *
     * @return {@code false} when the own program is not available (a shader pack draws the glint with the program of its own), and
     *         nothing was drawn: the form uses the layer of vanilla then
     */
    public static boolean renderOwn(GlintTable table, float opacity, MatrixStack root, int light, OwnDraw own)
    {
        return renderOwn(table, opacity, root, light, null, own);
    }

    /**
     * @param limbs runs a draw restricted to the limbs a layer names, for a form that can tell its limbs apart (a mob); with {@code null} the
     *              layers that name limbs are left out
     */
    public static boolean renderOwn(GlintTable table, float opacity, MatrixStack root, int light, BiConsumer<Set<String>, Runnable> limbs, OwnDraw own)
    {
        if (table == null || BBSRendering.isIrisShadowPass() || !GlintModelPass.hasOwnProgram())
        {
            return false;
        }

        for (GlintLayer layer : table.layers())
        {
            GlintStyle faded = layer.style().faded(opacity);

            if (!faded.isVisible() || (!layer.whole() && limbs == null))
            {
                continue;
            }

            GlintModelPass.layer(faded, GlintFamily.ENTITY, opacity, root, 0, light, (program, color, illumination) ->
            {
                Runnable draw = () -> own.draw(program.get(), faded, GlintModelPass.textureId(faded, GlintFamily.ENTITY), 0);

                if (layer.whole())
                {
                    draw.run();
                }
                else
                {
                    limbs.accept(layer.limbs(), draw);
                }
            });
        }

        return true;
    }

    /** The form drawn again with the own program of the glint. */
    @FunctionalInterface
    public interface OwnDraw
    {
        /**
         * @param program the own program of the glint
         * @param style   the style, whose blend the layer must not replace
         * @param glint   the id of the image of the glint, for the first sampler
         * @param mask    the id of the atlas of the blocks, for the second sampler (the glint stays on what the blocks draw)
         */
        void draw(ShaderProgram program, GlintStyle style, int glint, int mask);
    }

    /** Puts back what {@link #setup} changed, once the form is drawn. */
    public static void finish()
    {
        RenderSystem.polygonOffset(0F, 0F);
        RenderSystem.disablePolygonOffset();
    }

    /**
     * Puts the program, the images and the normals of the own program on a layer that starts to draw: the vertices of a
     * block form are already in the space of its stack, so the program takes the normals as they are.
     */
    public static void setup(ShaderProgram program, GlintStyle style, int glint, int mask)
    {
        /* The layer set its own state when it started (no blend, depth written): the glint is added over the blocks, not drawn over them */
        RenderSystem.enableBlend();
        GlintModelPass.blend(style.blend(), false);
        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        /* Back faces are culled as in the first draw: the glint layer draws both faces, and the far face of a block (a leaf cube, seen through the texels its near face leaves
         * transparent) is no face the blocks show, so the glint came out on it. The blocks and the structure have no flat part that is drawn from one side only (a cross of a plant
         * is two quads), so nothing is lost */
        RenderSystem.enableCull();
        /* The own program does not give the exact depth of the first draw: pulled toward the camera, so the glint of a face does not fight with the one of a face under it */
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-1F, -5F);
        RenderSystem.setShader(() -> program);
        RenderSystem.setShaderTexture(0, glint);
        RenderSystem.setShaderTexture(1, mask);

        if (program.getUniform("NormalMat") != null)
        {
            program.getUniform("NormalMat").set(new Matrix3f());
        }
    }
}
