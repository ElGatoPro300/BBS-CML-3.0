package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.blocks.InteractBlockActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.widgets.UIBlockHitResult;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;

public class UIInteractBlockActionClip extends UIActionClip<InteractBlockActionClip>
{
    public UIBlockHitResult hit;
    public UIToggle hand;

    public UISection positionSection;
    public UISection hitSection;
    public UISection directionSection;

    public UIInteractBlockActionClip(InteractBlockActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.hit = new UIBlockHitResult(this.editor);
        this.hand = new UIToggle(UIKeys.ACTIONS_ITEM_MAIN_HAND, (b) -> this.editor.editMultiple(this.clip.hand, (hand) -> hand.set(b.getValue())));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.positionSection = new UISection(UIKeys.ACTIONS_BLOCK_POSITION, new UITransformRow(this.hit.x, this.hit.y, this.hit.z));
        this.hitSection = new UISection(UIKeys.ACTIONS_BLOCK_HIT, new UITransformRow(this.hit.hitX, this.hit.hitY, this.hit.hitZ));
        this.directionSection = new UISection(UIKeys.ACTIONS_BLOCK_DIRECTION, this.hit.direction, this.hit.inside, this.hand);

        this.panels.add(this.positionSection, this.hitSection, this.directionSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.hit.fill(this.clip.hit);
        this.hand.setValue(this.clip.hand.get());
    }
}
