package mchorse.bbs_mod.modifiers.types.overlay;

import mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.values.UIValues;

/**
 * Inspector for {@link OverlayTextureModifier}. The images are keyed in the tracks under the modifier in the timeline and the
 * scope chooses which forms there are tracks for; the panel has the one choice on how they are mixed.
 */
public class UIOverlayTextureModifierPanel extends UIModifierPanel
{
    private final UIToggle hideBelow;

    public UIOverlayTextureModifierPanel()
    {
        this(true);
    }

    /** @param mount {@code false} for a subclass that makes controls of its own and mounts the column itself */
    protected UIOverlayTextureModifierPanel(boolean mount)
    {
        this.hideBelow = new UIToggle(UIKeys.FORMS_EDITORS_MODIFIERS_HIDE_BELOW, false, (b) ->
        {
            if (!(this.modifier instanceof OverlayTextureModifier overlay))
            {
                return;
            }

            if (this.animatableSink != null)
            {
                this.animatableSink.writeBoolean("hide_below", b.getValue());
            }
            else
            {
                overlay.hideBelow.set(b.getValue());
            }
        });
        this.hideBelow.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("overlay_texture.hide_below"));
        UIValues.resettable(this.hideBelow, () ->
            this.animatableSink == null && this.modifier instanceof OverlayTextureModifier overlay ? overlay.hideBelow : null, this::fillTypeFields);

        this.keyedParams(this.hideBelow, "hide_below");

        if (mount)
        {

            this.mountLayout();
        }
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(this.hideBelow);
    }

    /** The Limb scope of this type lists the forms and the body parts: a bone has no texture of its own. */
    @Override
    protected boolean listsBones()
    {
        return false;
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.modifier instanceof OverlayTextureModifier overlay)
        {
            boolean stored = overlay.hideBelow.get();

            this.hideBelow.setValue(this.animatableSink == null ? stored : this.animatableSink.readBoolean("hide_below", stored));
        }
    }
}
