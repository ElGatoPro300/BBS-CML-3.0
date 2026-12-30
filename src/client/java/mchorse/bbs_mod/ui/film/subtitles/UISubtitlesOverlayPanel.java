package mchorse.bbs_mod.ui.film.subtitles;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClips;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.text.subtitle.SubtitleCue;
import mchorse.bbs_mod.text.subtitle.SubtitleFile;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.NativeFolderPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** All the subtitles of a film in a list, to write them and to set their times, and to read them from a file or write them to one. */
public final class UISubtitlesOverlayPanel extends UIOverlayPanel
{
    private static final long NEW_DURATION_MS = 2000L;

    private final UIClips clips;
    private final UIScrollView list = UI.scrollView(2, 4);
    private final List<UISubtitleRow> rows = new ArrayList<>();

    public UISubtitlesOverlayPanel(UIClips clips)
    {
        super(UIKeys.TEXT_STYLE.get("subtitles"));

        this.clips = clips;
        this.resizable(320, 200);

        UIIcon add = new UIIcon(Icons.ADD, (b) -> this.addAtCursor());
        UIIcon load = new UIIcon(Icons.DOWNLOAD, (b) -> this.load());
        UIIcon save = new UIIcon(Icons.UPLOAD, (b) -> this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.UPLOAD, UIKeys.TEXT_STYLE.get("subtitles.export"), () -> this.save(false));
            menu.action(Icons.UPLOAD, UIKeys.TEXT_STYLE.get("subtitles.export_vtt"), () -> this.save(true));
        }));

        add.tooltip(UIKeys.TEXT_STYLE.get("subtitles.add"), Direction.LEFT);
        load.tooltip(UIKeys.TEXT_STYLE.get("subtitles.import"), Direction.LEFT);
        save.tooltip(UIKeys.TEXT_STYLE.get("subtitles.export"), Direction.LEFT);
        this.icons.add(add, load, save);

        this.list.relative(this.content).w(1F).h(1F);
        this.content.add(this.list);
    }

    /** The look of the subtitle that is picked is the one of the new ones. */
    private SubtitleClip getTemplate()
    {
        return this.clips.getDelegate().getClip() instanceof SubtitleClip clip ? clip : null;
    }

    private void addAtCursor()
    {
        long start = this.clips.getDelegate().getCursor() * 50L;

        SubtitleClips.add(this.clips.getClips(), List.of(new SubtitleCue(start, start + NEW_DURATION_MS, "", TextSpans.EMPTY)), this.getTemplate());
    }

    private void load()
    {
        NativeFolderPicker.selectFile(UIKeys.TEXT_STYLE.get("subtitles.import"), BBSMod.getAssetsFolder(), (file) ->
        {
            UIContext context = this.getContext();

            if (file == null || context == null)
            {
                return;
            }

            try
            {
                List<SubtitleCue> cues = SubtitleFile.read(SubtitleFile.decode(Files.readAllBytes(file.toPath())));

                if (cues.isEmpty())
                {
                    context.notifyError(UIKeys.TEXT_STYLE.get("subtitles.empty"));

                    return;
                }

                SubtitleClips.add(this.clips.getClips(), cues, this.getTemplate());
                context.notifySuccess(UIKeys.TEXT_STYLE.get("subtitles.imported").format(cues.size()));
            }
            catch (IOException exception)
            {
                this.fail(context, exception);
            }
        });
    }

    private void save(boolean vtt)
    {
        this.flush();

        String film = this.clips.getDelegate().getFilm() == null ? "subtitles" : new File(this.clips.getDelegate().getFilm().getId()).getName();

        NativeFolderPicker.saveFile(UIKeys.TEXT_STYLE.get(vtt ? "subtitles.export_vtt" : "subtitles.export"), new File(BBSMod.getExportFolder(), film + (vtt ? ".vtt" : ".srt")), (file) ->
        {
            UIContext context = this.getContext();

            if (file == null || context == null)
            {
                return;
            }

            try
            {
                List<SubtitleCue> cues = SubtitleClips.toCues(this.clips.getClips());

                Files.write(file.toPath(), SubtitleFile.write(cues, vtt).getBytes(StandardCharsets.UTF_8));
                context.notifySuccess(UIKeys.TEXT_STYLE.get("subtitles.exported").format(cues.size()));
            }
            catch (IOException exception)
            {
                this.fail(context, exception);
            }
        });
    }

    private void fail(UIContext context, IOException exception)
    {
        LoggerFactory.getLogger(UISubtitlesOverlayPanel.class).warn("The file of the subtitles could not be used", exception);
        context.notifyError(UIKeys.TEXT_STYLE.get("subtitles.failed"));
    }

    private void show(SubtitleClip clip)
    {
        this.clips.getDelegate().setCursor(clip.tick.get());
        this.clips.pickClip(clip);
    }

    private void remove(SubtitleClip clip)
    {
        if (this.clips.getDelegate().getClip() == clip)
        {
            this.clips.pickClip(null);
        }

        this.clips.getClips().remove(clip);
    }

    private void flush()
    {
        this.rows.forEach(UISubtitleRow::flush);
    }

    /** Clips are added, removed and brought back by undoing from other places too. */
    private void refresh()
    {
        List<SubtitleClip> subtitles = SubtitleClips.list(this.clips.getClips());
        Set<SubtitleClip> current = Collections.newSetFromMap(new IdentityHashMap<>());

        /* A row stays in its place while its time is changed */
        current.addAll(subtitles);

        if (current.size() == this.rows.size() && this.rows.stream().allMatch((row) -> current.contains(row.clip)))
        {
            return;
        }

        this.rows.stream().filter((row) -> current.contains(row.clip)).forEach(UISubtitleRow::flush);
        this.rows.clear();
        this.list.removeAll();

        for (SubtitleClip clip : subtitles)
        {
            UISubtitleRow row = new UISubtitleRow(clip, this::show, this::remove);

            this.rows.add(row);
            this.list.add(row);
        }

        this.list.resize();
    }

    @Override
    public void onClose()
    {
        this.flush();

        super.onClose();
    }

    @Override
    public void render(UIContext context)
    {
        this.refresh();

        super.render(context);
    }
}
