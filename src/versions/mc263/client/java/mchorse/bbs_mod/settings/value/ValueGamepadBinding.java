package mchorse.bbs_mod.settings.value;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;

/**
 * What a gamepad button does, saved as text. The first files saved the ordinal of the action,
 * which is still read.
 */
public class ValueGamepadBinding extends BaseValueBasic<GamepadBinding>
{
    private final GamepadButton button;
    /** The binding of the same button along with the modifier, shown in the same row. */
    private ValueGamepadBinding combined;

    public ValueGamepadBinding(String id, GamepadButton button, GamepadBinding binding)
    {
        super(id, binding);

        this.button = button;
    }

    /** @return the button it belongs to, or {@code null} for the actions of the ring */
    public GamepadButton getButton()
    {
        return this.button;
    }

    public ValueGamepadBinding getCombined()
    {
        return this.combined;
    }

    public void setCombined(ValueGamepadBinding combined)
    {
        this.combined = combined;
    }

    /** The buttons that only some gamepads have are shown with one of those, or if they already do something. */
    @Override
    public boolean isVisible()
    {
        return super.isVisible() && (this.button == null || !this.button.extra || !this.isDefault() || !this.combined.isDefault()
            || BBSModClient.getGamepad().getDevice().hasButton(this.button));
    }

    @Override
    public BaseType toData()
    {
        return new StringType(this.value.toString());
    }

    @Override
    public void fromData(BaseType data)
    {
        GamepadBinding binding = null;

        if (data.isNumeric())
        {
            binding = GamepadBinding.of(GamepadAction.byOrdinal(data.asNumeric().intValue()));
        }
        else if (data.isString())
        {
            binding = GamepadBinding.parse(data.asString());
        }

        if (binding != null)
        {
            this.value = binding;
        }
    }
}
