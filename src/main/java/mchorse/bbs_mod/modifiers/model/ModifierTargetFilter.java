package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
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
    /**
     * Scope Form: whether the modifier also acts on the body parts of the form (the forms that hang from it), not only on the form
     * itself. Read by the types that support it ({@link mchorse.bbs_mod.modifiers.registry.IModifierType#supportsIncludeBodyParts()}).
     */
    public final ValueBoolean includeBodyParts = new ValueBoolean("include_body_parts", true);

    public ModifierTargetFilter(String id)
    {
        super(id);

        this.add(this.scope);
        this.add(this.targets);
        this.add(this.includeBodyParts);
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
}
