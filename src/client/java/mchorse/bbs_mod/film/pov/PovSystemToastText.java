package mchorse.bbs_mod.film.pov;

import net.minecraft.text.Text;

/** Original logical description, before native system-toast wrapping and bidi ordering. */
public interface PovSystemToastText
{
    Text bbs$povDescription();

    void bbs$povDescription(Text description);
}
