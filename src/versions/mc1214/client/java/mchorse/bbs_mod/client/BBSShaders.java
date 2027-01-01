package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.Programs;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

/** The programs of BBS as the game has them, for the addons. BBS itself uses {@link BBSPrograms}, which is the same in every version. */
public final class BBSShaders
{
    public static final ShaderProgram PICKER_MODELS_KEY = new ShaderProgram(Ids.of(BBSMod.MOD_ID, "core/picker_models"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);

    private BBSShaders()
    {}

    public static CompiledShaderProgram getModel()
    {
        return Programs.vanilla(BBSPrograms.getModel());
    }

    public static CompiledShaderProgram getPickerModelsProgram()
    {
        return Programs.vanilla(BBSPrograms.getPickerModelsProgram());
    }
}
