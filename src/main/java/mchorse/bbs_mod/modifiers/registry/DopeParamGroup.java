package mchorse.bbs_mod.modifiers.registry;

import java.util.List;

/**
 * A set of dope tracks of a modifier that the timeline shows as one collapsible subgroup under the modifier (the four
 * channels of a color, for instance), so the user can fold all of them away. Zero-UI: the title comes from the client
 * descriptor of the type.
 *
 * @param id     the id of the group, unique inside its type; the client descriptor labels it
 * @param params the ids of its tracks, members of {@link IModifierType#getDopeTrackParams()}, in the order they are listed
 */
public record DopeParamGroup(String id, List<String> params)
{}
