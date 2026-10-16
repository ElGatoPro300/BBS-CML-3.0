package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

import java.util.Collections;

/**
 * One scope per modifier instance. Limb targets are an explicit selected-id
 * set ({@link #targets}); there is no whitelist/blacklist mode.
 */
public class ModifierTargetFilter extends ValueGroup
{
    public final ValueString scope = new ValueString("scope", ModifierScope.FORM.id);
    public final ValueStringKeys targets = new ValueStringKeys("targets");

    public ModifierTargetFilter(String id)
    {
        super(id);

        this.add(this.scope);
        this.add(this.targets);
    }

    public ModifierScope getScope()
    {
        return ModifierScope.fromId(this.scope.get());
    }

    /**
     * Legacy stacks may still carry a {@code mode} key. Blacklist cannot be
     * inverted without the full bone set, so those targets are cleared.
     * Legacy {@code body_part} scope is rewritten to {@link ModifierScope#LIMB}.
     */
    @Override
    public void fromData(BaseType data)
    {
        boolean clearTargets = false;

        if (data != null && data.isMap())
        {
            MapType map = data.asMap();

            if (map.has("mode") && "blacklist".equals(map.getString("mode")))
            {
                clearTargets = true;
            }
        }

        super.fromData(data);

        String raw = this.scope.get();
        ModifierScope resolved = ModifierScope.fromId(raw);

        if (!resolved.id.equals(raw))
        {
            this.scope.set(resolved.id);
        }

        if (clearTargets)
        {
            this.targets.set(Collections.emptySet());
        }
    }

    public boolean matches(ModifierScope scope, String target)
    {
        ModifierScope own = this.getScope();

        if (own != scope)
        {
            return false;
        }

        if (own == ModifierScope.FORM)
        {
            return true;
        }

        if (own.isChannelOverlay())
        {
            /* Limb/Form pose playback does not use Replay/Clip channel overlays. */
            return false;
        }

        /* {@code target} is a bare bone name from pose playback. */
        return ModifierLimbPaths.matchesLimbBone(this.targets.get(), target);
    }

    public boolean matchesBodyPart(BodyPart part)
    {
        if (this.getScope() != ModifierScope.LIMB)
        {
            return false;
        }

        return ModifierLimbPaths.matchesBodyPart(this.targets.get(), part);
    }
}
