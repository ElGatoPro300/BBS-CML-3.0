package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * Clickable breadcrumbs path bar for the texture browser (e.g. assets › models › player › skins).
 */
public class UIBreadcrumbs extends UIElement
{
    private static final int GAP = 6;
    private static final String SEPARATOR = "›";

    private record Crumb(String label, Link link)
    {}

    private final UITextureBrowser browser;
    private final List<Crumb> crumbs = new ArrayList<>();

    private final List<Integer> starts = new ArrayList<>();
    private final List<Integer> ends = new ArrayList<>();
    private int hovered = -1;

    public UIBreadcrumbs(UITextureBrowser browser)
    {
        this.browser = browser;
    }

    public void setPath(Link path)
    {
        this.crumbs.clear();

        if (path == null || path.source.isEmpty())
        {
            return;
        }

        this.crumbs.add(new Crumb(path.source, new Link(path.source, "")));

        String walked = "";

        for (String segment : path.path.split("/"))
        {
            if (segment.isEmpty())
            {
                continue;
            }

            walked += segment + "/";
            this.crumbs.add(new Crumb(segment, new Link(path.source, walked)));
        }
    }

    public Link hoveredFolder()
    {
        return this.hovered >= 0 && this.hovered < this.crumbs.size() ? this.crumbs.get(this.hovered).link() : this.browser.getPath();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context) || context.mouseButton != 0)
        {
            return false;
        }

        if (this.hovered == -2)
        {
            this.browser.navigate(new Link("", ""));
        }
        else if (this.hovered >= 0 && this.hovered < this.crumbs.size())
        {
            this.browser.navigate(this.crumbs.get(this.hovered).link());
        }
        else
        {
            this.browser.editPath();
        }

        return true;
    }

    @Override
    public void render(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        boolean inside = this.area.isInside(context);

        int boxBg = inside ? (Colors.A75 | Colors.DARKEST_GRAY) : (Colors.A50 | Colors.DARKEST_GRAY);
        int boxBorder = inside ? (Colors.A75 | Colors.DARKER_GRAY) : (Colors.A25 | Colors.DARKER_GRAY);
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), boxBg);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), boxBorder);

        context.batcher.clip(this.area, context);

        int x = this.area.x + 6;
        int textY = this.area.y + (this.area.h - font.getHeight()) / 2 + 1;
        int homeEnd = x + 16;

        this.starts.clear();
        this.ends.clear();
        this.hovered = -1;

        boolean homeHover = inside && context.mouseX < homeEnd + GAP / 2;

        if (homeHover)
        {
            this.hovered = -2;
        }

        context.batcher.icon(Icons.GLOBE, homeHover ? Colors.LIGHTEST_GRAY : Colors.WHITE, x, this.area.my() - 8);
        x = homeEnd + GAP;

        for (int i = 0; i < this.crumbs.size(); i++)
        {
            Crumb crumb = this.crumbs.get(i);
            boolean last = i == this.crumbs.size() - 1;

            context.batcher.text(SEPARATOR, x, textY, Colors.GRAY);
            x += font.getWidth(SEPARATOR) + GAP;

            int w = font.getWidth(crumb.label());
            boolean hover = inside && !homeHover && context.mouseX >= x - GAP / 2 && context.mouseX < x + w + GAP / 2;

            if (hover && !last)
            {
                this.hovered = i;
            }

            this.starts.add(x);
            this.ends.add(x + w);

            context.batcher.textShadow(crumb.label(), x, textY, last ? Colors.WHITE : (hover ? Colors.LIGHTEST_GRAY : Colors.LIGHTER_GRAY));
            x += w + GAP;
        }

        if (TextureFiles.isReadOnly(this.browser.getPath()))
        {
            context.batcher.icon(Icons.GEAR, Colors.LIGHTER_GRAY, this.area.ex() - 20, this.area.my() - 8);
        }

        context.batcher.unclip(context);

        if (this.hovered != -1)
        {
            context.setCursor(Cursors.Cursor.HAND);
        }
        else if (inside)
        {
            context.setCursor(Cursors.Cursor.TEXT);
        }

        super.render(context);
    }
}
