import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.ui.UISettingsOverlayPanel;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.ui.ValueOverlayLayouts;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIOpenAssetOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.UISelectFolderOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.addons.UIAddonsOverlayPanel;
import mchorse.bbs_mod.ui.dashboard.textures.UIResizeTextureOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.UIRecordOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.utils.UISetupFaceOverlayPanel;
import mchorse.bbs_mod.ui.forms.editors.utils.UIStructureOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UINumberOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UITextareaOverlayPanel;
import mchorse.bbs_mod.ui.textures.UINewTextureOverlayPanel;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Development-only checks. Window changes are saved to an isolated fixture, never user settings. */
public final class OverlayWindowCheck implements BBSAddonMod
{
    private boolean tested;

    private static final class TestWindow extends UIOverlayPanel
    {
        private final String key;

        private TestWindow(String key)
        {
            super(UIKeys.CONFIG_TITLE);
            this.key = key;
            this.resizable(200, 120);
        }

        @Override
        public String getLayoutId()
        {
            return this.key;
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static UIBaseMenu menu(GuiGraphicsExtractor draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1000, 700);
        return menu;
    }

    private static void drag(UIBaseMenu menu, UIOverlayPanel panel, int x, int y, int dx, int dy)
    {
        require(menu.mouseClicked(x, y, 0), "Drag did not reach the overlay");
        menu.context.setMouse(x + dx, y + dy, 0);
        menu.context.pushViewport(menu.viewport);
        try
        {
            panel.render(menu.context);
        }
        finally
        {
            menu.context.popViewport();
        }
        menu.mouseReleased(x + dx, y + dy, 0);
    }

    private static void inside(UIBaseMenu menu, UIOverlayPanel panel)
    {
        require(panel.area.x >= 0 && panel.area.y >= 0
            && panel.area.ex() <= menu.width && panel.area.ey() <= menu.height,
            "Window is inaccessible after viewport resize");
    }

    private static void resizeAndReopen(GuiGraphicsExtractor draw, UIOverlayPanel panel, UIOverlayPanel reopened)
    {
        UIBaseMenu menu = menu(draw);
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, panel, 520, 330);
        int x = panel.area.x;
        int y = panel.area.y;
        int width = panel.area.w;
        int height = panel.area.h;
        drag(menu, panel, panel.area.ex() - 1, panel.area.ey() - 1, 60, 40);
        require(panel.area.w == width + 60 && panel.area.h == height + 40, "Corner resize failed: " + panel.getLayoutId());
        require(panel.area.x == x && panel.area.y == y, "Corner moved the opposite edge");
        drag(menu, panel, panel.area.x + 24, panel.area.y + 10, 35, -25);
        require(panel.area.x == x + 35 && panel.area.y == y - 25
            && panel.area.w == width + 60 && panel.area.h == height + 40, "Title drag failed: " + panel.getLayoutId());
        x = panel.area.x;
        y = panel.area.y;
        width = panel.area.w;
        height = panel.area.h;
        overlay.closeItself();
        overlay = UIOverlay.addOverlay(menu.context, reopened, 520, 330);
        require(reopened.area.x == x && reopened.area.y == y
            && reopened.area.w == width && reopened.area.h == height, "Reopen forgot geometry: " + reopened.getLayoutId());
        overlay.closeItself();
    }

    private static void anchorsAndViewports(GuiGraphicsExtractor draw)
    {
        for (int anchor = 0; anchor < 3; anchor++)
        {
            UIBaseMenu menu = menu(draw);
            TestWindow panel = new TestWindow("anchor-" + anchor);
            UIOverlay overlay = anchor == 0 ? UIOverlay.addOverlayLeft(menu.context, panel, 320)
                : anchor == 1 ? UIOverlay.addOverlay(menu.context, panel, 0.5F, 0.5F)
                : UIOverlay.addOverlayRight(menu.context, panel, 320);
            int right = panel.area.ex();
            int bottom = panel.area.ey();
            drag(menu, panel, panel.area.x + 1, panel.area.y + 1, 40, 30);
            require(panel.area.ex() == right && panel.area.ey() == bottom, "Left/top resize moved opposite edge for anchor " + anchor);
            int width = panel.area.w;
            int height = panel.area.h;
            menu.resize(1200, 800);
            require(panel.area.w == width && panel.area.h == height, "Manual size still contains a percentage component");
            menu.resize(250, 150);
            inside(menu, panel);
            require(panel.area.w <= 250 && panel.area.h <= 150, "Small viewport did not fit saved geometry");
            menu.resize(1000, 700);
            require(panel.area.w == width && panel.area.h == height, "Temporary viewport shrink overwrote preferred size");
            overlay.closeItself();
        }

        UIBaseMenu menu = menu(draw);
        TestWindow panel = new TestWindow("minimum");
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, panel, 400, 300);
        int right = panel.area.ex();
        int bottom = panel.area.ey();
        drag(menu, panel, panel.area.x + 1, panel.area.y + 1, 2000, 2000);
        require(panel.area.w == 200 && panel.area.h == 120
            && panel.area.ex() == right && panel.area.ey() == bottom, "Minimum size or fixed edge failed");
        drag(menu, panel, panel.area.x + 24, panel.area.y + 10, -3000, -3000);
        inside(menu, panel);
        drag(menu, panel, panel.area.ex() - 1, panel.area.ey() - 1, 5000, 5000);
        inside(menu, panel);
        overlay.closeItself();

        panel = new TestWindow("small-viewport-move");
        overlay = UIOverlay.addOverlay(menu.context, panel, 700, 500);
        menu.resize(400, 300);
        drag(menu, panel, panel.area.x + 24, panel.area.y + 10, 10, 10);
        int x = panel.area.x;
        int y = panel.area.y;
        overlay.closeItself();
        panel = new TestWindow("small-viewport-move");
        overlay = UIOverlay.addOverlay(menu.context, panel, 700, 500);
        require(panel.area.x == x && panel.area.y == y && panel.area.w == 400 && panel.area.h == 300,
            "Moving a constrained window saved offsets against the wrong size");
        overlay.closeItself();
        System.out.println("PASS: centered/left/right anchors, percentage sizes, opposite edges, minimums and viewport recovery");
    }

    private static void diskRoundTrip(GuiGraphicsExtractor draw) throws Exception
    {
        Path file = Path.of("../build/overlay-window-check/settings.json").toAbsolutePath();
        Settings settings = new Settings(null, "overlay-check", file.toFile());
        ValueGroup category = new ValueGroup("appearance");
        category.setParent(settings);
        settings.categories.put(category.getId(), category);
        category.add(BBSSettings.overlayLayouts);
        settings.save();
        ValueOverlayLayouts restored = new ValueOverlayLayouts("overlay_layouts");
        ValueGroup restoredCategory = new ValueGroup("appearance");
        restoredCategory.add(restored);
        Settings reloaded = new Settings(null, "overlay-check", null);
        reloaded.categories.put("appearance", restoredCategory);
        reloaded.fromData(DataToString.fromString(Files.readString(file)));
        ValueOverlayLayouts.Entry expected = BBSSettings.overlayLayouts.find(UIOpenAssetOverlayPanel.class.getName());
        BBSSettings.overlayLayouts = restored;
        UIBaseMenu menu = menu(draw);
        UIOpenAssetOverlayPanel panel = new UIOpenAssetOverlayPanel(null);
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, panel, 520, 330);
        require(panel.area.w == expected.width.get() && panel.area.h == expected.height.get()
            && panel.getFlex().x.offset == expected.x.get() && panel.getFlex().y.offset == expected.y.get(),
            "Disk reload forgot Open Asset geometry");
        overlay.closeItself();
        System.out.println("PASS: isolated settings file reload preserves window sizes and positions");
    }

    private static void edgesAndDialogs(GuiGraphicsExtractor draw)
    {
        for (int edge = 0; edge < 8; edge++)
        {
            UIBaseMenu menu = menu(draw);
            TestWindow panel = new TestWindow("edge-" + edge);
            UIOverlay overlay = UIOverlay.addOverlay(menu.context, panel, 401, 301);
            boolean left = edge == 0 || edge == 4 || edge == 6;
            boolean right = edge == 1 || edge == 5 || edge == 7;
            boolean top = edge == 2 || edge == 4 || edge == 5;
            boolean bottom = edge == 3 || edge == 6 || edge == 7;
            int x = panel.area.x;
            int y = panel.area.y;
            int width = panel.area.w;
            int height = panel.area.h;
            drag(menu, panel, left ? x + 1 : right ? panel.area.ex() - 1 : panel.area.mx(),
                top ? y + 1 : bottom ? panel.area.ey() - 1 : panel.area.my(), 13, 17);
            require(panel.area.w == width + (left ? -13 : right ? 13 : 0)
                && panel.area.h == height + (top ? -17 : bottom ? 17 : 0)
                && panel.area.x == x + (left ? 13 : 0) && panel.area.y == y + (top ? 17 : 0),
                "Odd size drift on resize edge/corner " + edge);
            overlay.closeItself();
        }

        UIBaseMenu menu = menu(draw);
        UIConfirmOverlayPanel dialog = new UIConfirmOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null);
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, dialog, 320, 180);
        drag(menu, dialog, dialog.area.x + 24, dialog.area.y + 10, 50, 20);
        int x = dialog.area.x;
        int y = dialog.area.y;
        overlay.closeItself();
        dialog = new UIConfirmOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null);
        overlay = UIOverlay.addOverlay(menu.context, dialog, 320, 180);
        require(dialog.isResizable() && dialog.area.x == x && dialog.area.y == y
            && dialog.area.w == 320 && dialog.area.h == 180, "Compact dialog position or fixed size changed");
        overlay.closeItself();
        resizeAndReopen(draw, new UIConfirmOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null),
            new UIConfirmOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null));
        System.out.println("PASS: all eight resize directions at odd dimensions and resizable dialog geometry retention");
    }

    private static void adaptiveContent(DrawContext draw)
    {
        UIBaseMenu menu = menu(draw);
        UIStructureOverlayPanel structure = new UIStructureOverlayPanel(UIKeys.CONFIG_TITLE, null);
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, structure, 520, 330);
        int width = structure.list.list.area.w;
        int height = structure.list.list.area.h;
        drag(menu, structure, structure.area.ex() - 1, structure.area.ey() - 1, 80, 60);
        require(structure.list.list.area.w == width + 80 && structure.list.list.area.h == height + 60,
            "Structure picker list did not grow with its window");
        require(structure.list.list.area.ey() <= structure.content.area.ey(), "Structure list left the content bounds");
        overlay.closeItself();
        for (UIOverlayPanel panel : List.of(new UINewTextureOverlayPanel(request -> true),
            new UIResizeTextureOverlayPanel(64, 64, request -> {}), new UISetupFaceOverlayPanel((name, offset) -> {})))
        {
            overlay = UIOverlay.addOverlay(menu.context, panel, 520, 330);
            drag(menu, panel, panel.area.ex() - 1, panel.area.ey() - 1, -2000, -2000);
            menu.resize(300, 100);
            UIScrollView fields = panel.getChildren(UIScrollView.class).get(0);
            require(fields.area.h > 0 && fields.scroll.scrollSize > fields.area.h,
                "Compact form cannot scroll to its controls: " + panel.getLayoutId());
            for (UIButton button : panel.getChildren(UIButton.class))
            {
                require(button.area.x >= fields.area.x && button.area.ex() <= fields.area.ex(),
                    "Form button overflowed horizontally: " + panel.getLayoutId());
            }
            overlay.closeItself();
            menu.resize(1000, 700);
        }
        UIRecordOverlayPanel record = new UIRecordOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null);
        overlay = UIOverlay.addOverlay(menu.context, record, 520, 330);
        drag(menu, record, record.area.ex() - 1, record.area.ey() - 1, -2000, -2000);
        require(record.all.area.w > 0 && record.posRot.area.ex() <= record.content.area.ex(),
            "Recording controls overflowed the resized window");
        overlay.closeItself();
        System.out.println("PASS: structure list expands, compact forms scroll and recording controls fit");
    }

    private static void defaultWindows(DrawContext draw)
    {
        resizeAndReopen(draw, new UIOverlayPanel(UIKeys.CONFIG_TITLE), new UIOverlayPanel(UIKeys.CONFIG_TITLE));
        resizeAndReopen(draw, new UIStructureOverlayPanel(UIKeys.CONFIG_TITLE, null), new UIStructureOverlayPanel(UIKeys.CONFIG_TITLE, null));
        resizeAndReopen(draw, new UIPromptOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE),
            new UIPromptOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE));
        resizeAndReopen(draw, new UINumberOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null),
            new UINumberOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null));
        resizeAndReopen(draw, new UINewTextureOverlayPanel(request -> true), new UINewTextureOverlayPanel(request -> true));
        resizeAndReopen(draw, new UIResizeTextureOverlayPanel(64, 64, request -> {}), new UIResizeTextureOverlayPanel(64, 64, request -> {}));
        resizeAndReopen(draw, new UISetupFaceOverlayPanel((name, offset) -> {}), new UISetupFaceOverlayPanel((name, offset) -> {}));
        resizeAndReopen(draw, new UIRecordOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null),
            new UIRecordOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE, null));
        adaptiveContent(draw);
    }

    private static void check(GuiGraphicsExtractor draw) throws Exception
    {
        ValueOverlayLayouts original = BBSSettings.overlayLayouts;
        Boolean blur = BBSSettings.surfaceBlur.getRuntimeValue();
        try
        {
            BBSSettings.overlayLayouts = new ValueOverlayLayouts("overlay_layouts");
            BBSSettings.surfaceBlur.setRuntimeValue(false);
            resizeAndReopen(draw, new UIOpenAssetOverlayPanel(null), new UIOpenAssetOverlayPanel(null));
            resizeAndReopen(draw, new UISettingsOverlayPanel(), new UISettingsOverlayPanel());
            resizeAndReopen(draw, new UISelectFolderOverlayPanel(ContentType.FILMS, null, path -> {}),
                new UISelectFolderOverlayPanel(ContentType.FILMS, null, path -> {}));
            resizeAndReopen(draw, new UIListOverlayPanel(UIKeys.CONFIG_TITLE, null), new UIListOverlayPanel(UIKeys.CONFIG_TITLE, null));
            resizeAndReopen(draw, new UIStringOverlayPanel(UIKeys.CONFIG_TITLE, List.of(), null), new UIStringOverlayPanel(UIKeys.CONFIG_TITLE, List.of(), null));
            resizeAndReopen(draw, new UIAddonsOverlayPanel(List.of()), new UIAddonsOverlayPanel(List.of()));
            resizeAndReopen(draw, new UITextareaOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE),
                new UITextareaOverlayPanel(UIKeys.CONFIG_TITLE, UIKeys.CONFIG_TITLE));
            defaultWindows(draw);
            System.out.println("PASS: Open Asset, Settings, folders, lists, strings, addons and text editor retain independent geometry");
            anchorsAndViewports(draw);
            edgesAndDialogs(draw);
            diskRoundTrip(draw);
        }
        finally
        {
            BBSSettings.overlayLayouts = original;
            BBSSettings.surfaceBlur.setRuntimeValue(blur);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterExtract(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.gui.overlay() == null)
                {
                    this.tested = true;
                    boolean shaders = Iris.getIrisConfig().areShadersEnabled();
                    String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                    try
                    {
                        check(draw);
                        if (Boolean.getBoolean("bbs.overlayCheck.shaders"))
                        {
                            Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                            Iris.getIrisConfig().setShadersEnabled(true);
                            Iris.getPipelineManager().destroyPipeline();
                            Iris.loadShaderpack();
                            Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                            require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(),
                                "Shader pipeline check requires the installed shader pack");
                            check(draw);
                            System.out.println("PASS: overlay geometry with Complementary shader pipeline loaded");
                        }
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: overlay window regression");
                        error.printStackTrace();
                    }
                    finally
                    {
                        Iris.getIrisConfig().setShaderPackName(pack);
                        Iris.getIrisConfig().setShadersEnabled(shaders);
                        client.stop();
                    }
                }
            }));
    }
}
