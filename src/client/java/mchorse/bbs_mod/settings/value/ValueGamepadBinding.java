package mchorse.bbs_mod.settings.value;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.input.GamepadAction;

/**
 * What a gamepad button does, saved by the id of the action. Files from before saved its ordinal,
 * which is still read.
 */
public class ValueGamepadBinding extends BaseValueBasic<GamepadAction>
{
    public ValueGamepadBinding(String id, GamepadAction action)
    {
        super(id, action);
    }

    @Override
    public BaseType toData()
    {
        return new StringType(this.value.id);
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data.isNumeric())
        {
            this.value = GamepadAction.byOrdinal(data.asNumeric().intValue());
        }
        else if (data.isString())
        {
            GamepadAction action = GamepadAction.byId(data.asString());

            if (action != null)
            {
                this.value = action;
            }
        }
    }
}
