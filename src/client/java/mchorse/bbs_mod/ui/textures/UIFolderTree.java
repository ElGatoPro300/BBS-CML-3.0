package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Collapsible hierarchical folder tree on the left of the texture browser.
 * Windows 11 Explorer style organization:
 * 1. Acceso rápido (Quick Access / Pinned favorites)
 * 2. BBS primary resource folders (assets)
 * 3. Minecraft resources (minecraft)
 * 4. Other network/custom sources
 */
public class UIFolderTree extends UIList<UIFolderTree.Node>
{
    public static final int ROW = 18;
    public static final int INDENT = 12;

    public enum Kind
    {
        HEADER, RECENT_HEADER, PIN, RECENT, FOLDER
    }

    public record Node(Link link, String title, int depth, boolean branch, boolean expanded, Kind kind)
    {
        public static Node folder(Link link, String title, int depth, boolean branch, boolean expanded)
        {
            return new Node(link, title, depth, branch, expanded, Kind.FOLDER);
        }

        public static Node pin(Link link)
        {
            return new Node(link, null, 1, false, false, Kind.PIN);
        }

        public static Node header(String title, boolean expanded)
        {
            return new Node(new Link("", ""), title, 0, true, expanded, Kind.HEADER);
        }

        public boolean pin()
        {
            return this.kind == Kind.PIN;
        }

        public boolean header()
        {
            return this.kind == Kind.HEADER || this.kind == Kind.RECENT_HEADER;
        }

        public boolean folder()
        {
            return this.kind == Kind.FOLDER;
        }
    }

    private final IFolderTreeHost browser;
    private final Set<Link> expandedFolds = new HashSet<>();
    private final TextureFolderListing folders = new TextureFolderListing();
    private boolean recentExpanded = true;
    private boolean pinsExpanded = true;
    private Node contextNode;

    public UIFolderTree(IFolderTreeHost browser)
    {
        super((list) -> {});

        this.browser = browser;
        this.scroll.scrollItemSize = ROW;
        this.scroll.scrollSpeed = ROW * 2;
        this.context(this::buildContextMenu);

        /* Default expand BBS assets and Minecraft folders */
        this.expandedFolds.add(new Link("assets", ""));
        this.expandedFolds.add(new Link("minecraft", ""));
    }

    public void refresh()
    {
        this.folders.clear();
        this.rebuild();
    }

    public void reveal(Link path)
    {
        if (path != null && !path.source.isEmpty())
        {
            Link folder = TextureEntry.folderLink(path);

            while (!folder.path.isEmpty())
            {
                this.expandedFolds.add(folder);
                folder = TextureEntry.folderLink(folder.parent());
            }

            this.expandedFolds.add(new Link(path.source, ""));
        }

        this.rebuild();
    }

    public void rebuild()
    {
        double savedScroll = this.scroll.getScroll();

        this.clear();

        /* 1. Quick Access (Pinned folders) */
        List<Link> pinned = TexturePins.getPins();

        this.add(Node.header(UIKeys.TEXTURES_BROWSER_QUICK_ACCESS.get(), this.pinsExpanded));

        if (this.pinsExpanded)
        {
            for (Link pin : pinned)
            {
                this.add(Node.pin(pin));
            }
        }

        this.add(new Node(new Link("", ""), UIKeys.TEXTURES_BROWSER_RECENT.get(), 0, true, this.recentExpanded, Kind.RECENT_HEADER));

        if (this.recentExpanded)
        {
            for (Link recent : BBSSettings.textureBrowser.recent())
            {
                this.add(new Node(recent, null, 1, false, false, Kind.RECENT));
            }
        }

        /* 2. BBS primary resources */
        if (BBSMod.getProvider().getSourceKeys().contains("assets"))
        {
            this.addBranch(new Link("assets", ""), 0, UIKeys.TEXTURES_BROWSER_BBS_ASSETS.get());
        }

        /* 3. Minecraft vanilla resources */
        if (BBSMod.getProvider().getSourceKeys().contains("minecraft"))
        {
            this.addBranch(new Link("minecraft", ""), 0, "Minecraft");
        }

        /* 4. Other registered sources (http, https, etc.) */
        List<String> otherSources = new ArrayList<>();

        for (String source : BBSMod.getProvider().getSourceKeys())
        {
            if (!source.equals("assets") && !source.equals("minecraft"))
            {
                otherSources.add(source);
            }
        }

        otherSources.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        for (String source : otherSources)
        {
            this.addBranch(new Link(source, ""), 0, source);
        }

        this.update();
        this.scroll.setScroll(savedScroll);
        this.scroll.clamp();
    }

    private void addBranch(Link folder, int depth, String customTitle)
    {
        boolean branch = this.isBranch(folder);
        boolean open = branch && this.expandedFolds.contains(folder);

        this.add(Node.folder(folder, customTitle, depth, branch, open));

        if (!open)
        {
            return;
        }

        List<Link> children = this.folders.children(folder);

        for (Link child : children)
        {
            this.addBranch(child, depth + 1, null);
        }
    }

    private boolean isBranch(Link folder)
    {
        return this.folders.hasChildren(folder);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.folders.poll())
        {
            this.rebuild();
        }

        super.render(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int index = this.getHoveredIndex(context);

            if (index >= 0 && index < this.list.size())
            {
                Node node = this.list.get(index);
                int rx = context.mouseX - this.area.x;
                int arrowX = 4 + node.depth * INDENT;

                if (node.branch && rx >= arrowX && rx < arrowX + 12)
                {
                    if (node.header())
                    {
                        if (node.kind() == Kind.RECENT_HEADER) this.recentExpanded = !this.recentExpanded;
                        else this.pinsExpanded = !this.pinsExpanded;
                    }
                    else
                    {
                        if (this.expandedFolds.contains(node.link))
                        {
                            this.expandedFolds.remove(node.link);
                        }
                        else
                        {
                            this.expandedFolds.add(node.link);
                        }
                    }

                    this.rebuild();
                    return true;
                }

                if (node.header())
                {
                    if (node.kind() == Kind.RECENT_HEADER) this.recentExpanded = !this.recentExpanded;
                        else this.pinsExpanded = !this.pinsExpanded;
                    this.rebuild();
                    return true;
                }

                if (!node.header())
                {
                    this.browser.navigate(node.link);
                    return true;
                }
            }
        }

        return super.subMouseClicked(context);
    }

    public Link hoveredFolder(UIContext context)
    {
        int index = this.getHoveredIndex(context);

        if (this.area.isInside(context) && index >= 0 && index < this.list.size())
        {
            Node node = this.list.get(index);
            return node.header() ? null : node.link();
        }

        return null;
    }

    private void buildContextMenu(ContextMenuManager menu)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        int index = this.getHoveredIndex(context);

        if (index >= 0 && index < this.list.size())
        {
            this.contextNode = this.list.get(index);

            if (this.contextNode.pin())
            {
                menu.action(Icons.ADD, UIKeys.TEXTURES_BROWSER_OPEN_IN_NEW_TAB, () -> this.browser.openTab(this.contextNode.link));
                menu.action(Icons.CLOSE, UIKeys.TEXTURES_BROWSER_UNPIN, () ->
                {
                    TexturePins.unpin(this.contextNode.link);
                    this.rebuild();
                });

                File file = TextureFiles.existingFolder(this.contextNode.link);

                if (file != null)
                {
                    menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file));
                }
            }
            else if (!this.contextNode.header())
            {
                menu.action(Icons.ADD, UIKeys.TEXTURES_BROWSER_OPEN_IN_NEW_TAB, () -> this.browser.openTab(this.contextNode.link));

                boolean pinned = TexturePins.isPinned(this.contextNode.link);

                menu.action(Icons.BOOKMARK, pinned ? UIKeys.TEXTURES_BROWSER_UNPIN : UIKeys.TEXTURES_BROWSER_PIN, () ->
                {
                    TexturePins.toggle(this.contextNode.link);
                    this.rebuild();
                });

                File file = TextureFiles.existingFolder(this.contextNode.link);

                if (file != null)
                {
                    menu.action(Icons.FOLDER, UIKeys.TEXTURE_OPEN_FOLDER, () -> UIUtils.openFolder(file));
                }
            }
        }
    }

    public static Icon getFolderIcon(Link link)
    {
        if (link == null)
        {
            return Icons.FOLDER;
        }

        String path = link.path.toLowerCase();

        if (path.isEmpty())
        {
            if (link.source.equals("minecraft"))
            {
                return Icons.BLOCK;
            }
            else if (link.source.equals("http") || link.source.equals("https"))
            {
                return Icons.SERVER;
            }

            return Icons.FOLDER;
        }

        if (path.startsWith("textures"))
        {
            return Icons.IMAGE;
        }
        else if (path.startsWith("models"))
        {
            return Icons.POSE;
        }
        else if (path.startsWith("particles"))
        {
            return Icons.SPHERE;
        }
        else if (path.startsWith("sounds") || path.startsWith("audio"))
        {
            return Icons.SOUND;
        }
        else if (path.startsWith("fonts"))
        {
            return Icons.FONT;
        }
        else if (path.startsWith("video"))
        {
            return Icons.PLAY;
        }
        else if (path.startsWith("strings"))
        {
            return Icons.CODE;
        }
        else if (path.startsWith("structures"))
        {
            return Icons.BLOCK;
        }

        return Icons.FOLDER;
    }

    private String getNodeName(Node node)
    {
        if (node.title != null)
        {
            return node.title;
        }

        if (node.link.path.isEmpty())
        {
            return node.link.source;
        }

        String raw = StringUtils.fileName(node.link.path).replace("/", "");

        if (node.pin() && node.link.source.equals("minecraft"))
        {
            return "minecraft: " + raw;
        }

        return raw;
    }

    @Override
    public void renderListElement(UIContext context, Node element, int i, int x, int y, boolean hover, boolean selected)
    {
        FontRenderer font = context.batcher.getFont();
        boolean active = !element.header() && element.link.equals(this.browser.getCurrent());

        if (active)
        {
            TextureEditorStyle.selectionGradient(context.batcher, x, y, x + this.area.w, y + ROW);
        }
        else if (hover)
        {
            context.batcher.box(x, y, x + this.area.w, y + ROW, TextureEditorStyle.hover());
        }

        int nx = x + 4 + element.depth * INDENT;
        int textY = y + (ROW - font.getHeight()) / 2 + 1;

        if (element.branch)
        {
            Icon chevron = element.expanded ? Icons.VERTICAL_ARROW : Icons.HORIZONTAL_ARROW;

            context.batcher.icon(chevron, hover || active ? Colors.WHITE : Colors.LIGHTER_GRAY, nx, y + (ROW - chevron.h) / 2);
        }

        nx += 12;

        if (element.header())
        {
            context.batcher.icon(Icons.FAVORITE, Colors.YELLOW, nx, y + (ROW - 16) / 2);
            context.batcher.textShadow(this.getNodeName(element), nx + 16, textY, Colors.WHITE);
        }
        else if (element.pin())
        {
            Icon icon = getFolderIcon(element.link);
            context.batcher.icon(icon, Colors.YELLOW, nx, y + (ROW - 16) / 2);

            String name = this.getNodeName(element);
            context.batcher.textShadow(name, nx + 16, textY, active ? Colors.WHITE : (hover ? Colors.WHITE : Colors.LIGHTEST_GRAY));
        }
        else
        {
            Icon icon = getFolderIcon(element.link);
            int iconColor = hover || active ? Colors.WHITE : (element.depth == 0 ? Colors.WHITE : Colors.LIGHTEST_GRAY);

            context.batcher.icon(icon, iconColor, nx, y + (ROW - 16) / 2);

            String name = this.getNodeName(element);
            context.batcher.textShadow(name, nx + 16, textY, active ? Colors.WHITE : (hover ? Colors.WHITE : Colors.LIGHTEST_GRAY));
        }
    }
}
