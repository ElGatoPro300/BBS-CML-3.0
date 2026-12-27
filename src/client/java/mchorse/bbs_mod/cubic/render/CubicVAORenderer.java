package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelOuterLayers;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

public class CubicVAORenderer extends CubicCubeRenderer
{
    private RenderPipeline program;
    private ModelInstance model;
    private ShaderDrawScope drawScope;
    /* Which pieces are drawn: the outer layers, everything else, or all of them when there are no layers */
    private ModelOuterLayers layers;
    private boolean outer;

    public CubicVAORenderer(RenderPipeline program, ModelInstance model, int light, int overlay, StencilMap stencilMap, ShapeKeys shapeKeys)
    {
        super(light, overlay, stencilMap, shapeKeys);

        this.program = program;
        this.model = model;
    }

    public void setDrawScope(ShaderDrawScope drawScope)
    {
        this.drawScope = drawScope;
    }

    /** Restricts the next draws to the outer layers of the model, or to what is not one. */
    public void setPass(ModelOuterLayers layers, boolean outer)
    {
        this.layers = layers;
        this.outer = outer;
    }

    @Override
    public boolean renderGroup(BufferBuilder builder, PoseStack stack, ModelGroup group, Model model)
    {
        ModelVAO modelVAO = group.visible ? this.model.getDrawVao(group) : null;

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
                int u = (int) Lerps.lerp(light & '\uffff', LightTexture.FULL_BLOCK, MathUtils.clamp(group.lighting, 0F, 1F));
                int v = light >> 16 & '\uffff';

                light = u | v << 16;
            }

            int lit = light;

            /* An outline around every cube: the limb goes into the mask cube by cube */
            if (OutlineCubeMarking.active() && OutlineCubeMarking.limb(group, modelVAO, (first, count) -> this.drawRange(modelVAO, stack, r, g, b, a, lit, first, count)))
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
                GlintModelPass.fadedByLimb(group.color.a, () ->
                {
                    if (this.moveScope(stack))
                    {
                        modelVAO.renderOrdered(this.drawFormat(), r, g, b, a, lit, this.overlay, order);
                    }
                    else
                    {
                        ModelVAORenderer.renderOrdered(this.program, modelVAO, stack, r, g, b, a, lit, this.overlay, order);
                    }
                });

                return false;
            }

            GlintModelPass.fadedByLimb(group.color.a, () ->
            {
                if (this.moveScope(stack))
                {
                    modelVAO.render(this.drawFormat(), r, g, b, a, lit, this.overlay, group.piece);
                }
                else
                {
                    ModelVAORenderer.render(this.program, modelVAO, stack, r, g, b, a, lit, this.overlay, group.piece);
                }
            });
        }

        return false;
    }

    /** @return the format of the vertices for the program of the scope the draw shares */
    private VertexFormat drawFormat()
    {
        RenderPipeline pipeline = this.program != null ? BBSShaders.pipelineOf(this.program) : ShaderDrawScope.getCurrentPipeline();

        return pipeline != null ? pipeline.getVertexFormatBinding(0) : DefaultVertexFormat.ENTITY;
    }

    /** Takes the scope the draws share, when there is one, to where the limb is. */
    private boolean moveScope(PoseStack stack)
    {
        if (this.drawScope == null)
        {
            return false;
        }

        this.drawScope.updateModelView(new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.last().pose()));
        ModelVAORenderer.setupUniforms(stack);

        return true;
    }

    /** Draws a run of vertices of a limb, in the scope the draw shares when there is one. */
    private void drawRange(ModelVAO limb, PoseStack stack, float r, float g, float b, float a, int light, int first, int count)
    {
        if (this.moveScope(stack))
        {
            limb.renderRange(this.drawFormat(), r, g, b, a, light, this.overlay, first, count);
        }
        else
        {
            ModelVAORenderer.renderRange(this.program, limb, stack, r, g, b, a, light, this.overlay, first, count);
        }
    }

    /** Draws the pieces of the pass that is running, the ones that follow each other in one draw. */
    private void renderPieces(ModelVAO limb, boolean[] pieces, PoseStack stack, float r, float g, float b, float a, int light)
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
                this.drawRange(limb, stack, r, g, b, a, light, first, end - first);
            }

            first = end;
        }
    }
}
