package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public final class UIPovScreenEffectClip extends UIPovVisualClip<PovScreenEffectClip>
{
    public UIPovScreenEffectClip(PovScreenEffectClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.intensity, UIKeys.CAMERA_PANELS_IMAGE_OPACITY);
        this.sheet(this.clip.phase, UIKeys.CAMERA_PANELS_TICK);
        this.sheet(this.clip.scale, UIKeys.TRANSFORMS_SCALE);
        this.sheet(this.clip.offsetX, UIKeys.HOTBAR.get("x"));
        this.sheet(this.clip.offsetY, UIKeys.HOTBAR.get("y"));
        this.sheet(this.clip.tint, UIKeys.CAMERA_PANELS_IMAGE_COLOR);
        this.sheet(this.clip.texture, UIKeys.CAMERA_PANELS_IMAGE_TEXTURE);
        this.sheet(this.clip.item, UIKeys.ACTIONS_ITEM_STACK);
        this.sheet(this.clip.block, UIKeys.ACTIONS_BLOCK_STATE);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.BOSS_BAR.get("style"), new UIButton(UIKeys.BOSS_BAR.get("style"), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                for (String type : PovScreenEffectClip.TYPES)
                {
                    menu.action(Icons.MATERIAL, IKey.constant("minecraft:screen_effect/" + type), () ->
                        this.editor.editMultiple(this.clip.type, value -> value.set(type)));
                }
            }))));
    }
}
