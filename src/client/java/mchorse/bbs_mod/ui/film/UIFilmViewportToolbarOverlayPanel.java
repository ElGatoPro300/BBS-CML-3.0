package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIIconToolbarOrderEditor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

/** Order and visibility of the buttons of the viewport strip. */
class UIFilmViewportToolbarOverlayPanel extends UIOverlayPanel
{
    private static final int BUTTON_SIZE = 20;

    UIFilmViewportToolbarOverlayPanel()
    {
        super(UIKeys.FILM_VIEWPORT_TOOLBAR_TITLE);

        int stripWidth = BBSSettings.editorViewportToolbar.getOrder().size() * BUTTON_SIZE + 4;

        this.resizable(Math.max(288, stripWidth + 44), 110);

        UIIcon reset = new UIIcon(Icons.REFRESH, (b) -> BBSSettings.editorViewportToolbar.resetToDefaults());

        reset.tooltip(UIKeys.VALUE_RESET, Direction.LEFT);
        this.icons.add(reset);

        UIText hint = new UIText(UIKeys.FILM_PREVIEW_VIEWPORT_TOOLBAR_HINT)
            .color(Colors.LIGHTER_GRAY, false)
            .lineHeight(11)
            .textAnchorX(0.5F);

        hint.relative(this.content).x(10).y(8).w(1F, -20);

        UIElement dock = new ToolbarDockFrame();

        dock.relative(this.content).x(10).y(1F, -44).w(1F, -20).h(34);

        UIIconToolbarOrderEditor editor = new UIIconToolbarOrderEditor(
            BBSSettings.editorViewportToolbar,
            ViewportToolbarButtons::getIcon,
            ViewportToolbarButtons::getTooltip,
            null
        );

        editor.relative(dock).x(0.5F).y(0.5F).w(stripWidth).h(BUTTON_SIZE + 8).anchor(0.5F, 0.5F);
        dock.add(editor);

        this.content.add(hint, dock);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        int border = Colors.setA(Colors.WHITE, 0.08F);

        context.batcher.box(this.area.x, this.area.y + 20, this.area.ex(), this.area.y + 21, border);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
    }

    private static class ToolbarDockFrame extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            int x1 = this.area.x;
            int y1 = this.area.y;
            int x2 = this.area.ex();
            int y2 = this.area.ey();

            context.batcher.box(x1, y1, x2, y2, Colors.A50);
            context.batcher.box(x1 + 1, y1 + 1, x2 - 1, y1 + 2, Colors.setA(BBSSettings.primaryColor.get(), 0.45F));
            context.batcher.outline(x1, y1, x2, y2, Colors.setA(Colors.WHITE, 0.14F));

            super.render(context);
        }
    }
}
