package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class UIAttackActionClip extends UIActionClip<AttackActionClip>
{
    private UIEntityActionTarget target;
    public UITrackpad damage;
    public UISection attackSection;

    public UIAttackActionClip(AttackActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected boolean hurts()
    {
        return true;
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.target = new UIEntityActionTarget(this.clip.target, this.editor);
        this.damage = new UITrackpad((v) -> this.editor.editMultiple(this.clip.damage, (damage) -> damage.set(v.floatValue())));
        this.damage.limit(0F);
        this.capturedSounds.tooltip(UIKeys.ACTIONS_MUTE_DAMAGE_SOUND_TOOLTIP);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.attackSection = new UISection(UIKeys.ACTIONS_ATTACK_DAMAGE, this.damage, this.capturedSounds);
        this.panels.add(this.attackSection, this.target);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.target.fill();
        this.damage.setValue(this.clip.damage.get());
    }
}
