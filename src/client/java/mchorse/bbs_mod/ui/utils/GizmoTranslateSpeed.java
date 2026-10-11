package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSSettings;

/**
 * Shared multiplier for gizmo translate drag (2.2 {@code gizmoTranslateSpeed / 5}).
 */
public final class GizmoTranslateSpeed
{
    public static final float NEUTRAL = 5F;

    private GizmoTranslateSpeed()
    {}

    public static float multiplier()
    {
        float speed = BBSSettings.gizmoTranslateSpeed == null ? NEUTRAL : BBSSettings.gizmoTranslateSpeed.get();

        return speed / NEUTRAL;
    }
}
