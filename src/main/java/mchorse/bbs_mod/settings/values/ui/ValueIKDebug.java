package mchorse.bbs_mod.settings.values.ui;

/**
 * The IK debug overlay's look, drawn by {@code ModelIKDebug}.
 */
public class ValueIKDebug extends ValueModelDebug
{
    public final ValueDebugElement tip = this.element("tip", false, 0x4da3ff, 4F, ValueDebugElement.SHAPE_CROSS);
    public final ValueDebugElement target = this.element("target", 0xffffff, 4F, ValueDebugElement.SHAPE_SPHERE);
    public final ValueDebugElement pole = this.element("pole", 0xff8c26, 3F, ValueDebugElement.SHAPE_SPHERE);
    /** The bones shown as controllers, which no chain goes after. */
    public final ValueDebugElement controller = this.element("controller", 0xffd84d, 5F, ValueDebugElement.SHAPE_CUBE);

    public ValueIKDebug(String id)
    {
        super(id, true, true, 0xe6ebf2, 1F, false, 0xe6ebf2, 2.5F);
    }
}
