package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.ArmorHinge;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.rendering.armor.ArmorTrimShells;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;

import net.minecraft.client.resources.palette.PalettedTextureManager;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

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
    public void renderTrim(PalettedTextureManager.Handle texture, PoseStack stack, Supplier<GlProgram> shader, float red, float green, float blue, float alpha, int light, int overlay)
    {
        this.withTexCoords((uvs) ->
        {
            for (int index = 0; index < uvs.length; index += 2)
            {
                uvs[index] = texture.getU(uvs[index]);
                uvs[index + 1] = texture.getV(uvs[index + 1]);
            }

            return uvs;
        }, () ->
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
        });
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
