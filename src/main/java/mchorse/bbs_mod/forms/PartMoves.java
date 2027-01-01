package mchorse.bbs_mod.forms;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What an edit of a form did with its body parts, for the paths that go to them by their place: {@code 1/0/transform}, {@code 1/head}. What another form does
 * when it takes the place of one is not a move: the paths stay.
 */
public record PartMoves(PartPlaces before, PartPlaces after)
{
    /** Goes before the id of a part that is gone, and of the ones inside of it, in a path that went to it. The part takes it again if it comes back. */
    public static final String GONE = "~";

    public boolean isNothing()
    {
        return this.before.equals(this.after);
    }

    /** @return the path to the same thing, which is the same path when it goes to no body part */
    public String follow(String path)
    {
        return this.follow(path, !path.contains(GONE));
    }

    /** @param another whether a form that took the place of another gets what that one had */
    private String follow(String path, boolean another)
    {
        List<String> segments = new ArrayList<>(List.of(path.split(FormUtils.PATH_SEPARATOR, -1)));
        List<PartPlaces> parts = this.before.getChain(segments);
        List<String> ids = new ArrayList<>(parts.stream().map(PartPlaces::uid).toList());

        while (ids.size() < segments.size() && segments.get(ids.size()).startsWith(GONE))
        {
            ids.add(segments.get(ids.size()).substring(GONE.length()));
        }

        /* The last one that is somewhere takes what is inside of it there, also out of one that is gone */
        List<Integer> way = List.of();
        List<Integer> at = way;
        int found = 0;

        for (int i = 0; i < ids.size(); i++)
        {
            at = this.after.locate(at, ids.get(i));

            if (at != null)
            {
                way = at;
                found = i + 1;
            }
        }

        if (found < parts.size() && (!another || (found == 0 ? this.before : parts.get(found - 1)).goesOnIn(this.after.get(way), this.before)))
        {
            /* What is inside of it can change places too before it comes back */
            for (int i = found; i < ids.size(); i++)
            {
                segments.set(i, GONE + ids.get(i));
            }
        }

        List<String> moved = new ArrayList<>(way.stream().map(String::valueOf).toList());

        moved.addAll(segments.subList(found, segments.size()));

        return String.join(FormUtils.PATH_SEPARATOR, moved);
    }

    /**
     * The same for the ids of some tracks, where two cannot have the same one. The ones of the parts that are there go first, and then the ones of the parts that
     * went away. What goes to nothing is set aside when it is in the way.
     *
     * @return the new id of each one that changes
     */
    public Map<String, String> follow(Collection<String> ids)
    {
        Map<String, String> moved = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();

        for (Standing standing : Standing.values())
        {
            for (String id : ids)
            {
                if (this.getStanding(id) != standing)
                {
                    continue;
                }

                String next = this.follow(id);

                next = taken.contains(next) ? this.follow(id, false) : next;

                while (taken.contains(next))
                {
                    next = GONE + (ids.contains(GONE + next) ? GONE : "") + next;
                }

                taken.add(next);

                if (!next.equals(id))
                {
                    moved.put(id, next);
                }
            }
        }

        return moved;
    }

    /** What a track goes to, the first one being the one that keeps its id. */
    private enum Standing
    {
        THERE, GONE, NOWHERE
    }

    private Standing getStanding(String id)
    {
        List<String> segments = List.of(id.split(FormUtils.PATH_SEPARATOR, -1));
        List<PartPlaces> parts = this.before.getChain(segments);

        if (id.contains(GONE))
        {
            return Standing.GONE;
        }

        boolean lost = !parts.isEmpty() && this.after.getChain(List.of(this.follow(id).split(FormUtils.PATH_SEPARATOR, -1))).stream().noneMatch((part) -> part.uid().equals(parts.get(parts.size() - 1).uid()));
        boolean further = parts.size() < segments.size() && !segments.get(parts.size()).isEmpty() && segments.get(parts.size()).chars().allMatch(Character::isDigit);

        return lost || further ? Standing.NOWHERE : Standing.THERE;
    }
}
