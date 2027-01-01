package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmResolution;
import mchorse.bbs_mod.utils.joml.Vectors;

import org.joml.Vector2i;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

/**
 * Applies film preview / export resolution to {@link BBSRendering}'s fake window size.
 *
 * <p>Callers decide <em>when</em> to refresh (resize, settings, editor mode); this type only
 * computes dimensions and pushes them when they change.</p>
 */
public final class FilmPreviewSizing
{
    public static final int MODE_EXPORT = 0;
    public static final int MODE_CUSTOM = 1;
    public static final int MODE_AUTO = 2;

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Resolve film dimensions without changing the global video defaults. */
    public static int width(Film film)
    {
        return film == null ? FilmResolution.normalize(BBSSettings.videoSettings.width.get())
            : film.resolution.resolveWidth(BBSSettings.videoSettings.width.get());
    }

    public static int height(Film film)
    {
        return film == null ? FilmResolution.normalize(BBSSettings.videoSettings.height.get())
            : film.resolution.resolveHeight(BBSSettings.videoSettings.height.get());
    }

    public static void applyExportSizeToBBS()
    {
        applyExportSizeToBBS(null);
    }

    public static void applyExportSizeToBBS(Film film)
    {
        int w = width(film);
        int h = height(film);

        BBSRendering.setCustomSize(true, w, h);
    }

    /**
     * Applies the preview or export size to BBSRendering according to
     * {@link BBSSettings#editorPreviewSizeMode}.
     *
     * @param exporting           when true, skip (export owns the size)
     * @param cameraEditorVisible when true in auto mode, letterbox to export aspect in the preview rect
     * @param previewW            preview widget width in UI pixels
     * @param previewH            preview widget height in UI pixels
     */
    public static void applyPreviewSizeToBBS(boolean exporting, boolean cameraEditorVisible, int previewW, int previewH)
    {
        applyPreviewSizeToBBS(null, exporting, cameraEditorVisible, previewW, previewH);
    }

    public static void applyPreviewSizeToBBS(Film film, boolean exporting, boolean cameraEditorVisible, int previewW, int previewH)
    {
        if (exporting)
        {
            return;
        }

        int w;
        int h;
        int previewMode = BBSSettings.editorPreviewSizeMode.get();

        if (previewMode == MODE_EXPORT)
        {
            w = width(film);
            h = height(film);
        }
        else if (previewMode == MODE_CUSTOM)
        {
            w = Math.max(2, BBSSettings.editorPreviewCustomWidth.get());
            h = Math.max(2, BBSSettings.editorPreviewCustomHeight.get());
            if (cameraEditorVisible && film != null && film.resolution.isConfigured())
            {
                Vector2i size = Vectors.resize(width(film) / (float) height(film), w, h);
                w = size.x;
                h = size.y;
            }
        }
        else
        {
            float scale = BBSSettings.editorPreviewResolutionScale.get();

            if (cameraEditorVisible)
            {
                int areaW = Math.max(2, previewW);
                int areaH = Math.max(2, previewH);
                int exportW = width(film);
                int exportH = height(film);
                Vector2i resized = Vectors.resize(exportW / (float) exportH, areaW, areaH);

                w = Math.max(2, (int) (resized.x * scale));
                h = Math.max(2, (int) (resized.y * scale));
            }
            else
            {
                w = Math.max(2, (int) (previewW * scale));
                h = Math.max(2, (int) (previewH * scale));
            }
        }

        w = ensureEven(w);
        h = ensureEven(h);

        boolean applied = !BBSRendering.isCustomSize() || w != BBSRendering.getVideoWidth() || h != BBSRendering.getVideoHeight();

        LOGGER.debug("[BBS film] applyPreviewSizeToBBS mode={} cameraEditor={} -> w={} h={} applied={}",
            previewMode, cameraEditorVisible, w, h, applied);

        if (applied)
        {
            BBSRendering.setCustomSize(true, w, h);
        }
    }

    private static int ensureEven(int value)
    {
        return (value % 2 != 0) ? value + 1 : value;
    }
    private FilmPreviewSizing()
    {}

}
