package mchorse.bbs_mod.film.pov;

import net.minecraft.network.chat.Component;

/** Original logical description, before native system-toast wrapping and bidi ordering. */
public interface PovSystemToastText
{
    Component bbs$povDescription();

    void bbs$povDescription(Component description);
}
