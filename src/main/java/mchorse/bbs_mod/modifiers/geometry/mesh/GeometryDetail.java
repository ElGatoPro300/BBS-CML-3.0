package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.BBSSettings;

/** How finely the forms with many faces can be cut: each kind has a limit of its own, and the user moves all of them at once. Zero-UI. */
public final class GeometryDetail
{
    private GeometryDetail()
    {}

    /** @return how many times the usual cells there can be. What is made with it has it in its key, so it changes at once */
    public static float times()
    {
        return BBSSettings.modifiersGeometryDetail == null ? 1F : BBSSettings.modifiersGeometryDetail.get();
    }

    /** @param usual the most cells with the usual detail */
    static int cells(int usual)
    {
        return Math.max(1, Math.round(usual * times()));
    }
}
