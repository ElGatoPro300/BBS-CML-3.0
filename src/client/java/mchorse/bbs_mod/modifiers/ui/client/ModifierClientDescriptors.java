package mchorse.bbs_mod.modifiers.ui.client;

import mchorse.bbs_mod.modifiers.types.outline.OutlineModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.trail.TrailModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifierClientDescriptor;
import mchorse.bbs_mod.resources.Link;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client registry of modifier presentation descriptors.
 */
public final class ModifierClientDescriptors
{
    public static final ModifierClientDescriptors INSTANCE = new ModifierClientDescriptors();

    private final Map<Link, IModifierClientDescriptor> descriptors = new LinkedHashMap<>();

    static
    {
        INSTANCE.register(new ShakeModifierClientDescriptor());
        INSTANCE.register(new VariablesModifierClientDescriptor());
        INSTANCE.register(new TrailModifierClientDescriptor());
        INSTANCE.register(new OutlineModifierClientDescriptor());
    }

    private ModifierClientDescriptors()
    {
    }

    public void register(IModifierClientDescriptor descriptor)
    {
        this.descriptors.put(descriptor.getTypeId(), descriptor);
    }

    public IModifierClientDescriptor get(Link typeId)
    {
        return this.descriptors.get(typeId);
    }

    public Collection<IModifierClientDescriptor> all()
    {
        return Collections.unmodifiableCollection(this.descriptors.values());
    }
}
