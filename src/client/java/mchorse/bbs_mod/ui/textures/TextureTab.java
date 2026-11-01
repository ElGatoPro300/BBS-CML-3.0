package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.resources.LinkPaths;
import mchorse.bbs_mod.textures.browser.TextureBrowserState;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.util.List;

/**
 * State and history model for an open tab in the texture browser.
 * Supports both folder browsing tabs and direct texture editing tabs.
 */
public class TextureTab
{
    private TextureBrowserState state;
    private Link selected;

    private UITextureEditor editor;

    public TextureTab(Link path)
    {
        this.state = new TextureBrowserState(path == null ? new Link("", "") : path);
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
        this.state.relocate(from, to);
        this.selected = LinkPaths.relocate(this.selected, from, to);

        if (this.editor != null)
        {
            this.setEditorLink(LinkPaths.relocate(this.getEditorLink(), from, to));
        }
    }

    public TextureBrowserState getState()
    {
        return this.state;
    }

    public Link getPath()
    {
        return this.state.current().path;
    }

    public void setPath(Link path)
    {
        this.state.navigate(path == null ? new Link("", "") : path);
    }

    public List<Link> getHistory()
    {
        return this.state.history().stream().map(visit -> visit.path).toList();
    }

    public int getHistoryIndex()
    {
        return this.state.index();
    }

    public void setHistoryIndex(int index)
    {
        this.state.move(index);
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

        if (this.getPath() == null || this.getPath().source.isEmpty())
        {
            return "assets";
        }

        if (this.getPath().path.isEmpty())
        {
            return this.getPath().source;
        }

        String name = StringUtils.fileName(this.getPath().path);

        return name.isEmpty() ? this.getPath().source : name;
    }

    public Icon getIcon()
    {
        if (this.isEditor())
        {
            return Icons.IMAGE;
        }

        if (this.getPath() == null || this.getPath().source.isEmpty())
        {
            return Icons.GLOBE;
        }

        return Icons.FOLDER;
    }

    public TextureTab copy()
    {
        TextureTab tab = new TextureTab(this.getPath());

        tab.selected = this.selected;
        tab.state = this.state.copy();

        return tab;
    }
}
