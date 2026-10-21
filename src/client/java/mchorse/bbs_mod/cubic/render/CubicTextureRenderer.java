package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Map;

/** One material per group on both CPU and VAO paths; transforms and draw order stay shared. */
public final class CubicTextureRenderer extends CubicCubeRenderer
{
    private final CubicCubeRenderer renderer;
    private final Map<String, Link> textures;
    private final Map<String, Link> defaults;
    private final int original;
    private final boolean vao;

    public CubicTextureRenderer(CubicCubeRenderer renderer, Map<String, Link> textures, Map<String, Link> defaults, boolean vao)
    {
        super(0, 0, null, null);
        this.renderer = renderer;
        this.textures = textures;
        this.defaults = defaults;
        this.original = RenderSystem.getShaderTexture(0);
        this.vao = vao;
    }

    @Override
    public boolean renderGroup(BufferBuilder ignored, MatrixStack stack, ModelGroup group, Model model)
    {
        Link texture = this.textures.getOrDefault(group.id, this.defaults.get(group.id));
        if (texture == null) RenderSystem.setShaderTexture(0, this.original);
        else BBSModClient.getTextures().bindTexture(texture);

        ModelVAORenderer.bindTexture();
        try
        {
            if (this.vao) return this.renderer.renderGroup(null, stack, group, model);
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            boolean result = this.renderer.renderGroup(builder, stack, group, model);
            BuiltBuffer buffer = builder.endNullable();
            if (buffer != null) BufferRenderer.drawWithGlobalProgram(buffer);

            return result;
        }
        finally
        {
            RenderSystem.setShaderTexture(0, this.original);
            ModelVAORenderer.bindTexture();
        }
    }
}
