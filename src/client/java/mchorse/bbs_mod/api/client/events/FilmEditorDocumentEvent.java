package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

/** A panel changed its document instance; hiding a panel does not dispatch this event. */
public record FilmEditorDocumentEvent(UIFilmPanel panel, Film previous, Film current)
{}
