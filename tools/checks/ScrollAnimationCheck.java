import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.utils.UIViewportStack;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

/** Development-only regression for scroll mutations during layout, input and animated reflow. */
public final class ScrollAnimationCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static UIScrollView scroll(ScrollDirection direction)
    {
        UIScrollView scroll = new UIScrollView(direction);
        scroll.area.set(20, 30, 200, 120);
        scroll.scroll.scrollSize = 600;
        scroll.scroll.setScroll(300.75D);
        return scroll;
    }

    private static UIBaseMenu menu(DrawContext draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(800, 600);
        menu.context.setMouse(75, 85);
        return menu;
    }

    private static void stacks()
    {
        for (ScrollDirection direction : ScrollDirection.values())
        {
            UIViewportStack first = new UIViewportStack();
            UIViewportStack second = new UIViewportStack();
            Area root = new Area(0, 0, 800, 600);
            first.pushViewport(root);
            first.shiftX(7);
            first.shiftY(11);
            UIScrollView panel = scroll(direction);
            panel.apply(first);
            panel.apply(second);
            panel.scroll.direction = direction == ScrollDirection.VERTICAL ? ScrollDirection.HORIZONTAL : ScrollDirection.VERTICAL;
            panel.scroll.scrollSize = 120;
            panel.scroll.setScroll(0D);
            panel.unapply(second);
            panel.unapply(first);
            require(first.getShiftX() == 7 && first.getShiftY() == 11
                && second.getShiftX() == 0 && second.getShiftY() == 0,
                "Scroll mutation leaked viewport translation: " + direction);
            require(first.getViewport().x == 7 && first.getViewport().y == 11 && second.getViewport() == null,
                "Viewport scope did not restore its parent");
            first.popViewport();
            require(first.getShiftX() == 0 && first.getShiftY() == 0, "Root scope leaked translation");
            first.reset();
            first.pushViewport(root);
            first.popViewport();
            require(first.getViewport() == null, "Reset reused a stale viewport frame");
        }
        System.out.println("PASS: viewport scopes retain original translations across scroll and direction changes on independent stacks");
    }

    private static void context(DrawContext draw)
    {
        UIBaseMenu menu = menu(draw);
        UIContext context = menu.context;
        Matrix4f matrix = new Matrix4f(draw.getMatrices().peek().getPositionMatrix());
        context.pushViewport(menu.viewport);
        UIScrollView outer = scroll(ScrollDirection.VERTICAL);
        UIScrollView inner = scroll(ScrollDirection.HORIZONTAL);
        outer.apply(context);
        int outerMouseX = context.mouseX;
        int outerMouseY = context.mouseY;
        inner.apply(context);
        UIViewportStack query = UIViewportStack.fromElement(outer);
        require(query.getShiftY() == 300, "Detached viewport query missed the active scroll");
        inner.scroll.setScroll(0D);
        outer.scroll.setScroll(0D);
        inner.unapply(context);
        require(context.mouseX == outerMouseX && context.mouseY == outerMouseY,
            "Nested horizontal scope changed its parent's mouse coordinates");
        outer.unapply(context);
        require(context.mouseX == 75 && context.mouseY == 85
            && context.viewportStack.getShiftX() == 0 && context.viewportStack.getShiftY() == 0,
            "Nested scroll mutated global mouse coordinates");
        require(matrix.equals(draw.getMatrices().peek().getPositionMatrix(), 0.00001F), "Nested scroll leaked a draw matrix translation");
        context.popViewport();

        UIScrollView input = new UIScrollView();
        input.relative(menu.main).xy(20, 30).wh(250, 150);
        boolean[] clicked = {false};
        UIElement child = new UIElement()
        {
            @Override
            protected boolean subMouseClicked(UIContext active)
            {
                if (!this.area.isInside(active))
                {
                    return false;
                }

                clicked[0] = true;
                input.scroll.scrollSize = 150;
                input.scroll.setScroll(0D);
                return true;
            }
        };
        child.relative(input).xy(0, 120).wh(200, 40);
        input.add(child);
        menu.main.add(input);
        menu.resize(800, 600);
        input.scroll.scrollSize = 600;
        input.scroll.setScroll(120D);
        menu.mouseClicked(75, 45, 0);
        require(clicked[0] && context.mouseX == 75 && context.mouseY == 45,
            "A child callback that changes scroll leaked input coordinates");
        require(matrix.equals(draw.getMatrices().peek().getPositionMatrix(), 0.00001F), "Input reflow leaked draw translation");
        System.out.println("PASS: nested horizontal/vertical scrolling restores mouse, matrices and independent layout queries; input callbacks remain isolated");
    }

    private static void sections(DrawContext draw, boolean smooth)
    {
        UIBaseMenu menu = menu(draw);
        UIScrollView panel = new UIScrollView();
        panel.relative(menu.main).xy(20, 20).wh(280, 240);
        panel.column(4).vertical().stretch().scroll();
        UIElement filler = new UIElement();
        filler.h(300);
        UISection section = new UISection(UIKeys.CONFIG_TITLE).stateId("scroll-regression");
        for (int i = 0; i < 12; i++)
        {
            section.addFields(UI.label(UIKeys.CONFIG_TITLE).h(20));
        }
        panel.add(filler, section);
        menu.main.add(panel);
        menu.resize(800, 600);
        UIContext context = menu.context;
        context.pushViewport(menu.viewport);
        panel.render(context);
        panel.scroll.scrollToEnd();
        double originalScroll = panel.scroll.getScroll();
        require(originalScroll > 250D, "Fixture did not reach the bottom edge");
        Matrix4f matrix = new Matrix4f(draw.getMatrices().peek().getPositionMatrix());
        section.setExpanded(false);
        for (int i = 0; i <= 20; i++)
        {
            section.animation.set(1F - i / 20F);
            section.animation.backward();
            panel.render(context);
            require(context.mouseX == 75 && context.mouseY == 85
                && context.viewportStack.getShiftX() == 0 && context.viewportStack.getShiftY() == 0
                && matrix.equals(draw.getMatrices().peek().getPositionMatrix(), 0.00001F),
                "Collapsing a section shifted its siblings at frame " + i + ", smooth=" + smooth);
        }
        require(panel.scroll.getScroll() < originalScroll - 100D, "Closing section did not exercise scroll clamping");
        section.setExpanded(true);
        for (int i = 0; i <= 20; i++)
        {
            section.animation.set(i / 20F);
            panel.render(context);
            require(context.mouseX == 75 && context.mouseY == 85
                && matrix.equals(draw.getMatrices().peek().getPositionMatrix(), 0.00001F),
                "Opening a section shifted its siblings at frame " + i + ", smooth=" + smooth);
        }
        context.popViewport();
        System.out.println("PASS: actual section collapse/reopen at the bottom edge, smooth scrolling=" + smooth);
    }

    private static void check(DrawContext draw)
    {
        ValueEditorLayout layout = BBSSettings.editorLayoutSettings;
        Boolean blur = BBSSettings.surfaceBlur.getRuntimeValue();
        Boolean smooth = BBSSettings.scrollingSmoothness.getRuntimeValue();
        try
        {
            BBSSettings.editorLayoutSettings = new ValueEditorLayout("scroll_check");
            BBSSettings.surfaceBlur.setRuntimeValue(false);
            stacks();
            context(draw);
            for (boolean enabled : new boolean[] {false, true})
            {
                BBSSettings.scrollingSmoothness.setRuntimeValue(enabled);
                sections(draw, enabled);
            }
        }
        finally
        {
            BBSSettings.editorLayoutSettings = layout;
            BBSSettings.surfaceBlur.setRuntimeValue(blur);
            BBSSettings.scrollingSmoothness.setRuntimeValue(smooth);
        }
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
                        if (Boolean.getBoolean("bbs.scrollCheck.shaders"))
                        {
                            Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                            Iris.getIrisConfig().setShadersEnabled(true);
                            Iris.getPipelineManager().destroyPipeline();
                            Iris.loadShaderpack();
                            Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                            require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pack did not load");
                            check(draw);
                            System.out.println("PASS: scroll animation isolation with Complementary pipeline loaded");
                        }
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: scroll animation regression");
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
}
