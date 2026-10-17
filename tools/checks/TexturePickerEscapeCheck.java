import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.textures.TextureEntry;
import mchorse.bbs_mod.ui.textures.UITextureGrid;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import org.lwjgl.glfw.GLFW;

/** Development-only, unsaved picker regression using the native mouse and keyboard dispatch. */
public final class TexturePickerEscapeCheck implements BBSAddonMod
{
    private boolean tested;

    private static final class Menu extends UIBaseMenu
    {
        int escaped;

        @Override
        protected void closeMenu()
        {
            this.escaped++;
        }

        void escape()
        {
            this.handleKey(GLFW.GLFW_KEY_ESCAPE, 0, GLFW.GLFW_PRESS, 0);
            this.handleKey(GLFW.GLFW_KEY_ESCAPE, 0, GLFW.GLFW_RELEASE, 0);
        }

        void click(int x, int y)
        {
            this.mouseClicked(x, y, 0);
            this.mouseReleased(x, y, 0);
        }
    }

    private static UITexturePicker open(Menu menu, ModelForm form)
    {
        UITexturePicker picker = UITexturePicker.open(menu.context, Link.assets("textures/pixel.png"), form.texture::set);
        require(picker != null, "An earlier picker remained attached");
        return picker;
    }

    private static void clickTexture(Menu menu, UITexturePicker picker)
    {
        UITextureGrid grid = picker.browser.grid;
        TextureEntry entry = picker.browser.getEntries().stream().filter(TextureEntry::isFile).findFirst().orElseThrow();
        int index = picker.browser.getEntries().indexOf(entry);
        int columns = Math.max(1, (Math.max(100, grid.area.w - UITextureGrid.PADDING * 2
            - (grid.scroll.hasScrollbar() ? grid.scroll.getScrollbarWidth() : 0)) + UITextureGrid.GAP)
            / (grid.getCellSize() + UITextureGrid.GAP));
        grid.scroll.setScroll(index / columns * (grid.getCellSize() + UITextureGrid.GAP));
        int x = grid.area.x + UITextureGrid.PADDING + index % columns * (grid.getCellSize() + UITextureGrid.GAP) + 10;
        int y = grid.area.y + UITextureGrid.PADDING + 10;
        require(grid.getEntryAt(x, y) == entry, "Fixture clicked the wrong texture card");
        menu.click(x, y);
        require(menu.context.activeElement == grid && entry.link().equals(picker.current), "Texture click did not select and focus");
    }

    private static void check(DrawContext draw)
    {
        Menu menu = new Menu();
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1000, 600);
        ModelForm form = new ModelForm();
        for (int cycle = 0; cycle < 8; cycle++)
        {
            UITexturePicker picker = open(menu, form);
            clickTexture(menu, picker);
            require(picker.current.equals(form.texture.get()), "Selection did not reach the model");
            menu.escape();
            require(!picker.hasParent(), "Escape was blocked after selecting a texture");
            require(!menu.context.isFocused(), "Closed picker retained its focus");
            require(menu.escaped == 0, "Escape leaked into the parent menu");
        }
        UITexturePicker picker = open(menu, form);
        menu.context.focus(picker.browser.search);
        menu.escape();
        require(picker.hasParent() && !menu.context.isFocused(), "Search did not release focus on the first Escape");
        menu.escape();
        require(!picker.hasParent(), "Second Escape did not close after leaving search");

        picker = open(menu, form);
        picker.browser.editPath();
        menu.escape();
        require(picker.hasParent() && !picker.browser.manualPath.isVisible()
            && picker.browser.crumbs.isVisible(), "Path Escape did not restore breadcrumbs");
        menu.escape();
        require(!picker.hasParent(), "Escape failed after leaving path input");

        picker = open(menu, form);
        clickTexture(menu, picker);
        UIOverlay overlay = UIOverlay.addOverlay(menu.context, new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, UIKeys.GENERAL_ERROR));
        menu.escape();
        require(picker.hasParent(), "Escape closed the picker behind a dialog");
        menu.context.runDeferred();
        overlay.removeFromParent();
        menu.escape();
        require(!picker.hasParent(), "Escape failed after closing a dialog");

        UITexturePicker main = new UITexturePicker(null).cantBeClosed().noMulti();
        main.full(menu.main);
        menu.main.add(main);
        main.fill(Link.assets("textures/pixel.png"));
        main.resize();
        clickTexture(menu, main);
        picker = open(menu, form);
        menu.escape();
        require(!picker.hasParent() && main.hasParent() && menu.context.activeElement == main.browser.grid,
            "A nested selector modified the principal manager's focus or lifetime");
        menu.escape();
        require(main.hasParent() && !main.isCanBeClosed() && !main.close.hasParent(), "Principal manager acquired selector close behavior");

        picker = open(menu, form);
        clickTexture(menu, picker);
        picker.close.callback.accept(picker.close);
        require(!picker.hasParent() && !menu.context.isFocused(), "X did not release picker focus");

        main.browser.openInEditor(Link.assets("textures/pixel.png"));
        require(main.browser.isCurrentTabEditor(), "Fixture could not open texture editor");
        menu.context.focus(main.browser.grid);
        menu.escape();
        require(main.hasParent() && !main.browser.isCurrentTabEditor(), "Escape failed to close an editor in the principal manager");
        require(menu.escaped == 1, "Selector key events leaked into the parent menu");
        main.removeFromParent();
        require(!menu.context.isFocused(), "Principal manager removal retained focus");
        System.out.println("PASS: texture thumbnail/model selection, Escape, 8 reopen cycles, search, path, modal priority, X, principal manager isolation and editor close");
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
                    try
                    {
                        check(draw);
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: texture picker Escape regression");
                        error.printStackTrace();
                    }
                }
            }));
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
