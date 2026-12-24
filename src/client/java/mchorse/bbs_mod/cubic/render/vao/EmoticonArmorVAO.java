package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.ArmorHinge;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL15;

import java.util.List;
import java.util.function.Supplier;

/** Separate armor geometry uses joint planes instead of the body's skin atlas bands. */
public final class EmoticonArmorVAO extends BOBJModelVAO
{
    private final List<ArmorHinge> hinges;
    /** The opacity of the form for a bone that asks for it on its own; see {@link #setOpacity}. */
    private float formOpacity = 1F;
    private boolean formApplies;

    public EmoticonArmorVAO(BOBJLoader.CompiledData data, boolean bend)
    {
        super(data);
        this.hinges = bend ? List.of(new ArmorHinge(data, "left_arm", "low_left_arm", 1.125F),
            new ArmorHinge(data, "right_arm", "low_right_arm", 1.125F),
            new ArmorHinge(data, "left_leg", "low_left_leg", 0.375F),
            new ArmorHinge(data, "right_leg", "low_leg_right", 0.375F),
            new ArmorHinge(data, "body", "low_body", 1.125F)) : List.of();
    }

    /**
     * The armor follows the opacity of what it dresses only where the form or the bone asks for it.
     *
     * @param formApplies whether the form asks for it; the draw then has the opacity of the form already
     * @return the opacity to draw the armor with, before the one of the bones
     */
    public float setOpacity(boolean formApplies, float formOpacity)
    {
        this.formApplies = formApplies;
        this.formOpacity = formOpacity;

        return formApplies ? formOpacity : 1F;
    }

    @Override
    protected float[] readBoneAlphas(float[] into)
    {
        float[] alphas = super.readBoneAlphas(into);

        for (BOBJBone bone : this.armature.orderedBones)
        {
            if (!this.formApplies && bone.index >= 0 && bone.index < alphas.length)
            {
                alphas[bone.index] = SoftArmorPolicy.armorAlpha(false, bone.armorOpacity, this.formOpacity, bone.alpha);
            }
        }

        return alphas;
    }

    /** Renders the armor template over the sidecar with the exact trim-atlas UV transform. */
    public void renderTrim(Sprite sprite, MatrixStack stack, Supplier<ShaderProgram> shader, float red, float green, float blue, float alpha, int light, int overlay)
    {
        float[] originalUvs = this.data.texData;
        float[] trimUvs = originalUvs.clone();
        for (int index = 0; index < trimUvs.length; index += 2)
        {
            trimUvs[index] = sprite.getFrameU(trimUvs[index]);
            trimUvs[index + 1] = sprite.getFrameV(trimUvs[index + 1]);
        }

        int originalBuffer = GL15.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try
        {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.texCoordBuffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, trimUvs, GL15.GL_DYNAMIC_DRAW);
            for (float scale : ArmorTrimShells.scales())
            {
                stack.push();
                try
                {
                    stack.scale(scale, scale, scale);
                    this.render(shader.get(), stack, red, green, blue, alpha, null, light, overlay);
                }
                finally
                {
                    stack.pop();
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
