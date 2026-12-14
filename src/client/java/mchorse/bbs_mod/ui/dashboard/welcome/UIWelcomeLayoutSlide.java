package mchorse.bbs_mod.ui.dashboard.welcome;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.FilmLayoutPresets;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Slide: the layout the film editor starts with, drawn as the boxes of its panels, or the default one. */
public class UIWelcomeLayoutSlide extends UIElement
{
    /** Which card was picked: a layout of the list, or -1 for the default one. */
    private int selected = -1;

    public UIWelcomeLayoutSlide()
    {
        super();

        UILabel title = UI.label(UIKeys.WELCOME_LAYOUT_TITLE).labelAnchor(0.5F, 0.5F);
        UILabel subtitle = UI.label(UIKeys.WELCOME_LAYOUT_DESC).labelAnchor(0.5F, 0.5F);
        UIElement cards = new UIElement();

        subtitle.color(Colors.LIGHTER_GRAY, true);
        cards.row(8);

        for (FilmLayoutPresets.Layout layout : FilmLayoutPresets.Layout.values())
        {
            cards.add(new Card(layout.ordinal(), layout.label, layout));
        }

        cards.add(new Card(-1, UIKeys.WELCOME_LAYOUT_DEFAULT, null));
        title.relative(this).x(0.5F).y(12).w(1F).h(18).anchor(0.5F, 0F);
        subtitle.relative(this).x(0.5F).y(36).w(1F).h(14).anchor(0.5F, 0F);
        cards.relative(this).x(0.5F).y(66).w(316).h(78).anchor(0.5F, 0F);
        this.add(title, subtitle, cards);
    }

    /** One choice: the boxes of the panels of a layout (or of the default one) over its name. */
    private class Card extends UIElement
    {
        private final int index;
        private final IKey label;
        private final EditorLayoutNode root;
        private final Set<String> hidden;

        Card(int index, IKey label, FilmLayoutPresets.Layout layout)
        {
            this.index = index;
            this.label = label;
            this.root = layout == null ? EditorLayoutNode.defaultFilmLayout() : layout.root();
            this.hidden = layout == null ? Set.of() : new HashSet<>(layout.hidden);
            this.w(73).h(78);
        }

        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIWelcomeLayoutSlide.this.selected = this.index;

                if (this.index >= 0)
                {
                    FilmLayoutPresets.Layout.values()[this.index].apply();
                }
                else
                {
                    FilmLayoutPresets.restoreDefault();
                }

                UIUtils.playClick();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            boolean picked = UIWelcomeLayoutSlide.this.selected == this.index;
            int outline = picked ? Colors.A100 | 0x66ccff : hover ? 0x44ffffff : 0x22ffffff;

            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), picked ? 0x3366ccff : hover ? 0x22ffffff : 0x14ffffff);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
            this.renderPanels(context, this.area.x + 4, this.area.y + 4, this.area.w - 8, 44);

            FontRenderer font = context.batcher.getFont();
            String text = font.limitToWidth(this.label.get(), this.area.w - 4);

            context.batcher.text(text, this.area.mx(font.getWidth(text)), this.area.y + 56, hover || picked ? Colors.WHITE : Colors.LIGHTER_GRAY, true);

            super.render(context);
        }

        /** The panels as plain boxes, tinted by what they are; panels that share a place (the tabs of a stack) are one box. */
        private void renderPanels(UIContext context, int x, int y, int w, int h)
        {
            Map<String, float[]> bounds = new HashMap<>();
            Set<String> drawn = new HashSet<>();

            this.root.computeBounds(0F, 0F, 1F, 1F, bounds);

            for (Map.Entry<String, float[]> entry : bounds.entrySet())
            {
                float[] box = entry.getValue();
                String place = box[0] + "," + box[1] + "," + box[2] + "," + box[3];

                if (this.hidden.contains(entry.getKey()) || !drawn.add(place))
                {
                    continue;
                }

                int x1 = x + Math.round(box[0] * w);
                int y1 = y + Math.round(box[1] * h);
                int x2 = x + Math.round((box[0] + box[2]) * w);
                int y2 = y + Math.round((box[1] + box[3]) * h);

                context.batcher.box(x1 + 1, y1 + 1, x2 - 1, y2 - 1, Colors.A100 | tint(entry.getKey()));
            }
        }
    }

    private static int tint(String panel)
    {
        return switch (panel)
        {
            case "preview" -> 0x3b6ea8;
            case "editArea" -> 0x3f8f5a;
            case "replaysList", "replayProps" -> 0x7a4fa0;
            default -> 0xa86b2a;
        };
    }
}
