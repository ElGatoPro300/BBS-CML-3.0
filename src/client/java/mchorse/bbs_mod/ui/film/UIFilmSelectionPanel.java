package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UISelectionScreen;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.Arrays;
import java.util.List;

public class UIFilmSelectionPanel extends UISelectionScreen<Film>
{
    public UIFilmSelectionPanel(UIFilmPanel panel)
    {
        super(panel);
    }

    @Override
    public IKey getHeaderTitle()
    {
        return UIKeys.FILM_TITLE;
    }

    @Override
    public Icon getFileIcon()
    {
        return Icons.FILM;
    }

    @Override
    public List<ContentType> getTypes()
    {
        return Arrays.asList(ContentType.FILMS, ContentType.PARTICLES, ContentType.MODELS, ContentType.AUDIOS);
    }

    @Override
    public void onDuplicateData(Film data)
    {
        if (data != null)
        {
            data.stampCreationTimeNow();
        }
    }
}
