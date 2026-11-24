package mchorse.bbs_mod.modifiers.model;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * One inspector mask row: a group id plus the component ids present in the
 * type's options (already filtered). Built by {@link ModifierComponentMaskLayout}.
 */
public final class ModifierComponentMaskGroup
{
    public final String groupId;
    public final List<String> componentIds;

    public ModifierComponentMaskGroup(String groupId, List<String> componentIds)
    {
        this.groupId = Objects.requireNonNull(groupId, "groupId");
        this.componentIds = Collections.unmodifiableList(
            List.copyOf(Objects.requireNonNull(componentIds, "componentIds"))
        );
    }
}
