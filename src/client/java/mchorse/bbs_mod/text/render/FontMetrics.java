package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.platform.ClientCalls;
import mchorse.bbs_mod.text.style.ITextMetrics;

import net.minecraft.client.gui.font.FontSet;

/** The fonts of the game and the ones of the fonts folder, measured for a layout. */
public final class FontMetrics implements ITextMetrics
{
    @Override
    public float advance(String font, int codePoint, boolean bold)
    {
        FontSet storage = BBSModClient.getFonts().getFontStorage(font);

        return storage == null ? 0F : ClientCalls.advance(storage, codePoint, bold);
    }

    @Override
    public float kerning(String font, int left, int right)
    {
        return BBSModClient.getFonts().getKerning(font, left, right);
    }
}
