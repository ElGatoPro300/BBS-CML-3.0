package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.modifiers.material.MaterialCulling;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Map;
import java.util.function.Supplier;

/** One material per group on both CPU and VAO paths; transforms and draw order stay shared. */
public final class CubicTextureRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Map<String, Link> textures;
    private final Map<String, Link> defaults;
    private final int original;
    private final boolean vao;
    private final Supplier<ShaderProgram> shader;
    private final MaterialDrawSettings materials;
    private final Map<String, String> names;

    public CubicTextureRenderer(CubicCubeRenderer renderer, Map<String, Link> textures, Map<String, Link> defaults, boolean vao, Supplier<ShaderProgram> shader, MaterialDrawSettings materials, Map<String, String> names)
    {
        super(0, 0, null, null);
        this.renderer = renderer;
        this.textures = textures;
        this.defaults = defaults;
        this.original = RenderSystem.getShaderTexture(0);
        this.vao = vao;
        this.shader = shader;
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
            RenderSystem.setShaderTexture(0, this.original);
        }
        else if (texture != null || this.materials.table() != null)
        {
            FormPbrBinder.bindTexture(active, this.materials.table(), this.materials.tableOwner(), materialName, group.id);
        }
        else
        {
            RenderSystem.setShaderTexture(0, this.original);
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

        try (MaterialUniformScope scope = new MaterialUniformScope(this.shader.get(), material.normal(), material.specular()))
        {
            if (this.vao) return this.renderer.renderGroup(null, stack, group, model);
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            boolean result = this.renderer.renderGroup(builder, stack, group, model);
            BuiltBuffer buffer = builder.endNullable();
            /* With the hooks of a framebuffer form being filled: the texture of the material of the group is bound, so its _s and _n are found */
            OutlineCubeMarking.limb(group);
            if (buffer != null) this.renderer.drawHoled(this.shader.get(), () -> GlintModelPass.fadedByLimb(group.color.a, () -> FramebufferEmission.drawCpuMesh(buffer)));

            return result;
        }
        finally
        {
            RenderSystem.setShaderTexture(0, this.original);
            ModelVAORenderer.bindTexture();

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
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }
    }
}
