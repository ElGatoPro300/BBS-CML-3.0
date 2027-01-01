package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.font.SheetGlyphInfo;

/** A letter of an atlas, placed from the line its text is written on. */
public interface PlatformGlyph extends SheetGlyphInfo
{
    static float top(SheetGlyphInfo glyph)
    {
        return glyph.getTop();
    }

    float left();

    /** How far its top is from the line, downwards. */
    float top();

    @Override
    default float getBearingLeft()
    {
        return this.left();
    }

    @Override
    default float getBearingTop()
    {
        return 7F - this.top();
    }
}
