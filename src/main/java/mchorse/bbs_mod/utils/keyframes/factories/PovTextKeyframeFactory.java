package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.utils.interps.IInterp;

public final class PovTextKeyframeFactory implements IKeyframeFactory<PovText>
{
    @Override
    public PovText fromData(BaseType data)
    {
        return data.isMap() ? new PovText(data.asMap().getString("rich"), data.asMap().getString("plain")) : PovText.empty();
    }

    @Override
    public BaseType toData(PovText text)
    {
        MapType data = new MapType();
        data.putString("rich", text.rich());
        data.putString("plain", text.plain());
        return data;
    }

    @Override
    public PovText createEmpty()
    {
        return PovText.empty();
    }

    @Override
    public PovText copy(PovText value)
    {
        return value;
    }

    @Override
    public PovText interpolate(PovText previous, PovText a, PovText b, PovText next, IInterp interpolation, float factor)
    {
        return a;
    }
}
