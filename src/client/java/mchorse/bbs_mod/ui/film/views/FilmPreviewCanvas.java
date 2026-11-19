package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;

/**
 * Shares physical target selection and logical film coordinates for Iris previews.
 */
public final class FilmPreviewCanvas
{
    private FilmPreviewCanvas()
    {}

    public static boolean usesWindowTarget()
    {
        return BBSRendering.isIrisShadersEnabled() && !BBSModClient.getVideoRecorder().isRecording()
            && !BBSRendering.hasPendingExportAction()
            && (BBSModClient.getWindows().hasPreview()
                || UIScreen.getCurrentMenu() instanceof UIDashboard dashboard
                && dashboard.getPanels().panel instanceof UIFilmPanel);
    }

    public static ScreenCanvas primaryCanvas()
    {
        if (BBSRendering.isCustomSize() && usesWindowTarget() && !SecondarySceneRenderer.get().isRendering())
        {
            return ScreenCanvas.forResolution(BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
        }

        return null;
    }
}
