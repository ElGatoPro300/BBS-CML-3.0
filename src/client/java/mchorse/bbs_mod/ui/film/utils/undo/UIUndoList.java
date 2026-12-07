package mchorse.bbs_mod.ui.film.utils.undo;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.undo.CompoundUndo;
import mchorse.bbs_mod.utils.undo.IUndo;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

public class UIUndoList<T> extends UIList<IUndo<T>>
{
    private IntSupplier activeIndexSupplier;
    private ToIntFunction<IUndo<T>> indexResolver;

    public UIUndoList(Consumer<List<IUndo<T>>> callback)
    {
        super(callback);

        this.scroll.scrollItemSize = 22;
        this.background();
        this.tooltip(IKey.EMPTY);
    }

    public void setActiveIndexSupplier(IntSupplier activeIndexSupplier)
    {
        this.activeIndexSupplier = activeIndexSupplier;
    }

    public void setIndexResolver(ToIntFunction<IUndo<T>> indexResolver)
    {
        this.indexResolver = indexResolver;
    }

    public int resolveOriginalIndex(IUndo<T> element, int fallbackIndex)
    {
        if (this.indexResolver != null && element != null)
        {
            return this.indexResolver.applyAsInt(element);
        }

        return fallbackIndex;
    }

    @Override
    protected String elementToString(UIContext context, int i, IUndo<T> element)
    {
        if (element instanceof ValueChangeUndo undo)
        {
            return undo.name.toString();
        }
        else if (element instanceof CompoundUndo<T> compoundUndo)
        {
            List<String> keys = new ArrayList<>();

            for (IUndo<T> undo : compoundUndo.getUndos())
            {
                if (undo instanceof ValueChangeUndo valueUndo)
                {
                    keys.add(valueUndo.name.toString());
                }
            }

            String prefix = StringUtils.findCommonPrefix(keys);

            if (prefix.endsWith("."))
            {
                prefix = prefix.substring(0, prefix.length() - 1);
            }

            return prefix + " (" + compoundUndo.getUndos().size() + ")";
        }

        return super.elementToString(context, i, element);
    }

    @Override
    protected void renderElementPart(UIContext context, IUndo<T> element, int i, int x, int y, boolean hover, boolean selected)
    {
        FontRenderer font = context.batcher.getFont();
        int realIndex = this.resolveOriginalIndex(element, i);
        int activeIndex = this.activeIndexSupplier != null ? this.activeIndexSupplier.getAsInt() : this.getIndex();
        boolean isCurrent = realIndex == activeIndex;
        boolean isFuture = activeIndex >= -1 && realIndex > activeIndex;

        if (isCurrent)
        {
            int accent = Colors.A100 | BBSSettings.primaryColor.get();

            context.batcher.box(x, y, x + 3, y + this.scroll.scrollItemSize, accent);
        }

        String stepBadge = "#" + (realIndex + 1);
        int badgeW = font.getWidth(stepBadge);
        int badgeX = x + 7;
        int textY = y + (this.scroll.scrollItemSize - font.getHeight()) / 2;
        int badgeColor = isCurrent ? (Colors.A100 | BBSSettings.primaryColor.get()) : (isFuture ? Colors.GRAY : Colors.LIGHTEST_GRAY);

        context.batcher.textShadow(stepBadge, badgeX, textY, badgeColor);

        int labelX = badgeX + Math.max(22, badgeW + 6);
        int maxW = Math.max(20, this.area.w - (labelX - this.area.x) - 8);
        String label = font.limitToWidth(this.elementToString(context, i, element), maxW);
        int textColor = isCurrent ? Colors.WHITE : (hover ? Colors.HIGHLIGHT : (isFuture ? Colors.GRAY : Colors.LIGHTER_GRAY));

        context.batcher.textShadow(label, labelX, textY, textColor);
    }

    @Override
    public void renderTooltip(UIContext context, Area area)
    {
        int index = this.getHoveredIndex(context);
        IUndo<T> safe = CollectionUtils.getSafe(this.getList(), index);

        if (safe != null)
        {
            int realIndex = this.resolveOriginalIndex(safe, index);
            String label = "#" + (realIndex + 1) + "  " + this.elementToString(context, index, safe);

            context.batcher.textCard(label, context.mouseX + 5, context.mouseY + 5);
        }
    }
}
