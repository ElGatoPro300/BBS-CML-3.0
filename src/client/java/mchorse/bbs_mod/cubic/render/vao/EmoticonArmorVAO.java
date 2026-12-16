package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.ArmorHinge;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;

import net.minecraft.client.resources.palette.PalettedTextureManager;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL15;

import java.util.List;
import java.util.function.Supplier;

/** Separate armor geometry uses joint planes instead of the body's skin atlas bands. */
public final class EmoticonArmorVAO extends BOBJModelVAO
{
    private final List<ArmorHinge> hinges;

    public EmoticonArmorVAO(BOBJLoader.CompiledData data, boolean bend)
    {
        super(data);
        this.hinges = bend ? List.of(new ArmorHinge(data, "left_arm", "low_left_arm", 1.125F),
            new ArmorHinge(data, "right_arm", "low_right_arm", 1.125F),
            new ArmorHinge(data, "left_leg", "low_left_leg", 0.375F),
            new ArmorHinge(data, "right_leg", "low_leg_right", 0.375F),
            new ArmorHinge(data, "body", "low_body", 1.125F)) : List.of();
    }

    /** Renders the armor template over the sidecar with the exact trim-atlas UV transform. */
    public void renderTrim(PalettedTextureManager.Handle texture, PoseStack stack, Supplier<GlProgram> shader, float red, float green, float blue, float alpha, int light, int overlay)
    {
        float[] originalUvs = this.data.texData;
        float[] trimUvs = originalUvs.clone();
        for (int index = 0; index < trimUvs.length; index += 2)
        {
            trimUvs[index] = texture.getU(trimUvs[index]);
            trimUvs[index + 1] = texture.getV(trimUvs[index + 1]);
        }

        if (!GlState.isOpenGl())
        {
            this.data.texData = trimUvs;

            try
            {
                for (float scale : ArmorTrimShells.scales())
                {
                    stack.pushPose();
                    try
                    {
                        stack.scale(scale, scale, scale);
                        this.render(shader.get(), stack, red, green, blue, alpha, null, light, overlay);
                    }
                    finally
                    {
                        stack.popPose();
                    }
                }
            }
            finally
            {
                this.data.texData = originalUvs;
            }

            return;
        }

        int originalBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.texCoordBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, trimUvs, GL15.GL_DYNAMIC_DRAW);
            for (float scale : ArmorTrimShells.scales())
            {
                stack.pushPose();
                try
                {
                    stack.scale(scale, scale, scale);
                    this.render(shader.get(), stack, red, green, blue, alpha, null, light, overlay);
                }
                finally
                {
                    stack.popPose();
                }
            }
        }
        finally
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.texCoordBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, originalUvs, GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, originalBuffer);
        }
    }

    @Override
    protected void processData(float[] positions, float[] normals)
    {
        for (ArmorHinge hinge : this.hinges) hinge.apply(this.data, positions, normals);
    }

    @Override
    protected boolean supportsGpuSkinning()
    {
        return false;
    }
}
