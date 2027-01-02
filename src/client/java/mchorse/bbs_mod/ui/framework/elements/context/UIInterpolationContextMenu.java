package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.InterpolationUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.utils.renderers.InterpolationRenderer;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.InterpolationParameters;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compact hybrid CML 3.0 interpolation picker: preserves the fast 1-click 6-column icon grid
 * while upgrading the surface, live hover-preview graph, header name/shortcut, right-click
 * favorite markers, and contextual parameter controls.
 */
public class UIInterpolationContextMenu extends UIContextMenu
{
    public static final Map<IInterp, Icon> INTERP_ICON_MAP = new HashMap<>();

    private static final int COLUMNS = 6;
    private static final int TILE_W = 26;
    private static final int TILE_H = 20;
    private static final int TILE_GAP = 2;
    private static final int PADDING = 8;
    private static final int INNER_W = COLUMNS * TILE_W + (COLUMNS - 1) * TILE_GAP;
    private static final int WIDTH = INNER_W + PADDING * 2;
    private static final int HEADER_H = 18;
    private static final int GRAPH_H = 78;
    private static final int PARAM_ROW_H = 29;
    private static final int GAP = 6;
    private static final int SHADOW = 10;

    public UIIcon copy;
    public UIIcon paste;

    private final Interpolation interpolation;
    private final UIElement headerActions;
    private final UIElement paramsContainer;
    private final UIElement gridContainer;

    private Runnable callback;
    private IInterp hoveredInterp;
    private UIIcon resetParamsButton;
    private int paramsY;
    private int paramsH;
    private int gridY;
    private int gridH;

    static
    {
        INTERP_ICON_MAP.put(Interpolations.LINEAR, Icons.INTERP_LINEAR);
        INTERP_ICON_MAP.put(Interpolations.CONST, Icons.INTERP_CONST);
        INTERP_ICON_MAP.put(Interpolations.STEP, Icons.INTERP_STEP);
        INTERP_ICON_MAP.put(Interpolations.QUAD_IN, Icons.INTERP_QUAD_IN);
        INTERP_ICON_MAP.put(Interpolations.QUAD_OUT, Icons.INTERP_QUAD_OUT);
        INTERP_ICON_MAP.put(Interpolations.QUAD_INOUT, Icons.INTERP_QUAD_INOUT);
        INTERP_ICON_MAP.put(Interpolations.CUBIC_IN, Icons.INTERP_CUBIC_IN);
        INTERP_ICON_MAP.put(Interpolations.CUBIC_OUT, Icons.INTERP_CUBIC_OUT);
        INTERP_ICON_MAP.put(Interpolations.CUBIC_INOUT, Icons.INTERP_CUBIC_INOUT);
        INTERP_ICON_MAP.put(Interpolations.EXP_IN, Icons.INTERP_EXP_IN);
        INTERP_ICON_MAP.put(Interpolations.EXP_OUT, Icons.INTERP_EXP_OUT);
        INTERP_ICON_MAP.put(Interpolations.EXP_INOUT, Icons.INTERP_EXP_INOUT);
        INTERP_ICON_MAP.put(Interpolations.BACK_IN, Icons.INTERP_BACK_IN);
        INTERP_ICON_MAP.put(Interpolations.BACK_OUT, Icons.INTERP_BACK_OUT);
        INTERP_ICON_MAP.put(Interpolations.BACK_INOUT, Icons.INTERP_BACK_INOUT);
        INTERP_ICON_MAP.put(Interpolations.ELASTIC_IN, Icons.INTERP_ELASTIC_IN);
        INTERP_ICON_MAP.put(Interpolations.ELASTIC_OUT, Icons.INTERP_ELASTIC_OUT);
        INTERP_ICON_MAP.put(Interpolations.ELASTIC_INOUT, Icons.INTERP_ELASTIC_INOUT);
        INTERP_ICON_MAP.put(Interpolations.BOUNCE_IN, Icons.INTERP_BOUNCE_IN);
        INTERP_ICON_MAP.put(Interpolations.BOUNCE_OUT, Icons.INTERP_BOUNCE_OUT);
        INTERP_ICON_MAP.put(Interpolations.BOUNCE_INOUT, Icons.INTERP_BOUNCE_INOUT);
        INTERP_ICON_MAP.put(Interpolations.SINE_IN, Icons.INTERP_SINE_IN);
        INTERP_ICON_MAP.put(Interpolations.SINE_OUT, Icons.INTERP_SINE_OUT);
        INTERP_ICON_MAP.put(Interpolations.SINE_INOUT, Icons.INTERP_SINE_INOUT);
        INTERP_ICON_MAP.put(Interpolations.QUART_IN, Icons.INTERP_QUART_IN);
        INTERP_ICON_MAP.put(Interpolations.QUART_OUT, Icons.INTERP_QUART_OUT);
        INTERP_ICON_MAP.put(Interpolations.QUART_INOUT, Icons.INTERP_QUART_INOUT);
        INTERP_ICON_MAP.put(Interpolations.QUINT_IN, Icons.INTERP_QUINT_IN);
        INTERP_ICON_MAP.put(Interpolations.QUINT_OUT, Icons.INTERP_QUINT_OUT);
        INTERP_ICON_MAP.put(Interpolations.QUINT_INOUT, Icons.INTERP_QUINT_INOUT);
        INTERP_ICON_MAP.put(Interpolations.CIRCLE_IN, Icons.INTERP_CIRCLE_IN);
        INTERP_ICON_MAP.put(Interpolations.CIRCLE_OUT, Icons.INTERP_CIRCLE_OUT);
        INTERP_ICON_MAP.put(Interpolations.CIRCLE_INOUT, Icons.INTERP_CIRCLE_INOUT);
        INTERP_ICON_MAP.put(Interpolations.CUBIC, Icons.INTERP_CUBIC);
        INTERP_ICON_MAP.put(Interpolations.HERMITE, Icons.INTERP_HERMITE);
        INTERP_ICON_MAP.put(Interpolations.BEZIER, Icons.INTERP_BEZIER);
        INTERP_ICON_MAP.put(Interpolations.BSPLINE, Icons.INTERP_BSPLINE);
        INTERP_ICON_MAP.put(Interpolations.SMOOTHSTEP, Icons.INTERP_SMOOTHSTEP);
        INTERP_ICON_MAP.put(Interpolations.SMOOTHERSTEP, Icons.INTERP_SMOOTHERSTEP);
        INTERP_ICON_MAP.put(Interpolations.AKIMA, Icons.INTERP_AKIMA);
        INTERP_ICON_MAP.put(Interpolations.TCB, Icons.INTERP_TCB);
        INTERP_ICON_MAP.put(Interpolations.NURBS, Icons.INTERP_NURBS);
        INTERP_ICON_MAP.put(Interpolations.MAKIMA, Icons.INTERP_MAKIMA);
        INTERP_ICON_MAP.put(Interpolations.MONOTONE, Icons.INTERP_MONOTONE);
        INTERP_ICON_MAP.put(Interpolations.AUTO, Icons.INTERP_AUTO);
        INTERP_ICON_MAP.put(Interpolations.AUTO_CLAMPED, Icons.INTERP_AUTO_CLAMPED);
    }

    public UIInterpolationContextMenu(Interpolation interpolation)
    {
        this.interpolation = interpolation;

        this.copy = new UIIcon(Icons.COPY, (b) ->
        {
            MapType data = new MapType();

            data.put("interp", this.interpolation.toData());
            Window.setClipboard(data, "_CopyInterpolation");
        });
        this.copy.wh(16, 16).tooltip(UIKeys.INTERPOLATIONS_CONTEXT_COPY, Direction.TOP);

        this.paste = new UIIcon(Icons.PASTE, (b) ->
        {
            MapType copy = Window.getClipboardMap("_CopyInterpolation");

            if (copy == null)
            {
                return;
            }

            BaseValue.edit(this.interpolation, (v) -> v.fromData(copy.get("interp")));
            this.rebuildLayout(true);
            this.accept();
        });
        this.paste.wh(16, 16).tooltip(UIKeys.INTERPOLATIONS_CONTEXT_PASTE, Direction.TOP);

        this.headerActions = new UIElement();
        this.headerActions.relative(this).x(1F, -PADDING - 34).y(PADDING).wh(34, HEADER_H).row(2);
        this.headerActions.add(this.copy, this.paste);

        this.paramsContainer = new UIElement();
        this.gridContainer = new UIElement();

        List<IInterp> values = new ArrayList<>(interpolation.getMap().values());
        int rows = Math.max(1, (values.size() + COLUMNS - 1) / COLUMNS);
        this.gridH = rows * TILE_H + Math.max(0, rows - 1) * TILE_GAP;

        for (int i = 0; i < values.size(); i++)
        {
            IInterp value = values.get(i);
            int col = i % COLUMNS;
            int row = i / COLUMNS;
            UICurveTile tile = new UICurveTile(value);

            tile.relative(this.gridContainer).xy(col * (TILE_W + TILE_GAP), row * (TILE_H + TILE_GAP)).wh(TILE_W, TILE_H);
            this.gridContainer.add(tile);
            this.setupKeybind(value);
        }

        this.add(this.headerActions, this.paramsContainer, this.gridContainer);
        this.rebuildLayout(false);
    }

    private void rebuildLayout(boolean clampToOverlay)
    {
        this.paramsContainer.removeAll();
        List<InterpolationParameters.Param> params = InterpolationParameters.of(this.interpolation.getInterp());
        this.paramsY = PADDING + HEADER_H + GAP + GRAPH_H + GAP;

        if (params.isEmpty())
        {
            this.paramsH = 0;
            this.resetParamsButton = null;
            this.paramsContainer.setVisible(false);
        }
        else
        {
            this.paramsContainer.setVisible(true);
            int rows = (params.size() + 1) / 2;
            this.paramsH = rows * PARAM_ROW_H;
            this.paramsContainer.relative(this).xy(PADDING, this.paramsY).wh(INNER_W, this.paramsH);

            int resetSpace = 20;
            int colW = (INNER_W - resetSpace - 4) / 2;

            for (int i = 0; i < params.size(); i++)
            {
                InterpolationParameters.Param param = params.get(i);
                int col = i % 2;
                int row = i / 2;
                int px = col * (colW + 4);
                int py = row * PARAM_ROW_H;
                int pw = params.size() == 1 ? (INNER_W - resetSpace) : colW;
                UIParamCell cell = new UIParamCell(param, this.interpolation);

                cell.relative(this.paramsContainer).xy(px, py).wh(pw, PARAM_ROW_H - 2);
                this.paramsContainer.add(cell);
            }

            this.resetParamsButton = new UIIcon(Icons.REFRESH, (b) ->
            {
                InterpolationParameters.resetArgs(this.interpolation);
                this.rebuildLayout(true);
                this.accept();
            });
            this.resetParamsButton.relative(this.paramsContainer).xy(INNER_W - 18, 10).wh(18, 18);
            this.resetParamsButton.tooltip(UIKeys.INTERPOLATIONS_CONTEXT_RESET_PARAMS, Direction.TOP);
            this.resetParamsButton.setVisible(InterpolationParameters.hasNonZeroArgs(this.interpolation));
            this.paramsContainer.add(this.resetParamsButton);
        }

        this.gridY = this.paramsY + (this.paramsH > 0 ? this.paramsH + GAP : 0);
        this.gridContainer.relative(this).xy(PADDING, this.gridY).wh(INNER_W, this.gridH);
        this.wh(WIDTH, this.gridY + this.gridH + PADDING);

        if (clampToOverlay && this.getContext() != null && this.getContext().menu != null)
        {
            this.bounds(this.getContext().menu.overlay, 5);
        }

        this.resize();
    }

    private boolean isFavorite(IInterp interp)
    {
        if (interp == null || BBSSettings.favoriteInterpolations == null)
        {
            return false;
        }

        Set<String> saved = BBSSettings.favoriteInterpolations.get();

        return saved != null && saved.contains(interp.getKey());
    }

    private void toggleFavorite(IInterp interp)
    {
        if (interp == null || BBSSettings.favoriteInterpolations == null)
        {
            return;
        }

        Set<String> saved = BBSSettings.favoriteInterpolations.get();
        Set<String> updated = saved == null ? new LinkedHashSet<>() : new LinkedHashSet<>(saved);
        String key = interp.getKey();

        if (!updated.remove(key))
        {
            updated.add(key);
        }

        BBSSettings.favoriteInterpolations.set(updated);
    }

    private void selectInterpolation(IInterp value)
    {
        this.interpolation.setInterp(value);
        this.rebuildLayout(true);
        this.accept();

        if (value == Interpolations.BEZIER && BBSModClient.getDashboard() != null)
        {
            BBSModClient.getDashboard().getEasterEggs().onBezierCurveEdited();
        }
    }

    private void accept()
    {
        if (this.callback != null)
        {
            this.callback.run();
        }
    }

    private void setupKeybind(IInterp interp)
    {
        IKey label = InterpolationUtils.getName(interp);
        IKey category = UIKeys.INTERPOLATIONS_KEY_CATEGORY;
        String key = interp.getKey();
        KeyCombo combo = new KeyCombo(label, interp.getKeyCode());

        if (key.endsWith("_in"))
        {
            combo = new KeyCombo(label, interp.getKeyCode(), InputCodes.KEY_LEFT_SHIFT);
        }
        else if (key.endsWith("_out"))
        {
            combo = new KeyCombo(label, interp.getKeyCode(), InputCodes.KEY_LEFT_CONTROL);
        }

        this.keys().register(combo.category(category), () -> this.selectInterpolation(interp));
    }

    private static String formatShortcut(IInterp interp)
    {
        if (interp == null || interp.getKeyCode() <= 0)
        {
            return "";
        }

        String keyName = KeyCodes.getName(interp.getKeyCode());
        String key = interp.getKey();

        if (key.endsWith("_in"))
        {
            return "Shift+" + keyName;
        }

        if (key.endsWith("_out"))
        {
            return "Ctrl+" + keyName;
        }

        return keyName;
    }

    public UIInterpolationContextMenu callback(Runnable callback)
    {
        this.callback = callback;

        return this;
    }

    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public void setMouse(UIContext context)
    {
        this.xy(context.mouseX(), context.mouseY()).bounds(context.menu.overlay, 5);
    }

    @Override
    public void render(UIContext context)
    {
        this.hoveredInterp = null;

        for (UIElement child : this.gridContainer.getChildren(UICurveTile.class))
        {
            if (child.area.isInside(context))
            {
                this.hoveredInterp = ((UICurveTile) child).interp;
                break;
            }
        }

        super.render(context);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        context.batcher.dropShadow(this.area.x, this.area.y + SHADOW, this.area.ex(), this.area.ey(), SHADOW, Colors.A50, 0);

        int bg = BBSSettings.surfaceDark();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, bg);
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.outlineFor(bg));

        /* Header: live hovered or active curve name + shortcut badge */
        IInterp shown = this.hoveredInterp != null ? this.hoveredInterp : this.interpolation.getInterp();
        boolean isPreview = this.hoveredInterp != null && this.hoveredInterp != this.interpolation.getInterp();
        int accent = BBSSettings.primaryColor.get();
        int headerX = this.area.x + PADDING;
        int headerY = this.area.y + PADDING;
        FontRenderer font = context.batcher.getFont();

        context.batcher.box(headerX, headerY + 5, headerX + 3, headerY + 13, isPreview ? 0xFFF5C542 : (Colors.A100 | accent));

        String shortcut = formatShortcut(shown);
        int availW = INNER_W - 44;
        int badgeW = shortcut.isEmpty() ? 0 : font.getWidth(shortcut) + 8;
        boolean showBadge = !shortcut.isEmpty() && availW - badgeW >= 44;
        int maxTitleW = showBadge ? availW - badgeW - 4 : availW;
        String title = font.limitToWidth(InterpolationUtils.getName(shown).get(), Math.max(20, maxTitleW));
        int textY = headerY + (HEADER_H - font.getHeight()) / 2;

        context.batcher.textShadow(title, headerX + 7, textY, isPreview ? 0xFFFFE58A : Colors.WHITE);

        if (showBadge)
        {
            int bx = headerX + 7 + font.getWidth(title) + 4;

            context.batcher.box(bx, textY - 1, bx + badgeW - 2, textY + font.getHeight() + 1, 0x34ffffff);
            context.batcher.text(shortcut, bx + 3, textY, Colors.setA(Colors.WHITE, 0.72F));
        }

        /* Modern live graph */
        IInterp graphInterp = isPreview ? this.hoveredInterp : this.interpolation;
        int graphAccent = isPreview ? 0xF5C542 : accent;

        InterpolationRenderer.renderModernGraph(
            graphInterp,
            context,
            graphAccent,
            this.area.x + PADDING,
            this.area.y + PADDING + HEADER_H + GAP,
            INNER_W,
            GRAPH_H,
            24,
            12
        );

        /* Subtle divider above the 6-column icon grid */
        context.batcher.box(this.area.x + PADDING, this.area.y + this.gridY - 3, this.area.ex() - PADDING, this.area.y + this.gridY - 2, 0x18ffffff);
    }

    private final class UICurveTile extends UIElement
    {
        private final IInterp interp;
        private final Icon icon;

        private UICurveTile(IInterp interp)
        {
            this.interp = interp;
            this.icon = INTERP_ICON_MAP.getOrDefault(interp, Icons.INTERP_LINEAR);
            this.tooltip(InterpolationUtils.getName(interp), Direction.TOP);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context))
            {
                if (context.mouseButton == 0)
                {
                    UIInterpolationContextMenu.this.selectInterpolation(this.interp);
                    return true;
                }

                if (context.mouseButton == 1)
                {
                    UIInterpolationContextMenu.this.toggleFavorite(this.interp);
                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean selected = UIInterpolationContextMenu.this.interpolation.getInterp() == this.interp;
            boolean hover = this.area.isInside(context);
            boolean fav = UIInterpolationContextMenu.this.isFavorite(this.interp);
            int accent = BBSSettings.primaryColor(Colors.A100);
            int bg = selected ? Colors.setA(accent, 0.30F) : (hover ? 0x581b2230 : 0x420b0e14);

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                selected ? accent : (hover ? 0x48ffffff : 0x16ffffff));

            int iconColor = selected || hover ? Colors.WHITE : Colors.LIGHTEST_GRAY;

            context.batcher.icon(this.icon, iconColor, this.area.mx(), this.area.my(), 0.5F, 0.5F);

            if (fav)
            {
                context.batcher.box(this.area.ex() - 4, this.area.y + 2, this.area.ex() - 2, this.area.y + 4, 0xFFF5C542);
            }

            super.render(context);
        }
    }

    private final class UIParamCell extends UIElement
    {
        private final IKey label;
        private final UITrackpad trackpad;

        private UIParamCell(InterpolationParameters.Param param, Interpolation interpolation)
        {
            this.label = UIKeys.C_INTERPOLATION.get("parameters." + param.key());
            this.trackpad = new UITrackpad((v) ->
            {
                InterpolationParameters.set(interpolation, param.slot(), v);

                if (UIInterpolationContextMenu.this.resetParamsButton != null)
                {
                    UIInterpolationContextMenu.this.resetParamsButton.setVisible(InterpolationParameters.hasNonZeroArgs(interpolation));
                }

                UIInterpolationContextMenu.this.accept();
            });
            this.trackpad.setValue(InterpolationParameters.get(interpolation, param.slot()));
            this.trackpad.tooltip(this.label, Direction.TOP);
            this.trackpad.relative(this).xy(0, 10).w(1F).h(17);
            this.add(this.trackpad);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String text = font.limitToWidth(this.label.get(), this.area.w - 2);

            context.batcher.text(text, this.area.x + 1, this.area.y, Colors.setA(Colors.WHITE, 0.65F));
            super.render(context);
        }
    }
}
