package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.Experimental;

import java.util.List;

/**
 * What can be animated of a loaded model.
 *
 * @param bones in the order of the hierarchy, every parent before its children
 */
@Experimental
public record ModelDescription(String id, List<Bone> bones, List<String> shapeKeys, List<String> animations)
{
    /** @param parent the name of the parent bone, or an empty string */
    public record Bone(String name, String parent)
    {}
}
