package mchorse.bbs_mod.ui.utility.audio;

import mchorse.bbs_mod.audio.AudioDocument;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.DashboardWindowActions;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomePropertiesPanel;
import mchorse.bbs_mod.ui.dashboard.panels.tabs.DataTab;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Audio annotation workspace using the same documents and menus as the other editors. */
public class UIAudioEditorPanel extends UIDataDashboardPanel<AudioDocument> implements DashboardWindowActions
{
    public final UIAudioEditor audioEditor = new UIAudioEditor();
    private final UIHomeBackground background = new UIHomeBackground();
    private final Map<String, MapType> saved = new HashMap<>();
    private final UIElement transport = new UIElement();
    private final UIIcon play;

    public UIAudioEditorPanel(UIDashboard dashboard)
    {
        super(dashboard);
        this.enableTabs();
        this.audioEditor.relative(this.editor).xy(16, 48).w(1F, -32).h(1F, -112);
        UIHomePropertiesPanel footer = new UIHomePropertiesPanel(this.transport);
        footer.relative(this.editor).y(1F, -48).w(1F).h(48);
        this.play = new UIIcon(() ->
        {
            SoundPlayer player = this.audioEditor.getPlayer();
            return player != null && player.isPlaying() ? Icons.PAUSE : Icons.PLAY;
        }, b -> this.audioEditor.togglePlayback());
        this.play.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE);
        this.play.relative(this.transport).xy(0.5F, 0.5F).wh(28, 28).anchor(0.5F);
        UIIcon stop = new UIIcon(Icons.STOP, b -> this.audioEditor.stopPlayback());
        stop.tooltip(UIKeys.TRANSFORMS_CONTEXT_RESETS);
        stop.relative(this.play).x(0, -32).y(0).wh(28, 28);
        this.transport.add(this.play, stop, new UIRenderable(this::renderTime));
        this.editor.add(new UIRenderable(this::renderChrome), this.audioEditor, footer);
        this.keys().register(Keys.PLAUSE, this.audioEditor::togglePlayback);
        this.fill(null);
    }

    @Override
    protected boolean hasSidebar()
    {
        return false;
    }

    @Override
    public ContentType getType()
    {
        return ContentType.AUDIOS;
    }

    @Override
    protected IKey getTitle()
    {
        return UIKeys.AUDIO_TITLE;
    }

    @Override
    public Icon getTabIcon(DataTab tab)
    {
        return Icons.SOUND;
    }

    @Override
    protected boolean shouldAutoOpenListOnFirstResize()
    {
        return false;
    }

    @Override
    public void openDataManager()
    {
        UIOverlay.addOverlay(this.getContext(), new UISoundOverlayPanel(this::openAudio), 0.62F, 0.72F);
    }

    public void openAudio(Link link)
    {
        if (link != null)
        {
            this.dashboard.openProject(ContentType.AUDIOS, AudioRepository.id(link));
        }
    }

    @Override
    protected void fillData(AudioDocument document)
    {
        this.audioEditor.setup(document == null ? null : AudioRepository.link(document.getId()));
        if (document != null && this.audioEditor.isEditing())
        {
            this.audioEditor.getColorCodes().clear();
            this.audioEditor.getColorCodes().addAll(document.codes.get());
            this.saved.put(document.getId(), document.toData().asMap());
        }
        else if (document != null && this.getContext() != null)
        {
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    @Override
    public void forceSave()
    {
        if (this.data == null || !this.audioEditor.isEditing())
        {
            return;
        }
        this.data.codes.get().clear();
        this.data.codes.get().addAll(this.audioEditor.getColorCodes());
        MapType snapshot = this.data.toData().asMap();
        if (!snapshot.equals(this.saved.get(this.data.getId())))
        {
            super.forceSave();
            this.saved.put(this.data.getId(), snapshot);
        }
    }

    @Override
    public void disappear()
    {
        super.disappear();
        SoundPlayer player = this.audioEditor.getPlayer();
        if (player != null)
        {
            player.pause();
        }
    }

    @Override
    public void open()
    {
        super.open();
        if (this.data != null && !this.audioEditor.isEditing())
        {
            this.fillData(this.data);
        }
    }

    @Override
    public void close()
    {
        super.close();
        this.audioEditor.setup(null);
    }

    @Override
    public void fillToolsMenu(ContextMenuManager menu)
    {
        menu.action(Icons.PLAY, UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE, this.audioEditor::togglePlayback);
    }

    @Override
    public void fillLayoutMenu(ContextMenuManager menu)
    {}

    private void renderChrome(UIContext context)
    {
        this.background.render(context, this.editor.area);
        context.batcher.icon(Icons.SOUND, Colors.WHITE, this.editor.area.x + 18, this.editor.area.y + 16);
        context.batcher.text(this.data == null ? UIKeys.AUDIO_TITLE.get() : this.data.getId(),
            this.editor.area.x + 42, this.editor.area.y + 20, Colors.WHITE);
    }

    private void renderTime(UIContext context)
    {
        SoundPlayer player = this.audioEditor.getPlayer();
        float time = player == null ? 0F : player.getPlaybackPosition();
        String text = String.format(Locale.ROOT, "%.2f / %.2f", time, this.audioEditor.getDuration());
        context.batcher.text(text, this.transport.area.x + 18, this.transport.area.my() - 4, Colors.WHITE);
    }
}
