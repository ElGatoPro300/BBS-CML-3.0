package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIColorPicker;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** Persistent color controls synchronize the existing primary and secondary paint suppliers. */
public final class UITextureColorPanel extends UIElement
{
    private final UIColor primary;
    private final UIColor secondary;
    private final UIColorPicker picker;
    private final UIButton first;
    private final UIButton second;
    private boolean secondarySelected;
    private int seen;

    public UITextureColorPanel(UIColor primary, UIColor secondary)
    {
        this.primary = primary;
        this.secondary = secondary;
        this.picker = new UIColorPicker((color) ->
        {
            this.selected().setColor(color);
            this.seen = color;
        }).editAlpha().embedded(64);
        this.first = TextureEditorStyle.button(IKey.EMPTY, (button) -> this.select(false));
        this.second = TextureEditorStyle.button(IKey.EMPTY, (button) -> this.select(true));
        this.first.relative(this).xy(4, 4).wh(18, 18);
        this.second.relative(this).xy(26, 4).wh(18, 18);
        UIIcon swap = TextureEditorStyle.icon(Icons.REFRESH, UIKeys.TEXTURES_KEYS_SWAP, (button) -> this.swap());
        swap.relative(this).xy(46, 3);
        this.picker.full(this);
        this.add(this.picker, this.first, this.second, swap);
        this.select(false);
    }

    private UIColor selected()
    {
        return this.secondarySelected ? this.secondary : this.primary;
    }

    private void select(boolean secondary)
    {
        this.secondarySelected = secondary;
        this.seen = this.selected().picker.color.getARGBColor();
        this.picker.setColor(this.seen);
    }

    public void swap()
    {
        int color = this.primary.picker.color.getARGBColor();
        this.primary.setColor(this.secondary.picker.color.getARGBColor());
        this.secondary.setColor(color);
    }

    @Override
    public void resize()
    {
        super.resize();
        boolean narrow = this.area.w < 200;
        this.picker.embedded(narrow ? 0 : 64);
        this.picker.relative(this).y(narrow ? 25 : 0).w(1F).h(1F, narrow ? -25 : 0);
        this.picker.resize();
    }

    @Override
    public void render(UIContext context)
    {
        context.batcher.clip(this.area, context);
        this.area.render(context.batcher, TextureEditorStyle.panel());
        int color = this.selected().picker.color.getARGBColor();
        if (color != this.seen)
        {
            this.seen = color;
            this.picker.setColor(color);
        }
        this.first.color(this.primary.picker.color.getARGBColor(), this.primary.picker.color.getARGBColor());
        this.second.color(this.secondary.picker.color.getARGBColor(), this.secondary.picker.color.getARGBColor());
        super.render(context);
        UIButton active = this.secondarySelected ? this.second : this.first;
        context.batcher.outline(active.area.x - 1, active.area.y - 1, active.area.ex() + 1, active.area.ey() + 1, TextureEditorStyle.accent());
        context.batcher.unclip(context);
    }
}
