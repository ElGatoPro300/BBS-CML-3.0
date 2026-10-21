package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.resources.Link;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import java.util.Map;

/** One material per group on both CPU and VAO paths; transforms and draw order stay shared. */
public final class CubicTextureRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Map<String, Link> textures;
    private final Map<String, Link> defaults;
    private final int original;
    private final boolean vao;
    private final GlProgram program;
    private final boolean surfacePass;

    public CubicTextureRenderer(CubicCubeRenderer renderer, Map<String, Link> textures, Map<String, Link> defaults, boolean vao, GlProgram program, boolean surfacePass)
    {
        super(0, 0, null, null);
        this.renderer = renderer;
        this.textures = textures;
        this.defaults = defaults;
        this.original = ModelVAORenderer.getTexture();
        this.vao = vao;
        this.program = program;
        this.surfacePass = surfacePass;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, PoseStack stack, ModelGroup group, Model model)
    {
        Link texture = this.textures.getOrDefault(group.id, this.defaults.get(group.id));
        if (texture == null) ModelVAORenderer.bindTexture(this.original);
        else BBSModClient.getTextures().bindTexture(texture);

        try
        {
            if (this.vao) return this.renderer.renderGroup(null, stack, group, model);
            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);
            boolean result = this.renderer.renderGroup(builder, stack, group, model);
            MeshData buffer = builder.build();
            if (buffer != null)
            {
                if (BBSRendering.isRenderingOffscreen() || this.surfacePass)
                {
                    ImmediateDraw.draw(buffer, BBSShaders.modelPipeline, this.program, this.surfacePass);
                }
                else
                {
                    ImmediateDraw.draw(buffer, BBSShaders.modelPipeline);
                }
            }

            return result;
        }
        finally
        {
            ModelVAORenderer.bindTexture(this.original);
        }
    }
}
