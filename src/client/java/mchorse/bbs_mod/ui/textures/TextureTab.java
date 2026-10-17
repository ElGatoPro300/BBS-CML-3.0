package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.ArrayList;
import java.util.List;

/**
 * State and history model for an open tab in the texture browser.
 * Supports both folder browsing tabs and direct texture editing tabs.
 */
public class TextureTab
{
    private Link path;
    private final List<Link> history = new ArrayList<>();
    private int historyIndex = -1;
    private Link selected;

    private UITextureEditor editor;

    public TextureTab(Link path)
    {
        this.setPath(path == null ? new Link("", "") : path);
    }

    public boolean isEditor()
    {
        return this.editor != null;
    }

    public Link getEditorLink()
    {
        return this.editor == null ? null : this.editor.getTexture();
    }

    public void setEditorLink(Link link)
    {
        if (this.editor != null)
        {
            this.editor.setTextureLink(link);
        }
    }

    public UITextureEditor getEditor()
    {
        return this.editor;
    }

    public Pixels getPixels()
    {
        return this.editor == null ? null : this.editor.getPixels();
    }

    public void setEditor(UITextureEditor editor)
    {
        this.closeEditor();

        this.editor = editor;
    }

    public void closeEditor()
    {
        if (this.editor != null)
        {
            this.editor.removeFromParent();
            this.editor.closeDocument();
            this.editor = null;
        }

    }

    public void relocate(Link from, Link to)
    {
        this.path = LinkPaths.relocate(this.path, from, to);
        this.selected = LinkPaths.relocate(this.selected, from, to);
        this.history.replaceAll((link) -> LinkPaths.relocate(link, from, to));

        if (this.editor != null)
        {
            this.setEditorLink(LinkPaths.relocate(this.getEditorLink(), from, to));
        }
    }

    public Link getPath()
    {
        return this.path;
    }

    public void setPath(Link path)
    {
        this.path = path == null ? new Link("", "") : path;

        if (this.history.isEmpty() || !this.history.get(this.historyIndex).equals(this.path))
        {
            while (this.history.size() > this.historyIndex + 1)
            {
                this.history.remove(this.history.size() - 1);
            }

            this.history.add(this.path);
            this.historyIndex = this.history.size() - 1;
        }
    }

    public List<Link> getHistory()
    {
        return this.history;
    }

    public int getHistoryIndex()
    {
        return this.historyIndex;
    }

    public void setHistoryIndex(int index)
    {
        this.historyIndex = index;

        if (index >= 0 && index < this.history.size())
        {
            this.path = this.history.get(index);
        }
    }

    public Link getSelected()
    {
        return this.selected;
    }

    public void setSelected(Link selected)
    {
        this.selected = selected;
    }

    public String getTitle()
    {
        if (this.isEditor())
        {
            String name = StringUtils.fileName(this.getEditorLink().path);

            if (this.editor != null && this.editor.isDirty())
            {
                name += "*";
            }

            return name;
        }

        if (this.path == null || this.path.source.isEmpty())
        {
            return "assets";
        }

        if (this.path.path.isEmpty())
        {
            return this.path.source;
        }

        String name = StringUtils.fileName(this.path.path);

        return name.isEmpty() ? this.path.source : name;
    }

    public Icon getIcon()
    {
        if (this.isEditor())
        {
            return Icons.IMAGE;
        }

        if (this.path == null || this.path.source.isEmpty())
        {
            return Icons.GLOBE;
        }

        return Icons.FOLDER;
    }

    public TextureTab copy()
    {
        TextureTab tab = new TextureTab(this.path);

        tab.selected = this.selected;
        tab.history.clear();
        tab.history.addAll(this.history);
        tab.historyIndex = this.historyIndex;

        return tab;
    }
}
