package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Palette extraction uses the visible composite, never just the active layer. */
public final class UITexturePalette extends UIElement
{
    private final Supplier<UITextureEditor> current;
    private final Consumer<Integer> select;
    private final UIElement swatches = new UIElement();

    public UITexturePalette(Supplier<UITextureEditor> current, Consumer<Integer> select)
    {
        this.current = current;
        this.select = select;
        this.column(4).vertical().stretch();
        UIButton extract = new UIButton(UIKeys.TEX_PALETTE, (button) -> this.extract());
        this.add(extract, this.swatches);
        this.fill(new int[] {0xff000000, 0xffffffff, 0xff808080, 0xffff0000, 0xffff8000, 0xffffff00,
            0xff00ff00, 0xff00ffff, 0xff0080ff, 0xff0000ff, 0xff8000ff, 0xffff00ff});
    }

    private void fill(int[] colors)
    {
        this.swatches.removeAll();
        this.swatches.column(3).vertical().stretch();
        for (int i = 0; i < colors.length; i += 6)
        {
            UIElement row = new UIElement();
            row.row(3).resize().height(18);
            for (int j = i; j < Math.min(colors.length, i + 6); j++)
            {
                int color = colors[j];
                UIButton swatch = new UIButton(IKey.EMPTY, (button) -> this.select.accept(color)).color(color);
                swatch.tooltip(IKey.raw(String.format("#%08X", color)));
                swatch.wh(22, 18);
                row.add(swatch);
            }
            this.swatches.add(row.h(18));
        }
        if (this.getParent() != null)
        {
            this.getParent().resize();
        }
    }

    private void extract()
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        Map<Integer, Integer> counts = new HashMap<>();
        TextureProject project = editor.session().project;
        int count = project.width.get() * project.height.get();
        int stride = Math.max(1, (count + 65535) / 65536);
        for (int index = 0; index < count; index += stride)
        {
            int color = project.composite(index);
            if ((color >>> 24) != 0)
            {
                counts.merge(color, 1, Integer::sum);
            }
        }
        this.fill(counts.entrySet().stream().sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed())
            .limit(24).mapToInt(Map.Entry::getKey).toArray());
    }
}
