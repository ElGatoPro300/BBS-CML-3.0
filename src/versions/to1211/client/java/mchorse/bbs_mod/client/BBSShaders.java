package mchorse.bbs_mod.client;

import mchorse.bbs_mod.platform.Programs;

import net.minecraft.client.renderer.ShaderInstance;

/** The programs of BBS as the game has them, for the addons. BBS itself uses {@link BBSPrograms}, which is the same in every version. */
public final class BBSShaders
{
    private BBSShaders()
    {}

    public static ShaderInstance getModel()
    {
        return Programs.vanilla(BBSPrograms.getModel());
    }

    public static ShaderInstance getPickerModelsProgram()
    {
        return Programs.vanilla(BBSPrograms.getPickerModelsProgram());
    }
}
