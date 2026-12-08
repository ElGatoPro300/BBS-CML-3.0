package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

/**
 * The scene-distance warning, the loop switch and the save button, at the right end of
 * the menu bar while a film is open. With the setting on they take the place of the
 * toasts of those three things.
 */
public class UIFilmStatusIcons extends UIElement
{
    public static final int ICON_SIZE = 20;
    public static final int WIDTH = ICON_SIZE * 3;

    private static final long SAVE_FLASH_MS = 3000L;
    private static final int SAVE_FLASH_COLOR = 0xCC1A5C1A;
    private static final int WARNING_PULSE_COLOR = 0xCC8C1A1A;

    private final UIDashboard dashboard;
    private final UIIcon warningIcon;
    private final UIIcon loopIcon;
    private final UIIcon saveIcon;

    public UIFilmStatusIcons(UIDashboard dashboard)
    {
        this.dashboard = dashboard;

        this.warningIcon = new UIIcon(Icons.WARNING, (b) -> this.withFilm(UIFilmPanel::teleportToCamera));
        this.warningIcon.tooltip(UIKeys.FILM_TELEPORT_DESCRIPTION);
        this.warningIcon.iconColor(Colors.WHITE);
        this.warningIcon.relative(this).x(0).y(0).w(ICON_SIZE).h(1F);

        this.loopIcon = new UIIcon(Icons.REVERSE, (b) -> BBSSettings.editorLoop.set(!BBSSettings.editorLoop.get()));
        this.loopIcon.tooltip(UIKeys.CAMERA_EDITOR_KEYS_MODES_LOOPING);
        this.loopIcon.relative(this).x(ICON_SIZE).y(0).w(ICON_SIZE).h(1F);

        this.saveIcon = new UIIcon(() -> this.hasUnsavedChanges() ? Icons.SAVE : Icons.SAVED, (b) -> this.withFilm(UIDataDashboardPanel::saveManually));
        this.saveIcon.tooltip(UIKeys.GENERAL_SAVE_SHORTCUT);
        this.saveIcon.relative(this).x(ICON_SIZE * 2).y(0).w(ICON_SIZE).h(1F);

        this.add(this.warningIcon, this.loopIcon, this.saveIcon);
    }

    /** Whether the icons stand in for the toasts: the setting is on and a film is open. */
    public static boolean isActive(UIFilmPanel film)
    {
        return BBSSettings.editorFilmStatusIcons.get() && film != null && film.getData() != null;
    }

    /** Shown only for an open film and with the setting on. */
    public void refresh()
    {
        this.setVisible(isActive(this.film()));
    }

    private UIFilmPanel film()
    {
        return this.dashboard.getPanels().panel instanceof UIFilmPanel film ? film : null;
    }

    private void withFilm(Consumer<UIFilmPanel> action)
    {
        UIFilmPanel film = this.film();

        if (film != null)
        {
            action.accept(film);
        }
    }

    private boolean hasUnsavedChanges()
    {
        UIFilmPanel film = this.film();

        return film != null && film.hasUnsavedChanges();
    }

    @Override
    public void render(UIContext context)
    {
        UIFilmPanel film = this.film();
        boolean far = film != null && FilmEditorUserActivity.isFarFromScene(film.getCamera());

        this.warningIcon.setVisible(far);
        this.warningIcon.setEnabled(far);
        this.loopIcon.active(BBSSettings.editorLoop.get());
        this.loopIcon.activeBackground(BBSSettings.editorLoop.get() ? Colors.setA(BBSSettings.primaryColor.get(), 0.55F) : 0);

        if (far)
        {
            float pulse = 0.4F + 0.55F * (0.5F + 0.5F * (float) Math.sin(System.currentTimeMillis() / 250D));

            context.batcher.box(this.warningIcon.area.x, this.warningIcon.area.y, this.warningIcon.area.ex(), this.warningIcon.area.ey(), Colors.setA(WARNING_PULSE_COLOR, pulse));
        }

        long flash = film == null ? -1L : film.getSaveFlashStart();

        if (flash >= 0L)
        {
            long elapsed = System.currentTimeMillis() - flash;

            if (elapsed < SAVE_FLASH_MS)
            {
                float fade = 1F - elapsed / (float) SAVE_FLASH_MS;

                context.batcher.box(this.saveIcon.area.x, this.saveIcon.area.y, this.saveIcon.area.ex(), this.saveIcon.area.ey(), Colors.setA(SAVE_FLASH_COLOR, fade));
            }
        }

        super.render(context);
    }
}
