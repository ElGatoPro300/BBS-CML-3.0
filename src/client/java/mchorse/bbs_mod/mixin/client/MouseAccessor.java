package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.MouseHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MouseHandler.class)
public interface MouseAccessor
{
    @Accessor("xpos")
    public double bbs$getX();

    @Accessor("ypos")
    public double bbs$getY();

    @Accessor("xpos")
    public void bbs$setX(double x);

    @Accessor("ypos")
    public void bbs$setY(double y);

    @Accessor("accumulatedDX")
    public void bbs$setCursorDeltaX(double cursorDeltaX);

    @Accessor("accumulatedDY")
    public void bbs$setCursorDeltaY(double cursorDeltaY);

    public static double getX(MouseHandler mouse)
    {
        return ((MouseAccessor) (Object) mouse).bbs$getX();
    }

    public static double getY(MouseHandler mouse)
    {
        return ((MouseAccessor) (Object) mouse).bbs$getY();
    }
}
