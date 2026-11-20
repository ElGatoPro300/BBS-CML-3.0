package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.film.replays.pov.PovTrackGroup;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/** Native reader/unsaved editor content stays editable and independent of any live book item. */
public final class PovGuiBooks extends PovTrackGroup
{
    public record State(List<PovText> pages, int page, String title, boolean signing, PovText signedBy,
        int cursor, int selection, int titleCursor, int titleSelection)
    {
        public State
        {
            pages = List.copyOf(pages);
        }
    }

    public static final class Page extends PovTrackGroup
    {
        public final KeyframeChannel<PovText> text = this.channel("text", KeyframeFactories.POV_TEXT);

        public Page(String id)
        {
            super(id);
        }
    }

    public final ValueList<Page> pages = new ValueList<>("pages")
    {
        @Override
        protected Page create(String id)
        {
            return new Page(id);
        }
    };
    public final KeyframeChannel<Integer> pageIndex = this.channel("page", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> count = this.channel("count", KeyframeFactories.INTEGER);
    public final KeyframeChannel<String> title = this.channel("title", KeyframeFactories.STRING);
    public final KeyframeChannel<Boolean> signing = this.channel("signing", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<PovText> signedBy = this.channel("signed_by", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<Integer> cursor = this.channel("cursor", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> selection = this.channel("selection", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> titleCursor = this.channel("title_cursor", KeyframeFactories.INTEGER);
    public final KeyframeChannel<Integer> titleSelection = this.channel("title_selection", KeyframeFactories.INTEGER);

    public PovGuiBooks(String id)
    {
        super(id);
        this.add(this.pages);
    }

    public Page page(int index)
    {
        while (this.pages.getList().size() <= index)
        {
            this.pages.add(new Page(String.valueOf(this.pages.getList().size())));
        }
        return this.pages.getList().get(index);
    }

    public State state(float tick)
    {
        int count = Math.max(0, Math.min(this.pages.getList().size(), PovTrackSampling.held(this.count, tick, this.pages.getList().size())));
        List<PovText> pages = new ArrayList<>();
        for (int i = 0; i < count; i++)
        {
            pages.add(this.page(i).text.interpolate(tick, PovText.empty()));
        }
        int index = Math.max(0, Math.min(Math.max(0, count - 1), PovTrackSampling.held(this.pageIndex, tick, 0)));
        return new State(pages, index, this.title.interpolate(tick, ""), PovTrackSampling.held(this.signing, tick, false),
            this.signedBy.interpolate(tick, PovText.empty()), PovTrackSampling.held(this.cursor, tick, 0), PovTrackSampling.held(this.selection, tick, 0),
            PovTrackSampling.held(this.titleCursor, tick, 0), PovTrackSampling.held(this.titleSelection, tick, 0));
    }
}
