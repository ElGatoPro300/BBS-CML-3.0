package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the body parts of a form are at a moment, by the id each one keeps wherever it goes.
 *
 * @param uid   empty for the form itself
 * @param parts in their order
 */
public record PartPlaces(String uid, List<PartPlaces> parts)
{
    public static PartPlaces of(Form form)
    {
        return of("", form);
    }

    private static PartPlaces of(String uid, Form form)
    {
        List<PartPlaces> parts = new ArrayList<>();

        if (form != null)
        {
            for (BodyPart part : form.parts.getAllTyped())
            {
                parts.add(of(part.getUid(), part.getForm()));
            }
        }

        return new PartPlaces(uid, parts);
    }

    /** @return the parts that a path goes through, one inside of another */
    List<PartPlaces> getChain(List<String> path)
    {
        List<PartPlaces> chain = new ArrayList<>();
        PartPlaces at = this;

        for (String segment : path)
        {
            int index = at.parts.size() - 1;

            while (index >= 0 && !segment.equals(String.valueOf(index)))
            {
                index -= 1;
            }

            if (index < 0)
            {
                break;
            }

            at = at.parts.get(index);
            chain.add(at);
        }

        return chain;
    }

    PartPlaces get(List<Integer> way)
    {
        PartPlaces at = this;

        for (int index : way)
        {
            at = at.parts.get(index);
        }

        return at;
    }

    /**
     * Looks for a part in another one, and then everywhere, as it can have been put in another. The ids of the forms that were made before there were any are
     * their places, and are in many parts.
     *
     * @param holder the way to the one it was in, or {@code null} when that one is gone
     * @return the way to it, or {@code null} when it is not there, or in more than one place
     */
    List<Integer> locate(List<Integer> holder, String uid)
    {
        List<PartPlaces> siblings = holder == null ? List.of() : this.get(holder).parts;

        for (int i = 0; i < siblings.size(); i++)
        {
            if (siblings.get(i).uid().equals(uid))
            {
                List<Integer> way = new ArrayList<>(holder);

                way.add(i);

                return way;
            }
        }

        List<List<Integer>> found = new ArrayList<>();

        if (!uid.chars().allMatch(Character::isDigit))
        {
            this.search(uid, List.of(), found);
        }

        return found.size() == 1 ? found.get(0) : null;
    }

    private void search(String uid, List<Integer> way, List<List<Integer>> found)
    {
        for (int i = 0; i < this.parts.size(); i++)
        {
            List<Integer> next = new ArrayList<>(way);

            next.add(i);

            if (this.parts.get(i).uid().equals(uid))
            {
                found.add(next);
            }

            this.parts.get(i).search(uid, next, found);
        }
    }

    /**
     * Whether what is there now came from an edit of this one. When all of its parts are new, another form took its place.
     *
     * @param before all that there was
     */
    boolean goesOnIn(PartPlaces other, PartPlaces before)
    {
        if (other.parts.isEmpty() || other.parts.stream().anyMatch((part) -> before.locate(null, part.uid()) != null))
        {
            return true;
        }

        return this.parts.stream().anyMatch((part) -> other.parts.stream().anyMatch((there) -> there.uid().equals(part.uid())));
    }
}
