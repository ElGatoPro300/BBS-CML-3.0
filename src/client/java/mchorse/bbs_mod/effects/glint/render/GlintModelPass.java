package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Set;
import java.util.function.Supplier;

/**
 * The enchantment glint over a model: the same pass vanilla draws over an enchanted item. The geometry of the form is
 * drawn again with the glint program of the game (a shader pack replaces it by its own, which is why the glint of a
 * pack glows or not as an enchanted item does there), the glint texture, the additive blend and the texture matrix of
 * the style, over what the form already drew. The program takes position and texture only, so the mesh is built in that
 * format. Every layer of the table is a pass, in stack order; a layer with the Limb scope draws only the limbs it names.
 *
 * <p>Like vanilla, the glint is limited to what the first draw wrote by a depth test of <b>equal</b>: the first draw
 * discards the transparent texels of the skin (the outer layer of a player skin, say) and writes no depth there, so
 * the glint does not appear on them. A form that is not fully opaque writes no depth to match, and uses less-or-equal
 * (as the soft armor does).</p>
 */
public final class GlintModelPass
{
    private GlintModelPass()
    {}

    /**
     * Draws the glints of the table.
     *
     * @param model   the model of the form (cubic or BOBJ), to restrict a layer to its limbs
     * @param opacity the opacity the form is drawn with, which fades the glint like the armor of a soft form
     * @param draw    draws the geometry with the program it is given (the textures of the form must not be bound by it)
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, Object model, ModelSurfaceColorPass.Draw draw)
    {
        if (table == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        for (GlintLayer layer : table.layers())
        {
            GlintStyle faded = layer.style().faded(opacity);

            if (!faded.isVisible())
            {
                continue;
            }

            if (layer.whole())
            {
                layer(faded, family, opacity, draw);
            }
            else
            {
                limbs(layer.limbs(), model, () -> layer(faded, family, opacity, draw));
            }
        }
    }

    /** Runs a draw restricted to the limbs a layer names: the groups of a cubic model, the bones of a BOBJ one. */
    private static void limbs(Set<String> limbs, Object model, Runnable draw)
    {
        if (model instanceof Model cubic)
        {
            ModelPoseSnapshot.capture(cubic.getAllGroups())
                .restrictVisible((group) -> limbs.contains(LimbTarget.boneId(group.id)))
                .during(draw);
        }
        else if (model instanceof BOBJModel bobj && bobj.getVao() != null)
        {
            BOBJModelVAO vao = bobj.getVao();
            boolean[] previous = vao.getBoneFilter();
            boolean[] bones = new boolean[bobj.getArmature().orderedBones.size()];

            for (BOBJBone bone : bobj.getArmature().orderedBones)
            {
                if (bone.index >= 0 && bone.index < bones.length && limbs.contains(LimbTarget.boneId(bone.name)))
                {
                    bones[bone.index] = true;
                }
            }

            try
            {
                vao.setBoneFilter(bones);
                draw.run();
            }
            finally
            {
                vao.setBoneFilter(previous);
            }
        }
    }

    private static void layer(GlintStyle style, GlintFamily family, float opacity, ModelSurfaceColorPass.Draw draw)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Matrix4f matrix = GlintUniforms.matrix(style, family);
        Identifier texture = family == GlintFamily.ITEM ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT;
        Supplier<ShaderProgram> program = family == GlintFamily.ITEM ? GameRenderer::getRenderTypeGlintProgram : GameRenderer::getRenderTypeArmorEntityGlintProgram;
        float previousAlpha = RenderSystem.getShaderGlintAlpha();
        float[] previousColor = RenderSystem.getShaderColor().clone();
        int tint = style.color();

        try (RenderPassState state = new RenderPassState())
        {
            client.getTextureManager().getTexture(texture).setFilter(true, false);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(SoftArmorPolicy.isSoft(opacity) ? GL11.GL_LEQUAL : GL11.GL_EQUAL);
            RenderSystem.disableCull();
            RenderSystem.setTextureMatrix(matrix);
            RenderSystem.setShaderGlintAlpha(GlintUniforms.strength(style));
            RenderSystem.setShaderColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, (tint >>> 24) / 255F);

            ModelSurfaceColorPass.redraw(() -> draw.render(program, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE), false);
        }
        finally
        {
            RenderSystem.resetTextureMatrix();
            RenderSystem.setShaderGlintAlpha(previousAlpha);
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
        }
    }
}
