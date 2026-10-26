import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.DockPlacementMath;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dock.DockLayoutHost;
import mchorse.bbs_mod.ui.dock.DockPanelDragController;
import mchorse.bbs_mod.ui.dock.DockStackTabs;
import mchorse.bbs_mod.ui.dock.FilmDockLayout;
import mchorse.bbs_mod.ui.dock.UIFloatingDockWindow;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Development checks use isolated hosts and never write user workspace settings. */
public final class DockPrecisionCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args)
    {
        require(DockPlacementMath.dropEdge(1000, 200, 20, 2, 0.2F) == EditorLayoutNode.EDGE_TOP,
            "Corner incorrectly preferred horizontal axis over closest edge");
        require(DockPlacementMath.dropEdge(1000, 200, 500, 100, 0.2F) == -1, "Center became a split");
        require(DockPlacementMath.dragRatio(0.5F, 100F, 1000F, true) == 0.51F, "Fine drag did not scale motion");
        require(DockPlacementMath.snapRatio(0.496F, 1000F) == 0.5F, "Half snap failed");
        require(DockPlacementMath.snapRatio(0.48F, 1000F) == 0.48F, "Snap captured a distant ratio");
        DockPlacementMath.SplitterDrag gesture = new DockPlacementMath.SplitterDrag();
        gesture.begin(0.496F, 300F);
        require(gesture.update(300F, 1000F, false, true) == 0.5F, "Stationary snap failed");
        require(gesture.update(300F, 1000F, true, false) == 0.496F, "Snap destroyed unsnapped progress");
        EditorLayoutNode root = new EditorLayoutNode.StackNode(List.of("a", "b", "c"), "a");
        EditorLayoutNode next = EditorLayoutNode.copyWithInsertStackAt(root, "a", "c", true);
        require(((EditorLayoutNode.StackNode) next).getPanelIds().equals(List.of("c", "a", "b")), "Before insertion failed");
        next = EditorLayoutNode.copyWithInsertStackAt(next, "b", "c", false);
        require(((EditorLayoutNode.StackNode) next).getPanelIds().equals(List.of("a", "b", "c")), "After insertion failed");
        require(EditorLayoutNode.copyWithInsertStackAt(root, "c", "c", true) == root, "Self drop mutated tree");
        require(EditorLayoutNode.copyWithInsertStackAt(root, "missing", "c", true) == root, "Invalid target lost source panel");
        require(((EditorLayoutNode.StackNode) EditorLayoutNode.fromData(next.toData())).getPanelIds().equals(List.of("a", "b", "c")),
            "Tab order did not survive serialization");
        System.out.println("PASS: nearest edge, fine motion, optional snapping, tab order and serialization");
    }

    private static UIBaseMenu menu(DrawContext draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1100, 800);
        return menu;
    }

    private static void drag(UIBaseMenu menu, UIElement owner, int x, int y, int dx, int dy)
    {
        require(menu.mouseClicked(x, y, 0), "Drag did not reach a handle");
        menu.context.setMouse(x + dx, y + dy, 0);
        menu.context.pushViewport(menu.viewport);
        try
        {
            owner.render(menu.context);
        }
        finally
        {
            menu.context.popViewport();
        }
        menu.mouseReleased(x + dx, y + dy, 0);
    }

    private static void previews(DrawContext draw, EditorLayoutNode initial, String source, String target)
    {
        for (int edge = 0; edge < 4; edge++)
        {
            UIBaseMenu menu = menu(draw);
            Host host = new Host(menu, initial);
            FilmDockLayout layout = new FilmDockLayout(host);
            layout.installDragHandles();
            layout.setup(true);
            Area area = host.panels.get(target).area;
            int x = edge == 0 ? area.x + 1 : edge == 1 ? area.ex() - 2 : area.mx();
            int y = edge == 2 ? area.y + 1 : edge == 3 ? area.ey() - 2 : area.my();
            DockPanelDragController controller = layout.getDragController();
            controller.startPanelDrag(source, x, y);
            Area preview = controller.getDropPreviewArea();
            require(preview != null, "Drop has no preview");
            int[] expected = {preview.x, preview.y, preview.w, preview.h};
            controller.endPanelDrag();
            Area placed = host.panels.get(source).area;
            require(placed.x == expected[0] && placed.y == expected[1] && placed.w == expected[2] && placed.h == expected[3],
                "Drop preview differed from final geometry on edge " + edge);
            require(layout.undoLayout() && host.root == initial, "Layout undo did not restore the previous tree");
        }
    }

    private static void tabsAndSplitters(DrawContext draw)
    {
        UIBaseMenu menu = menu(draw);
        Host host = new Host(menu, new EditorLayoutNode.StackNode(List.of("a", "b", "c"), "a"));
        FilmDockLayout layout = new FilmDockLayout(host);
        layout.installDragHandles();
        layout.setup(true);
        DockStackTabs tabs = layout.getDockStackTabs().get(0);
        layout.startPanelDrag("c", tabs.area.x + 2, tabs.area.my());
        require(layout.getDragController().getInsertionTabs() == tabs, "Tab strip did not accept insertion");
        layout.endPanelDrag();
        require(((EditorLayoutNode.StackNode) host.root).getPanelIds().equals(List.of("c", "a", "b")), "Tab drop did not insert before target");
        host.locked = true;
        layout.startPanelDrag("b", tabs.area.x + 2, tabs.area.my());
        require(layout.getDragController().getDraggingPanelId() == null, "Locked layout accepted drag");

        menu = menu(draw);
        host = new Host(menu, new EditorLayoutNode.SplitterNode(false, 0.5F,
            new EditorLayoutNode.PanelNode("a"), new EditorLayoutNode.PanelNode("b")));
        layout = new FilmDockLayout(host);
        layout.setup(true);
        UIDraggable splitter = host.parent.getChildren(UIDraggable.class).get(0);
        drag(menu, splitter, splitter.area.x + 1, splitter.area.my(), 0, 0);
        require(host.getSplitters().get(0).getRatio() == 0.5F, "Splitter jumped on grab");
        float before = host.getSplitters().get(0).getRatio();
        drag(menu, splitter, splitter.area.x + 1, splitter.area.my(), 27, 0);
        require(Math.abs(host.getSplitters().get(0).getRatio() - before - 27F / host.parent.area.w) < 0.00001F,
            "Splitter lost its grab offset");
        require(layout.undoLayout() && host.getSplitters().get(0).getRatio() == before, "Splitter drag undo failed");
        host.root = new EditorLayoutNode.SplitterNode(true, 0.5F,
            new EditorLayoutNode.PanelNode("a"), new EditorLayoutNode.PanelNode("b"));
        layout.setup(true);
        splitter = host.parent.getChildren(UIDraggable.class).get(0);
        drag(menu, splitter, splitter.area.mx(), splitter.area.y + 1, 0, 23);
        require(Math.abs(host.getSplitters().get(0).getRatio() - 0.5F - 23F / host.parent.area.h) < 0.00001F,
            "Splitter kept its old drag axis after re-docking");
        System.out.println("PASS: tab insertion, layout lock, splitter grab offset and undo");
    }

    private static void floating(DrawContext draw)
    {
        for (int edges : new int[] {1, 2, 4, 8, 5, 6, 9, 10})
        {
            UIBaseMenu menu = menu(draw);
            Vector4f saved = new Vector4f(200F, 150F, 400F, 300F);
            UIFloatingDockWindow window = new UIFloatingDockWindow(UIKeys.CONFIG_TITLE, new UIElement(),
                () -> saved, value -> saved.set(value), () -> false, () -> {}, () -> {}, () -> {});
            menu.getRoot().add(window);
            menu.getRoot().resize();
            boolean left = (edges & 1) != 0;
            boolean right = (edges & 2) != 0;
            boolean top = (edges & 4) != 0;
            boolean bottom = (edges & 8) != 0;
            int x = left ? window.area.x + 1 : right ? window.area.ex() - 2 : window.area.mx();
            int y = top ? window.area.y + 1 : bottom ? window.area.ey() - 2 : window.area.my();
            drag(menu, window, x, y, 17, 13);
            require(saved.x == 200F + (left ? 17 : 0) && saved.y == 150F + (top ? 13 : 0)
                && saved.z == 400F + (left ? -17 : right ? 17 : 0)
                && saved.w == 300F + (top ? -13 : bottom ? 13 : 0), "Floating resize failed at edge " + edges);
        }
        System.out.println("PASS: floating window eight resize directions and saved bounds");
    }

    private static void check(DrawContext draw)
    {
        main(new String[0]);
        previews(draw, EditorLayoutNode.defaultFilmLayout(), "replaysList", "preview");
        previews(draw, EditorLayoutNode.defaultParticleLayout(), "molang", "preview");
        tabsAndSplitters(draw);
        floating(draw);
        System.out.println("PASS: exact drop previews for Film and particles");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.getOverlay() == null)
                {
                    this.tested = true;
                    boolean shaders = Iris.getIrisConfig().areShadersEnabled();
                    String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    try
                    {
                        check(draw);
                        if (Boolean.getBoolean("bbs.dockCheck.shaders"))
                        {
                            Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                            Iris.getIrisConfig().setShadersEnabled(true);
                            Iris.getPipelineManager().destroyPipeline();
                            Iris.loadShaderpack();
                            Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                            require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pack did not load");
                            check(draw);
                            System.out.println("PASS: dock checks with shader pipeline loaded");
                        }
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: dock precision regression");
                        error.printStackTrace();
                    }
                    finally
                    {
                        Iris.getIrisConfig().setShaderPackName(pack);
                        Iris.getIrisConfig().setShadersEnabled(shaders);
                        client.scheduleStop();
                    }
                }
            }));
    }

    private static final class Host implements DockLayoutHost
    {
        private final UIBaseMenu menu;
        private final UIElement parent = new UIElement();
        private final Map<String, UIElement> panels = new LinkedHashMap<>();
        private EditorLayoutNode root;
        private boolean locked;
        private Set<String> hidden = new HashSet<>();

        private Host(UIBaseMenu menu, EditorLayoutNode root)
        {
            this.menu = menu;
            this.root = root;
            this.parent.relative(menu.getRoot()).xy(31, 47).wh(1001, 701);
            Map<String, float[]> cells = new LinkedHashMap<>();
            root.computeBounds(0F, 0F, 1F, 1F, cells);
            for (String id : cells.keySet())
            {
                UIElement panel = new UIElement();
                this.panels.put(id, panel);
                this.parent.add(panel);
            }
            menu.getRoot().add(this.parent);
            menu.getRoot().resize();
        }

        public UIElement getDockParent()
        {
            return this.parent;
        }
        public Map<String, UIElement> getDockPanels()
        {
            return this.panels;
        }
        public UIElement getSplitterInsertAnchor()
        {
            return this.panels.values().iterator().next();
        }
        public boolean isLayoutLocked()
        {
            return this.locked;
        }
        public EditorLayoutNode getLayoutRoot()
        {
            return this.root;
        }
        public void setLayoutRoot(EditorLayoutNode root)
        {
            this.root = root;
        }
        public List<EditorLayoutNode.SplitterNode> getSplitters()
        {
            List<EditorLayoutNode.SplitterNode> result = new ArrayList<>();
            EditorLayoutNode.collectSplitters(this.root, result);
            return result;
        }
        public void setSplitterRatio(int index, float ratio)
        {
            this.root = EditorLayoutNode.copyWithSplitterRatios(this.root, Map.of(this.getSplitters().get(index), ratio));
        }
        public EditorLayoutNode ensureRequiredPanels(EditorLayoutNode root)
        {
            return root;
        }
        public Icon getDockPanelIcon(String id)
        {
            return Icons.FILM;
        }
        public IKey getDockPanelLabel(String id)
        {
            return UIKeys.CONFIG_TITLE;
        }
        public Set<String> getHiddenDockPanels()
        {
            return this.hidden;
        }
        public void setHiddenDockPanels(Set<String> hidden)
        {
            this.hidden = hidden;
        }
        public void onDockLayoutApplied()
        {
        }
        public void onSplitterDragEnd()
        {
        }
        public void requestDockResize()
        {
            this.menu.getRoot().resize();
        }
        public UIContext getDockContext()
        {
            return this.menu.context;
        }
    }
}
