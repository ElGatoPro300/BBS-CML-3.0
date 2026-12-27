package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelOuterLayers;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

public class CubicVAORenderer extends CubicCubeRenderer
{
    private ShaderProgram program;
    private ModelInstance model;
    /* Which pieces are drawn: the outer layers, everything else, or all of them when there are no layers */
    private ModelOuterLayers layers;
    private boolean outer;
    /* Whether the program leaves out the holes of the limbs by itself */
    private final boolean holes;

    public CubicVAORenderer(ShaderProgram program, ModelInstance model, int light, int overlay, StencilMap stencilMap, ShapeKeys shapeKeys)
    {
        super(light, overlay, stencilMap, shapeKeys);

        this.program = program;
        this.model = model;
        this.holes = program != null && program.getFormat() != VertexFormats.POSITION_TEXTURE && HoleScope.supports(program);
    }

    /** Restricts the next draws to the outer layers of the model, or to what is not one. */
    public void setPass(ModelOuterLayers layers, boolean outer)
    {
        this.layers = layers;
        this.outer = outer;
    }

    @Override
    public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
    {
        ModelVAO modelVAO = group.visible ? this.model.getDrawVao(group, this.holes) : null;

        if (modelVAO != null)
        {
            float r = this.r * group.color.r;
            float g = this.g * group.color.g;
            float b = this.b * group.color.b;
            float a = this.a * group.color.a;
            int light = this.light;

            if (this.stencilMap != null)
            {
                light = this.stencilMap.increment ? group.index : 0;
            }
            else
            {
                int u = (int) Lerps.lerp(light & '\uffff', LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, MathUtils.clamp(group.lighting, 0F, 1F));
                int v = light >> 16 & '\uffff';

                light = u | v << 16;
            }

            int lit = light;

            /* An outline around every cube: the limb goes into the mask cube by cube */
            if (OutlineCubeMarking.active() && OutlineCubeMarking.limb(group, modelVAO, (first, count) -> ModelVAORenderer.renderRange(this.program, modelVAO, stack, r, g, b, a, lit, this.overlay, first, count)))
            {
                return false;
            }

            boolean[] pieces = this.layers == null ? null : this.layers.of(group);

            if (pieces != null && pieces.length == modelVAO.getPieceCount() && group.piece < 0 && group.order == null)
            {
                GlintModelPass.fadedByLimb(group.color.a, () -> this.renderPieces(modelVAO, pieces, stack, r, g, b, a, lit));

                return false;
            }

            /* A limb with no layer of its own goes with the base */
            if (this.layers != null && this.outer)
            {
                return false;
            }

            int[] order = group.order;

            if (order != null && order.length == modelVAO.getPieceCount())
            {
                GlintModelPass.fadedByLimb(group.color.a, () -> ModelVAORenderer.renderOrdered(this.program, modelVAO, stack, r, g, b, a, lit, this.overlay, order));

                return false;
            }

            GlintModelPass.fadedByLimb(group.color.a, () -> ModelVAORenderer.render(this.program, modelVAO, stack, r, g, b, a, lit, this.overlay, group.piece));
        }

        return false;
    }

    /** Draws the pieces of the pass that is running, the ones that follow each other in one draw. */
    private void renderPieces(ModelVAO limb, boolean[] pieces, MatrixStack stack, float r, float g, float b, float a, int light)
    {
        int first = 0;

        for (int i = 0; i < pieces.length; i++)
        {
            if (i + 1 < pieces.length && pieces[i + 1] == pieces[i])
            {
                continue;
            }

            int end = limb.getPieceEnd(i);

            if (pieces[i] == this.outer && end > first)
            {
                ModelVAORenderer.renderRange(this.program, limb, stack, r, g, b, a, light, this.overlay, first, end - first);
            }

            first = end;
        }
    }
}
