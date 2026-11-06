package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import java.util.function.BiConsumer;

/** Shared texture override controls for poses and individual limb keyframes. */
public final class UIBoneTexture extends UIElement
{
    public final UIButton pick;
    public final UIIcon reset;
    public final UIToggle children;
    private final BiConsumer<Link, Boolean> callback;
    private Link texture;

    public UIBoneTexture(BiConsumer<Link, Boolean> callback)
    {
        this.callback = callback;
        this.pick = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE, button ->
            UITexturePicker.open(this.getContext(), LinkUtils.copy(this.texture), this::choose));
        this.reset = new UIIcon(Icons.REMOVE, button -> this.choose(null));
        this.reset.tooltip(UIKeys.GENERAL_REMOVE);
        this.children = new UIToggle(UIKeys.POSE_CONTEXT_APPLY, button -> this.callback.accept(this.texture, button.getValue()));
        this.children.tooltip(UIKeys.POSE_CONTEXT_APPLY_TOOLTIP);
        this.pick.relative(this).w(1F, -24).h(20);
        this.reset.relative(this).x(1F, -20).w(20).h(20);
        this.children.relative(this).y(22).w(1F).h(UIConstants.CONTROL_HEIGHT);
        this.h(22 + UIConstants.CONTROL_HEIGHT);
        this.add(this.pick, this.reset, this.children);
        this.setValue(null);
    }

    public void choose(Link texture)
    {
        this.texture = LinkUtils.copy(texture);
        if (texture == null) this.children.setValue(false);
        this.updateTextureLabel();
        this.callback.accept(this.texture, this.children.getValue());
    }

    public void setValue(PoseTransform transform)
    {
        this.texture = transform == null ? null : LinkUtils.copy(transform.texture);
        this.updateTextureLabel();
        this.children.setValue(transform != null && transform.textureChildren);
        this.setEnabled(transform != null);
    }

    private void updateTextureLabel()
    {
        this.pick.label = this.texture == null ? UIKeys.FORMS_EDITOR_MODEL_PICK_TEXTURE : IKey.constant(this.texture.toString());
        this.pick.tooltip(this.pick.label);
        this.reset.setEnabled(this.texture != null);
    }
}
