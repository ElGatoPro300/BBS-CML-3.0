package mchorse.bbs_mod.api.values;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.data.types.BaseType;

import java.util.List;

/**
 * What an addon can learn about one value of a tree without knowing its class.
 *
 * @param path the segments from the root the node was asked from; an id can hold a slash, so they are never joined
 * @param type the simple name of the value class, for reading only
 * @param keyframeType the id of the keyframe factory of a channel or of a property that can be animated, or an empty string
 * @param children how many values it holds; a channel counts its keyframes
 * @param data a copy of the data of a value with nothing below it, or null
 */
@Experimental
public record ValueNode(List<String> path, String type, Kind kind, String keyframeType, int children, BaseType data)
{
    public enum Kind
    {
        GROUP,
        LIST,
        CHANNEL,
        VALUE
    }
}
