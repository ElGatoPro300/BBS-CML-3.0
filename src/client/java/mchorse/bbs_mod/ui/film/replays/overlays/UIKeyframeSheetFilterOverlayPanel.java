package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Filter overlay for timeline keyframe sheets with live search, bulk All/None/Invert
 * actions, and a visible track counter.
 */
public class UIKeyframeSheetFilterOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int CONTROL_HEIGHT = 20;
    private static final int FOOTER_HEIGHT = 16;

    private final Set<String> disabled;
    private final List<TrackEntry> entries = new ArrayList<>();
    private final UITextbox search;
    private final UIScrollView scrollView;
    private final UILabel emptyLabel;
    private final UILabel countLabel;

    public UIKeyframeSheetFilterOverlayPanel(Set<String> disabled, Set<String> keys)
    {
        this(disabled, keys, null);
    }

    public UIKeyframeSheetFilterOverlayPanel(Set<String> disabled, Set<String> keys, Map<String, Integer> keyToColor)
    {
        this(disabled, keys, keyToColor, Map.of());
    }

    public UIKeyframeSheetFilterOverlayPanel(Set<String> disabled, Set<String> keys, Map<String, Integer> keyToColor, Map<String, IKey> labels)
    {
        super(UIKeys.FILM_REPLAY_FILTER_SHEETS_TITLE);

        this.disabled = disabled;
        this.resizable(280, 220);

        this.search = new UITextbox(128, (text) -> this.applyFilter());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(CONTROL_HEIGHT);

        UIButton allButton = new UIButton(UIKeys.FILM_REPLAY_FILTER_ALL, (b) -> this.setAllFiltered(true));
        UIButton noneButton = new UIButton(UIKeys.FILM_REPLAY_FILTER_NONE, (b) -> this.setAllFiltered(false));
        UIButton invertButton = new UIButton(UIKeys.FILM_REPLAY_FILTER_INVERT, (b) -> this.invertFiltered());
        UIElement actionsRow = UI.row(4, allButton, noneButton, invertButton);

        actionsRow.relative(this.content).xy(PADDING, PADDING + CONTROL_HEIGHT + 4).w(1F, -PADDING * 2).h(CONTROL_HEIGHT);

        int listTop = PADDING + CONTROL_HEIGHT * 2 + 8;

        this.scrollView = UI.scrollView(4, 4);
        this.scrollView.relative(this.content).xy(PADDING, listTop).w(1F, -PADDING * 2).h(1F, -(listTop + FOOTER_HEIGHT + 6));

        this.emptyLabel = UI.label(UIKeys.FILM_REPLAY_FILTER_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.scrollView).xy(6, 0).w(1F, -12).h(1F);

        this.countLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.countLabel.relative(this.content).x(PADDING + 2).y(1F, -(FOOTER_HEIGHT + 2)).w(1F, -PADDING * 2 - 4).h(FOOTER_HEIGHT);

        for (String key : keys)
        {
            int color = keyToColor != null && keyToColor.containsKey(key) ? keyToColor.get(key) : UIReplaysEditor.getColor(key);
            IKey label = labels != null ? labels.getOrDefault(key, IKey.constant(key)) : IKey.constant(key);
            UICoolToggle toggle = new UICoolToggle(key, label, color, (b) ->
            {
                if (b.getValue())
                {
                    this.disabled.remove(key);
                }
                else
                {
                    this.disabled.add(key);
                }

                this.updateCountLabel();
            });

            toggle.h(UIConstants.CONTROL_HEIGHT);
            toggle.setValue(!this.disabled.contains(key));
            this.entries.add(new TrackEntry(key, label, toggle));
        }

        this.content.add(this.search, actionsRow, this.scrollView, this.emptyLabel, this.countLabel);
        this.applyFilter();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.search);
    }

    private void applyFilter()
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);

        this.scrollView.removeAll();

        int matched = 0;

        for (TrackEntry entry : this.entries)
        {
            if (entry.matches(query))
            {
                entry.toggle.setValue(!this.disabled.contains(entry.key));
                this.scrollView.add(entry.toggle);
                matched++;
            }
        }

        this.emptyLabel.setVisible(matched == 0);
        this.scrollView.resize();
        this.updateCountLabel();
    }

    private void setAllFiltered(boolean visible)
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);

        for (TrackEntry entry : this.entries)
        {
            if (!entry.matches(query))
            {
                continue;
            }

            if (visible)
            {
                this.disabled.remove(entry.key);
            }
            else
            {
                this.disabled.add(entry.key);
            }

            entry.toggle.setValue(visible);
        }

        this.updateCountLabel();
    }

    private void invertFiltered()
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);

        for (TrackEntry entry : this.entries)
        {
            if (!entry.matches(query))
            {
                continue;
            }

            boolean nextVisible = this.disabled.contains(entry.key);

            if (nextVisible)
            {
                this.disabled.remove(entry.key);
            }
            else
            {
                this.disabled.add(entry.key);
            }

            entry.toggle.setValue(nextVisible);
        }

        this.updateCountLabel();
    }

    private void updateCountLabel()
    {
        int visibleCount = 0;

        for (TrackEntry entry : this.entries)
        {
            if (!this.disabled.contains(entry.key))
            {
                visibleCount++;
            }
        }

        this.countLabel.label = UIKeys.FILM_REPLAY_FILTER_COUNT.format(visibleCount, this.entries.size());
    }

    private static final class TrackEntry
    {
        private final String key;
        private final IKey label;
        private final UICoolToggle toggle;

        private TrackEntry(String key, IKey label, UICoolToggle toggle)
        {
            this.key = key;
            this.label = label;
            this.toggle = toggle;
        }

        private boolean matches(String query)
        {
            if (query.isEmpty())
            {
                return true;
            }

            return this.key.toLowerCase(Locale.ROOT).contains(query)
                || this.label.get().toLowerCase(Locale.ROOT).contains(query);
        }
    }

    public static class UICoolToggle extends UIToggle
    {
        private String key;
        private int color;

        public UICoolToggle(String key, IKey label, int color, Consumer<UIToggle> callback)
        {
            super(label, callback);

            this.key = key;
            this.color = color;
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            int x = this.area.x;
            int y = this.area.y;
            int w = this.area.w;
            int h = this.area.h;
            Icon icon = UIReplaysEditor.getIcon(this.key);

            context.batcher.box(x, y, x + 2, y + h, Colors.A100 | this.color);
            context.batcher.gradientHBox(x + 2, y, x + 24, y + h, Colors.A25 | this.color, this.color);
            context.batcher.icon(icon, x + 2, y + h / 2, 0F, 0.5F);

            this.area.x += 20;
            this.area.w -= 20;

            super.renderSkin(context);

            this.area.x = x;
            this.area.w = w;
        }
    }
}
