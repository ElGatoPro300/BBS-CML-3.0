import mchorse.bbs_mod.film.groups.GroupCombine;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.film.groups.GroupTrackSet;
import mchorse.bbs_mod.film.groups.GroupTrackSet.Property;
import mchorse.bbs_mod.film.groups.GroupTree;
import mchorse.bbs_mod.film.groups.GroupTree.Node;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Checks the paths of the replay groups and the tree the replay list is built from. */
public final class GroupTreeCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        paths();
        nesting();
        collapsing();
        strays();
        combine();
        trackSet();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("GroupTreeCheck passed");
    }

    private static void paths()
    {
        expect("ids of a path", GroupPaths.ids("a/b/c").equals(List.of("a", "b", "c")) && GroupPaths.ids("").isEmpty() && GroupPaths.ids(null).isEmpty());
        expect("child path", GroupPaths.child("", "a").equals("a") && GroupPaths.child("a", "b").equals("a/b"));
        expect("parent and last", GroupPaths.parent("a/b").equals("a") && GroupPaths.parent("a").isEmpty() && GroupPaths.last("a/b").equals("b") && GroupPaths.last("").isEmpty());
        expect("depth", GroupPaths.depth("") == 0 && GroupPaths.depth("a/b/c") == 3);
        expect("contains", GroupPaths.contains("a/b", "b") && !GroupPaths.contains("a/b", "c") && !GroupPaths.contains("a/b", ""));
        expect("isWithin", GroupPaths.isWithin("a/b", "a") && GroupPaths.isWithin("a", "a") && !GroupPaths.isWithin("ab", "a") && GroupPaths.isWithin("x", ""));
        expect("reparent a subtree", GroupPaths.reparent("a/b/c", "a", "z").equals("z/b/c") && GroupPaths.reparent("a", "a", "z/y").equals("z/y")
            && GroupPaths.reparent("a/b", "a", "").equals("b") && GroupPaths.reparent("q/b", "a", "z").equals("q/b"));
        expect("remap ids for a copy", GroupPaths.remap("a/b", Map.of("a", "A", "b", "B")).equals("A/B") && GroupPaths.remap("a/b", Map.of("a", "A")).equals("A/b"));
        expect("without a group", GroupPaths.without("a/b/c", "b").equals("a/c") && GroupPaths.without("a", "a").isEmpty());
    }

    private static void nesting()
    {
        /* 0 root replay, 1 group g, 2 member of g, 3 group h in g, 4 member of g/h, 5 member of g */
        GroupTree tree = new GroupTree(List.of(
            new Node("r", false, ""),
            new Node("g", true, ""),
            new Node("m1", false, "g"),
            new Node("h", true, "g"),
            new Node("m2", false, "g/h"),
            new Node("m3", false, "g")
        ));

        expect("roots and parents", tree.parentOf(0) == -1 && tree.parentOf(1) == -1 && tree.parentOf(2) == 1 && tree.parentOf(3) == 1 && tree.parentOf(4) == 3);
        expect("depths", tree.depthOf(0) == 0 && tree.depthOf(2) == 1 && tree.depthOf(4) == 2);
        expect("full path of a group", tree.fullPath(1).equals("g") && tree.fullPath(3).equals("g/h"));
        expect("children keep the list order", tree.childrenOf(1).equals(List.of(2, 3, 5)));
        expect("descendants in tree order", tree.descendantsOf(1).equals(List.of(2, 3, 4, 5)));
        expect("member count leaves groups out", tree.memberCount(1) == 3 && tree.memberCount(3) == 1);
    }

    private static void collapsing()
    {
        GroupTree tree = new GroupTree(List.of(
            new Node("g", true, ""),
            new Node("h", true, "g"),
            new Node("m", false, "g/h"),
            new Node("n", false, "g")
        ));

        expect("everything expanded", rows(tree, (path) -> true).equals(List.of(0, 1, 2, 3)));
        expect("a collapsed group hides its content", rows(tree, (path) -> false).equals(List.of(0)));
        expect("a collapsed inner group hides only its own", rows(tree, (path) -> path.equals("g")).equals(List.of(0, 1, 3)));
    }

    private static void strays()
    {
        GroupTree orphan = new GroupTree(List.of(new Node("a", false, "gone"), new Node("b", false, "")));

        expect("a replay in a missing group is shown at the root", orphan.parentOf(0) == -1 && rows(orphan, (path) -> true).equals(List.of(0, 1)));

        GroupTree ungrouped = new GroupTree(List.of(new Node("", true, ""), new Node("x", false, "")));

        expect("a group nothing refers to has no members", ungrouped.childrenOf(0).isEmpty());

        /* g1 is in g2 and g2 is in g1: neither is a root, none may be lost */
        GroupTree loop = new GroupTree(List.of(new Node("g1", true, "g2"), new Node("g2", true, "g1"), new Node("m", false, "g1/g2")));

        expect("a loop of groups is still shown", rows(loop, (path) -> true).size() == 3 && loop.parentOf(0) == -1);

        GroupTree self = new GroupTree(List.of(new Node("g", true, "g")));

        expect("a group in itself is a root", self.parentOf(0) == -1 && rows(self, (path) -> true).equals(List.of(0)));
    }

    private static void combine()
    {
        expect("gates", GroupCombine.isGate("visible") && GroupCombine.isGate("render") && !GroupCombine.isGate("transform"));
        expect("parent transforms", GroupCombine.isParentTransform("transform") && GroupCombine.isParentTransform("transform_overlay") && !GroupCombine.isParentTransform("color"));
        expect("everything else is an override", GroupCombine.isOverride("color") && GroupCombine.isOverride("lighting") && !GroupCombine.isOverride("visible")
            && !GroupCombine.isOverride("transform") && !GroupCombine.isOverride("pose/head") && !GroupCombine.isOverride(""));
        expect("a group loops on its own length", GroupCombine.groupTime(0, 125F) == 125F && GroupCombine.groupTime(100, 125F) == 25F);
    }

    private static void trackSet()
    {
        Property visible = new Property("visible", "bool");
        Property transform = new Property("transform", "transform");
        Property color = new Property("color", "color");
        Property fire = new Property("mob_on_fire", "bool");

        expect("no forms, no tracks", GroupTrackSet.common(List.of()).isEmpty());
        expect("one form offers all its properties", GroupTrackSet.common(List.of(List.of(visible, transform, fire))).equals(List.of(visible, transform, fire)));
        expect("only what every form has, in the order of the first", GroupTrackSet.common(List.of(
            List.of(visible, transform, color, fire),
            List.of(color, transform, visible),
            List.of(transform, visible, color))).equals(List.of(visible, transform, color)));
        expect("the same name with another kind of value is not common", GroupTrackSet.common(List.of(
            List.of(visible, new Property("color", "color")),
            List.of(visible, new Property("color", "int")))).equals(List.of(visible)));
        expect("forms with nothing in common leave nothing", GroupTrackSet.common(List.of(List.of(fire), List.of(color))).isEmpty());
    }

    private static List<Integer> rows(GroupTree tree, Predicate<String> expanded)
    {
        return tree.flatten(expanded).stream().map(GroupTree.Row::index).toList();
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
