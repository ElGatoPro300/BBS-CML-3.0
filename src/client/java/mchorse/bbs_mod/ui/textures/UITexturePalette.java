package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.textures.TexturePalettes;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPalette;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Palette extraction uses the visible composite, never just the active layer. */
public final class UITexturePalette extends UIElement
{
    private final Supplier<UITextureEditor> current;
    private final UIScrollView scroll = UI.scrollView(6, 6);
    private final UIColorPalette swatches;
    private final UIColorPalette favorites;
    private final Supplier<Color> primary;
    private int[] shown = new int[0];

    public UITexturePalette(Supplier<UITextureEditor> current, Consumer<Integer> select, Supplier<Color> primary)
    {
        this.current = current;
        this.primary = primary;
        this.scroll.relative(this).y(28).w(1F).h(1F, -28);
        this.swatches = new UIColorPalette((color) -> select.accept(color.getARGBColor())).cellSize(16);
        this.favorites = new UIColorPalette((color) -> select.accept(color.getARGBColor()))
            .colors(BBSSettings.favoriteColors.getCurrentColors()).cellSize(16);
        this.favorites.context((menu) ->
        {
            int index = this.favorites.getIndex(this.getContext());
            if (this.favorites.hasColor(index))
            {
                menu.action(Icons.REMOVE, UIKeys.COLOR_CONTEXT_FAVORITES_REMOVE, () ->
                {
                    BBSSettings.favoriteColors.remove(index);
                    this.resize();
                });
            }
        });
        UIIcon extract = TextureEditorStyle.icon(Icons.EYEDROPPER,
            UIKeys.TEX_PALETTE, (button) -> this.extract());
        UIIcon add = TextureEditorStyle.icon(Icons.ADD,
            UIKeys.COLOR_CONTEXT_FAVORITES_ADD, (button) ->
            {
                BBSSettings.favoriteColors.addColor(this.primary.get());
                this.resize();
            });
        UIIcon more = TextureEditorStyle.icon(Icons.MORE, UIKeys.TEXTURE_PAINTER_PALETTE_PRESETS,
            (button) -> this.getContext().replaceContextMenu(button.createContextMenu(this.getContext())));

        more.context((menu) ->
        {
            menu.action(Icons.BLOCK, UIKeys.TEXTURE_PAINTER_PALETTE_VANILLA, () -> this.fill(TexturePalettes.Preset.VANILLA.colors()));
            menu.action(Icons.TREE, UIKeys.TEXTURE_PAINTER_PALETTE_NATURE, () -> this.fill(TexturePalettes.Preset.NATURE.colors()));
            menu.action(Icons.SUN, UIKeys.TEXTURE_PAINTER_PALETTE_NETHER, () -> this.fill(TexturePalettes.Preset.NETHER.colors()));
            menu.action(Icons.SPHERE, UIKeys.TEXTURE_PAINTER_PALETTE_END, () -> this.fill(TexturePalettes.Preset.END.colors()));
            menu.action(Icons.JOYSTICK, UIKeys.TEXTURE_PAINTER_PALETTE_PICO8, () -> this.fill(TexturePalettes.Preset.PICO8.colors()));
            menu.action(Icons.DOWNLOAD, UIKeys.TEXTURE_PAINTER_PALETTE_IMPORT, this::importPalette);
            menu.action(Icons.UPLOAD, UIKeys.TEXTURE_PAINTER_PALETTE_EXPORT, () -> Window.setClipboard(TexturePalettes.format(this.shown)));
        });

        UIElement toolbar = UI.row(4, extract, add, more);
        toolbar.relative(this).xy(4, 4).h(20);
        this.scroll.add(this.swatches, UI.label(UIKeys.COLOR_FAVORITE), this.favorites);
        this.add(toolbar, this.scroll);
        this.fill(new int[] {0xff000000, 0xffffffff, 0xff808080, 0xffff0000, 0xffff8000, 0xffffff00,
            0xff00ff00, 0xff00ffff, 0xff0080ff, 0xff0000ff, 0xff8000ff, 0xffff00ff});
    }

    private void fill(int[] colors)
    {
        this.shown = colors.clone();
        List<Color> values = new ArrayList<>();
        for (int color : colors)
        {
            values.add(new Color().set(color, true));
        }
        this.swatches.colors(values);
        if (this.getParent() != null)
        {
            this.resize();
        }
    }

    @Override
    public void resize()
    {
        super.resize();
        int width = Math.max(16, this.area.w - 12);
        this.swatches.h(this.swatches.getHeight(width));
        this.favorites.h(this.favorites.getHeight(width));
        this.scroll.resize();
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, TextureEditorStyle.panel());
        super.render(context);
    }

    /** Replaces the swatches with the colours of the clipboard, when there are any in it. */
    private void importPalette()
    {
        int[] colors = TexturePalettes.parse(Window.getClipboard());

        if (colors.length > 0)
        {
            this.fill(colors);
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
