package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

import java.util.Map;

/** One material per group on both CPU and VAO paths; transforms and draw order stay shared. */
public final class CubicTextureRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Map<String, Link> textures;
    private final Map<String, Link> defaults;
    private final int original;
    private final boolean vao;
    private final ShaderProgram program;
    private final boolean surfacePass;
    private final MaterialDrawSettings materials;
    private final Map<String, String> names;

    public CubicTextureRenderer(CubicCubeRenderer renderer, Map<String, Link> textures, Map<String, Link> defaults, boolean vao, ShaderProgram program, boolean surfacePass, MaterialDrawSettings materials, Map<String, String> names)
    {
        super(0, 0, null, null);
        this.renderer = renderer;
        this.textures = textures;
        this.defaults = defaults;
        this.original = ModelVAORenderer.getTexture();
        this.vao = vao;
        this.program = program;
        this.surfacePass = surfacePass;
        this.materials = materials;
        this.names = names;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, MatrixStack stack, ModelGroup group, Model model)
    {
        String materialName = this.names.getOrDefault(group.id, "");
        Link texture = this.textures.getOrDefault(group.id, this.defaults.get(group.id));
        Link active = texture != null ? texture : this.materials.baseTexture();

        if (active == null)
        {
            ModelVAORenderer.bindTexture(this.original);
        }
        else if (texture != null || this.materials.table() != null)
        {
            FormPbrBinder.bindTexture(active, this.materials.table(), this.materials.tableOwner(), materialName, group.id);
        }
        else
        {
            ModelVAORenderer.bindTexture(this.original);
        }

        MaterialDrawSettings.Entry material = this.materials.get(materialName);
        MaterialCulling culling = this.materials.table() == null ? MaterialCulling.MODEL : this.materials.table().resolveCulling(materialName, group.id);
        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        /* What the file of the model says about the group, when the Material modifier says nothing */
        if (culling == MaterialCulling.MODEL && group.doubleSided)
        {
            culling = MaterialCulling.OFF;
        }

        /* The face culling holds only for the draw of this group */
        if (culling != MaterialCulling.MODEL)
        {
            this.setCulling(culling.resolve(previousCulling));
        }

        try (MaterialUniformScope scope = new MaterialUniformScope(this.program, material.normal(), material.specular()))
        {
            if (this.vao) return this.renderer.renderGroup(null, stack, group, model);
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            boolean result = this.renderer.renderGroup(builder, stack, group, model);
            BuiltBuffer buffer = builder.endNullable();
            OutlineCubeMarking.limb(group);
            if (buffer != null)
            {
                this.renderer.drawHoled(this.program, () -> GlintModelPass.fadedByLimb(group.color.a, () ->
                {
                    if (GlintModelPass.isDrawingLayer() || OutlineCubeMarking.active())
                    {
                        ImmediateDraw.draw(buffer, BBSShaders.pipelineOf(this.program), this.program, true);
                    }
                    else if (BBSRendering.isRenderingOffscreen() || this.surfacePass)
                    {
                        ImmediateDraw.draw(buffer, BBSShaders.modelPipeline, this.program, this.surfacePass);
                    }
                    else
                    {
                        ImmediateDraw.draw(buffer, BBSShaders.modelPipeline);
                    }
                }));
            }

            return result;
        }
        finally
        {
            ModelVAORenderer.bindTexture(this.original);

            if (culling != MaterialCulling.MODEL)
            {
                this.setCulling(previousCulling);
            }
        }
    }

    private void setCulling(boolean culling)
    {
        if (culling)
        {
            GlStateManager._enableCull();
        }
        else
        {
            GlStateManager._disableCull();
        }
    }
}
