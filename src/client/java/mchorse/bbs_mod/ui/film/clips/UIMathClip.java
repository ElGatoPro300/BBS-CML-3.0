package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.widgets.UIBitToggle;
import mchorse.bbs_mod.ui.film.utils.UITextboxHelp;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

public class UIMathClip extends UIClip<MathClip>
{
    public UITextboxHelp expression;
    public UIBitToggle active;
    public UISection mathSection;

    public UIMathClip(MathClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.expression = new UITextboxHelp(1000, (str) ->
        {
            this.clip.expression.setExpression(str);
            this.markExpression(str);
        });
        this.expression.link("https://github.com/mchorse/aperture/wiki/Math-Expressions").tooltip(UIKeys.CAMERA_PANELS_MATH);

        this.active = new UIBitToggle((value) -> this.clip.active.set(value)).all();
    }

    /** Red when the expression does not parse or names a timeline variable this clip cannot read (the tooltip says which). */
    private void markExpression(String text)
    {
        List<String> unknown = this.clip.unknownVariables(text);

        this.expression.setColor(this.clip.expression.isErrored() || !unknown.isEmpty() ? Colors.RED : Colors.WHITE);
        this.expression.tooltip(unknown.isEmpty() ? UIKeys.CAMERA_PANELS_MATH : UIKeys.FILM_VARIABLES_UNKNOWN.format(String.join(", ", unknown)));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.mathSection = new UISection(UIKeys.CAMERA_PANELS_EXPRESSION, this.expression, this.active);
        this.panels.add(this.mathSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.expression.setText(this.clip.expression.toString());
        this.markExpression(this.expression.getText());
        this.active.setValue(this.clip.active.get());
    }
}
