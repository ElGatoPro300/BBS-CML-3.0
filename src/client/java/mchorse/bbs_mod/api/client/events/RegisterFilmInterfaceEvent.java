package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.client.editor.FilmInterface;
import mchorse.bbs_mod.ui.film.FilmInterfaceController;

import java.util.function.Supplier;

/** Posted on the client before any film editor is opened, for an addon that changes which bars the editor has. */
@Experimental
public class RegisterFilmInterfaceEvent
{
    /**
     * @param supplier asked when a film editor is built and on every {@code FilmInterfaceApi.refresh()}; it returns null
     * to leave the interface to the other addons and to BBS. The last registered one is asked first.
     */
    public void register(Supplier<FilmInterface> supplier)
    {
        FilmInterfaceController.register(supplier);
    }
}
