package mchorse.bbs_mod.forms;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What an edit of a form did with its body parts, for the paths that go to them by their place: {@code 1/0/transform}, {@code 1/head}. What another form does
 * when it takes the place of one is not a move: the paths stay.
 */
public record PartMoves(PartPlaces before, PartPlaces after)
{
    /** Goes before the id of a part that is gone, in a path that went to it. The part takes it again if it comes back. */
    public static final String GONE = "~";

    public boolean isNothing()
    {
        return this.before.equals(this.after);
    }

    /** @return the path to the same thing, which is the same path when it goes to no body part */
    public String follow(String path)
    {
        String[] segments = path.split(FormUtils.PATH_SEPARATOR, -1);
        PartPlaces from = this.before;
        PartPlaces to = this.after;

        for (int i = 0; i < segments.length; i++)
        {
            boolean gone = segments[i].startsWith(GONE);
            PartPlaces part = gone ? null : from.find(segments[i]);

            if (!gone && (part == null || !from.goesOnIn(to)))
            {
                break;
            }

            String uid = gone ? segments[i].substring(GONE.length()) : part.uid();
            int index = to.indexOf(uid);

            segments[i] = index < 0 ? GONE + uid : String.valueOf(index);

            /* What is inside of one that is gone is kept as it was */
            if (gone || index < 0)
            {
                break;
            }

            from = part;
            to = to.parts().get(index);
        }

        return String.join(FormUtils.PATH_SEPARATOR, segments);
    }

    /**
     * The same for the ids of some tracks, where two cannot have the same one. One that goes to nothing and is in the way of another that comes is set aside.
     *
     * @return the new id of each one that changes
     */
    public Map<String, String> follow(Collection<String> ids)
    {
        Map<String, String> moved = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();

        for (String id : ids)
        {
            String next = this.follow(id);

            if (!id.startsWith(GONE) && !next.equals(id))
            {
                moved.put(id, next);
                taken.add(next);
            }
        }

        for (String id : ids)
        {
            String next = this.follow(id);
            boolean free = !taken.contains(next) && (!ids.contains(next) || moved.containsKey(next));

            if (id.startsWith(GONE) && !next.equals(id) && free)
            {
                moved.put(id, next);
                taken.add(next);
            }
        }

        for (String id : ids)
        {
            if (taken.contains(id) && !moved.containsKey(id))
            {
                String aside = GONE + id;

                while (ids.contains(aside) || taken.contains(aside))
                {
                    aside = GONE + aside;
                }

                moved.put(id, aside);
                taken.add(aside);
            }
        }

        return moved;
    }
}
