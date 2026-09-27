package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.List;

/**
 * The reference frame a gizmo edit operates in (Blender's transform orientation).
 */
public enum TransformSpace
{
    /** The bone's own axes — the gizmo and constrained edits follow the pose. */
    LOCAL(true, Icons.SPACE_LOCAL, UIKeys.TRANSFORMS_SPACE_LOCAL),

    /** The scene's flat axes, which never follow the pose. */
    GLOBAL(true, Icons.SPACE_GLOBAL, UIKeys.TRANSFORMS_SPACE_GLOBAL),

    /** The camera's right/up/forward, shared by drawing and editing. */
    VIEW(true, Icons.SPACE_VIEW, UIKeys.TRANSFORMS_SPACE_VIEW),

    /** The frame the bone's channels compose in — its parent bone's rendered frame. */
    PARENT(true, Icons.SPACE_PARENT, UIKeys.TRANSFORMS_SPACE_PARENT),

    /** The map's own axes. */
    WORLD(true, Icons.SPHERE, UIKeys.TRANSFORMS_SPACE_WORLD);

    public final boolean implemented;
    public final Icon icon;
    public final IKey label;

    TransformSpace(boolean implemented, Icon icon, IKey label)
    {
        this.implemented = implemented;
        this.icon = icon;
        this.label = label;
    }

    public static final List<TransformSpace> DISPLAY_ORDER = List.of(PARENT, LOCAL, GLOBAL, VIEW, WORLD);

    public boolean isLocal()
    {
        return this == LOCAL;
    }

    public boolean placesOnOwnFrame()
    {
        return this == LOCAL;
    }

    public static TransformSpace load()
    {
        TransformSpace[] values = values();
        int idx = BBSSettings.transformSpace != null ? BBSSettings.transformSpace.get() : 3;
        TransformSpace space = values[MathUtils.clamp(idx, 0, values.length - 1)];

        return space.implemented ? space : PARENT;
    }

    public void remember()
    {
        if (BBSSettings.transformSpace != null)
        {
            BBSSettings.transformSpace.set(this.ordinal());
        }
    }
}
