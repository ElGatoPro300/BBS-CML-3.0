package mchorse.bbs_mod.modifiers.types.wind;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.modifiers.wind.WindModifier;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;

import java.util.function.Function;

/** Inspector for {@link WindModifier}: the wind, and what stays still. */
public class UIWindModifierPanel extends UIModifierPanel
{
    private final UITrackpad strength;
    private final UITrackpad direction;
    private final UITrackpad speed;
    private final UITrackpad gusts;
    private final UITrackpad height;
    private final UIToggle hangs;

    private WindModifier wind;

    public UIWindModifierPanel()
    {
        this.strength = this.number("strength", (wind) -> wind.strength).limit(0D, WindModifier.MAX_STRENGTH);
        this.direction = this.number("direction", (wind) -> wind.direction);
        this.speed = this.number("speed", (wind) -> wind.speed).limit(0D, WindModifier.MAX_SPEED);
        this.gusts = this.number("gusts", (wind) -> wind.gusts).limit(0D, 1D);
        this.height = this.number("height", (wind) -> wind.height).limit(0D, 1D);
        this.hangs = new UIToggle(WindLabels.own("hangs"), false, (b) ->
        {
            if (this.wind != null)
            {
                this.wind.hangs.set(b.getValue());
            }
        });
        this.hangs.tooltip(WindLabels.tip("hangs"));

        this.mountLayout();
    }

    private UITrackpad number(String param, Function<WindModifier, ValueFloat> value)
    {
        UITrackpad trackpad = this.keyedFloat(WindModifier.class, param, (wind, v) -> value.apply(wind).set(v));

        trackpad.tooltip(WindLabels.tip(param), Direction.BOTTOM);

        return trackpad;
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "wind.wind", UIKeys.C_MODIFIER_TYPE.get(WindModifier.ID), true,
            UI.labelRow(WindLabels.own("strength"), this.strength),
            UI.labelRow(WindLabels.own("direction"), this.direction),
            UI.labelRow(WindLabels.own("speed"), this.speed),
            UI.labelRow(WindLabels.own("gusts"), this.gusts),
            UI.labelRow(WindLabels.own("height"), this.height),
            this.hangs
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.wind = modifier instanceof WindModifier wind ? wind : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.wind == null)
        {
            return;
        }

        this.show(this.strength, this.wind.strength);
        this.show(this.direction, this.wind.direction);
        this.show(this.speed, this.wind.speed);
        this.show(this.gusts, this.wind.gusts);
        this.show(this.height, this.wind.height);
        this.hangs.setValue(this.wind.hangs.get());
    }

    private void show(UITrackpad trackpad, ValueFloat stored)
    {
        trackpad.setValue(this.animatableSink != null ? this.animatableSink.readFloat(stored.getId(), stored.get()) : stored.get());
    }
}
