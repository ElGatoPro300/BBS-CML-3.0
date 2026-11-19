package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.textures.TextureEntry;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared overlay painter highlighting list rows, texture tiles, and form cells
 * skipped or marked local-only during collab asset synchronization.
 */
public final class OversizedRowPainter
{
    private static final int DIM_MASK = 0x70_181818;
    private static final int RED_PILL = 0xCC_8B0000;
    private static final int TOP_RED = 0xCC_8B0000;
    private static final int BOT_RED = 0xCC_D02020;

    private OversizedRowPainter()
    {}

    public static void paintFormCell(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        if (form == null || context == null)
        {
            return;
        }

        if (form instanceof ModelForm mf && AssetLockClient.isLockedForSelf(AssetLockType.MODEL, mf.model.get()))
        {
            return;
        }

        int w = x2 - x1;
        int h = y2 - y1;
        String label = resolveFormOversizedLabel(form);

        if (label != null)
        {
            FontRenderer font = context.batcher.getFont();

            context.batcher.gradientVBox(x1, y1, x2, y2, TOP_RED, BOT_RED);
            label = font.limitToWidth(label, Math.max(0, w - 6));

            int tx = x1 + (w - font.getWidth(label)) / 2;
            int ty = y1 + (h - font.getHeight()) / 2;

            context.batcher.text(label, tx, ty, Colors.WHITE, true);
        }

        if (form instanceof ModelForm mf && CollabAssetSyncClient.isLocalOnlyModel(mf.model.get()))
        {
            int band = Math.max(10, h / 3);

            context.batcher.gradientVBox(x1, y2 - band, x2, y2, 0x00606060, 0xCC555555);
        }
    }

    private static String resolveFormOversizedLabel(Form form)
    {
        if (form instanceof ModelForm mf)
        {
            return CollabAssetSyncClient.isTooLargeModel(mf.model.get()) ? UIKeys.COLLAB_ASSETS_MODEL_TOO_LARGE.get() : null;
        }

        if (OversizedAssets.isEmpty())
        {
            return null;
        }

        Link link = null;

        if (form instanceof VideoForm vf)
        {
            link = vf.texture.get();
        }
        else if (form instanceof ParticleForm pf)
        {
            String effect = pf.effect.get();

            if (effect != null && !effect.isEmpty() && OversizedAssets.sizeOf("particles/" + effect + ".json") != null)
            {
                return UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get();
            }

            link = pf.texture.get();
        }

        return link != null && OversizedAssets.sizeOf(link.toString()) != null ? UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get() : null;
    }

    public static void paintRow(UIContext context, Object element, int x, int y, int width, int height)
    {
        if (context == null || element == null || OversizedAssets.isEmpty())
        {
            return;
        }

        String raw = element instanceof Link link ? link.toString() : element.toString();

        if (raw == null || raw.isEmpty())
        {
            return;
        }

        Long size = OversizedAssets.sizeOf(raw);

        if (size == null)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        FontRenderer font = batcher.getFont();
        String badge = OversizedAssets.label(size);
        int maxBadgeW = Math.max(0, width - 12);

        if (font.getWidth(badge) > maxBadgeW)
        {
            badge = UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get();
        }

        badge = font.limitToWidth(badge, maxBadgeW);

        int badgeW = font.getWidth(badge) + 8;
        int pillX = x + width - badgeW - 4;
        int pillY = y + 2;
        int pillBottom = y + height - 2;

        batcher.box(x, y, x + width, y + height, DIM_MASK);

        if (pillX > x)
        {
            batcher.box(pillX, pillY, pillX + badgeW, pillBottom, RED_PILL);
            batcher.text(badge, pillX + 4, y + (height - font.getHeight()) / 2, Colors.WHITE, true);
        }
    }

    public static void paintTextureCell(UIContext context, TextureEntry entry, int x, int y, int w, int h)
    {
        if (context == null || entry == null || entry.link() == null || OversizedAssets.isEmpty())
        {
            return;
        }

        Long size = OversizedAssets.sizeOf(entry.link().toString());

        if (size == null)
        {
            return;
        }

        Batcher2D batcher = context.batcher;
        FontRenderer font = batcher.getFont();
        String full = OversizedAssets.label(size);
        String label = font.getWidth(full) <= w - 8 ? full : UIKeys.COLLAB_ASSETS_FILE_TOO_LARGE.get();

        label = font.limitToWidth(label, Math.max(0, w - 8));

        int labelX = x + (w - font.getWidth(label)) / 2;
        int labelY = y + (h - font.getHeight()) / 2;

        batcher.gradientVBox(x, y, x + w, y + h, TOP_RED, BOT_RED);
        batcher.text(label, labelX, labelY, Colors.WHITE, true);
    }
}
