package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.manager.BackupPolicy;
import mchorse.bbs_mod.utils.repos.FilmRepository;

import net.minecraft.client.Minecraft;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Overlay panel listing timestamped world and local emergency backups for the currently open film,
 * allowing one-click restore with an automatic pre-restore safety snapshot.
 */
public class UIFilmBackupsOverlayPanel extends UIOverlayPanel
{
    private static final SimpleDateFormat DISPLAY_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    private final UIFilmPanel panel;
    private final UIBackupList list;
    private final UILabel emptyLabel;
    private final UIButton restoreButton;
    private final UIIcon refreshIcon;

    public UIFilmBackupsOverlayPanel(UIFilmPanel panel)
    {
        super(UIKeys.FILM_BACKUPS_TITLE);

        this.panel = panel;

        this.list = new UIBackupList((selected) -> this.updateButtons());
        this.list.background();
        this.list.relative(this.content).xy(8, 8).w(1F, -16).h(1F, -44);

        this.emptyLabel = UI.label(UIKeys.FILM_BACKUPS_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.full(this.list);
        this.emptyLabel.setVisible(false);

        this.restoreButton = new UIButton(UIKeys.FILM_BACKUPS_RESTORE, (b) -> this.confirmRestore());
        this.restoreButton.relative(this.content).x(8).y(1F, -28).w(1F, -16).h(20);
        this.restoreButton.setEnabled(false);

        this.refreshIcon = new UIIcon(Icons.REFRESH, (b) -> this.reloadBackups());
        this.refreshIcon.tooltip(UIKeys.FILM_BACKUPS_REFRESH);
        this.icons.add(this.refreshIcon);

        this.content.add(this.list, this.emptyLabel, this.restoreButton);
        this.reloadBackups();
    }

    private void reloadBackups()
    {
        Film film = this.panel.getData();

        if (film == null || film.getId() == null || film.getId().isEmpty())
        {
            this.applyEntries(List.of());

            return;
        }

        String filmId = film.getId();
        List<FilmRepository.BackupItem> localEntries = new ArrayList<>();

        if (Minecraft.getInstance().getSingleplayerServer() == null)
        {
            for (BackupPolicy.BackupEntry entry : CollabFilmCache.listLocalClientBackups(filmId))
            {
                localEntries.add(new FilmRepository.BackupItem(entry.fileName(), entry.timestampMs(), entry.sizeBytes(), true));
            }
        }

        if (this.panel.getType().getRepository() instanceof FilmRepository repository)
        {
            repository.listBackups(filmId, (serverEntries) ->
            {
                List<FilmRepository.BackupItem> combined = new ArrayList<>();

                if (serverEntries != null)
                {
                    combined.addAll(serverEntries);
                }

                combined.addAll(localEntries);
                combined.sort(Comparator.comparingLong(FilmRepository.BackupItem::timestampMs).reversed()
                    .thenComparing(FilmRepository.BackupItem::fileName, Comparator.reverseOrder()));

                this.applyEntries(combined);
            });
        }
        else
        {
            this.applyEntries(localEntries);
        }
    }

    private void applyEntries(List<FilmRepository.BackupItem> entries)
    {
        this.list.clear();
        this.list.add(entries);
        this.list.update();
        this.emptyLabel.setVisible(entries.isEmpty());
        this.updateButtons();
    }

    private void updateButtons()
    {
        boolean canEdit = BbsOpClientState.canEditPanel(this.panel);

        this.restoreButton.setEnabled(canEdit && this.list.getIndex() >= 0 && !this.list.getCurrent().isEmpty());
    }

    private void confirmRestore()
    {
        Film film = this.panel.getData();
        FilmRepository.BackupItem selected = this.list.getCurrentFirst();
        UIContext context = this.getContext();

        if (film == null || selected == null || context == null || !BbsOpClientState.canEditPanel(this.panel))
        {
            return;
        }

        String label = formatTimestamp(selected.timestampMs());
        UIConfirmOverlayPanel confirm = new UIConfirmOverlayPanel(
            UIKeys.FILM_BACKUPS_CONFIRM_TITLE,
            UIKeys.FILM_BACKUPS_CONFIRM_DESCRIPTION.format(label),
            (accepted) ->
            {
                if (accepted)
                {
                    this.performRestore(film.getId(), selected, label);
                }
            }
        );

        UIOverlay.addOverlay(context, confirm);
    }

    private void performRestore(String filmId, FilmRepository.BackupItem item, String label)
    {
        if (item.local())
        {
            MapType data = CollabFilmCache.loadLocalClientBackup(filmId, item.fileName());

            if (data == null || !(this.panel.getType().getRepository() instanceof FilmRepository repository))
            {
                if (this.getContext() != null)
                {
                    this.getContext().notifyError(UIKeys.FILM_BACKUPS_LOAD_FAILED);
                }

                return;
            }

            Film restored = repository.create(filmId, data);

            this.close();
            this.panel.restoreBackupFilm(restored, label);

            return;
        }

        if (this.panel.getType().getRepository() instanceof FilmRepository repository)
        {
            repository.loadBackup(filmId, item.fileName(), (restored) ->
            {
                if (restored == null)
                {
                    if (this.getContext() != null)
                    {
                        this.getContext().notifyError(UIKeys.FILM_BACKUPS_LOAD_FAILED);
                    }

                    return;
                }

                this.close();
                this.panel.restoreBackupFilm(restored, label);
            });
        }
    }

    private static String formatTimestamp(long timestampMs)
    {
        synchronized (DISPLAY_FORMAT)
        {
            return DISPLAY_FORMAT.format(new Date(timestampMs));
        }
    }

    private static String formatSize(long bytes)
    {
        if (bytes < 1024L)
        {
            return bytes + " B";
        }

        if (bytes < 1024L * 1024L)
        {
            return String.format(Locale.ROOT, "%.1f KB", bytes / 1024D);
        }

        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024D * 1024D));
    }

    private static final class UIBackupList extends UIList<FilmRepository.BackupItem>
    {
        private UIBackupList(Consumer<List<FilmRepository.BackupItem>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = 22;
        }

        @Override
        protected String elementToString(UIContext context, int i, FilmRepository.BackupItem element)
        {
            IKey sourceKey = element.local() ? UIKeys.FILM_BACKUPS_SOURCE_LOCAL : UIKeys.FILM_BACKUPS_SOURCE_SERVER;

            return formatTimestamp(element.timestampMs()) + "  (" + formatSize(element.sizeBytes()) + " · " + sourceKey.get() + ")";
        }
    }
}
