package mchorse.bbs_mod.models.editor;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;

/** Native hierarchy moves; explicit editor order survives unordered JSON maps and history copies. */
public final class ModelGeometryHierarchy
{
    private static final String ORDER = "editor_order";

    public record Selection(String bone, int cube)
    {}

    private ModelGeometryHierarchy()
    {}

    public static List<String> order(MapType root)
    {
        MapType model = root.getMap("model");
        MapType groups = model.getMap("groups");
        List<String> result = new ArrayList<>();
        for (BaseType value : model.getList(ORDER))
        {
            if (value.isString() && groups.has(value.asString()) && !result.contains(value.asString()))
            {
                result.add(value.asString());
            }
        }
        for (String name : groups.keys())
        {
            if (!result.contains(name))
            {
                result.add(name);
            }
        }
        return result;
    }

    public static void renamed(MapType root, String from, String to)
    {
        if (root.getMap("model").has(ORDER))
        {
            List<String> order = order(root);
            order.replaceAll(name -> name.equals(from) ? to : name);
            writeOrder(root, order);
        }
    }

    private static void writeOrder(MapType root, List<String> order)
    {
        ListType values = new ListType();
        order.forEach(values::addString);
        root.getMap("model").put(ORDER, values);
    }

    public static Selection move(MapType root, String bone, int cube, String target, int targetCube, int edge)
    {
        MapType groups = root.getMap("model").getMap("groups");
        if (!groups.has(bone) || !target.isEmpty() && !groups.has(target) || edge < -1 || edge > 1)
        {
            throw new IllegalArgumentException("Invalid hierarchy move");
        }
        if (cube >= 0)
        {
            return moveCube(groups, bone, cube, target, targetCube, edge);
        }
        if (targetCube >= 0 || bone.equals(target))
        {
            throw new IllegalArgumentException("Invalid bone target");
        }
        String parent = target.isEmpty() ? "" : edge == 0 ? target : groups.getMap(target).getString("parent");
        for (String ancestor = parent; !ancestor.isEmpty(); ancestor = groups.getMap(ancestor).getString("parent"))
        {
            if (bone.equals(ancestor))
            {
                throw new IllegalArgumentException("A bone cannot contain itself");
            }
        }
        List<String> order = order(root);
        order.remove(bone);
        int index = edge == 0 || target.isEmpty() ? order.size() : order.indexOf(target) + (edge > 0 ? 1 : 0);
        order.add(index, bone);
        if (parent.isEmpty())
        {
            groups.getMap(bone).remove("parent");
        }
        else
        {
            groups.getMap(bone).putString("parent", parent);
        }
        writeOrder(root, order);
        return new Selection(bone, -1);
    }

    private static Selection moveCube(MapType groups, String bone, int cube, String target, int targetCube, int edge)
    {
        ListType source = groups.getMap(bone).getList("cubes");
        if (target.isEmpty() || cube >= source.size())
        {
            throw new IllegalArgumentException("A cube requires a parent bone");
        }
        ListType destination = groups.getMap(target).getList("cubes");
        int index = targetCube < 0 ? destination.size() : targetCube + (edge >= 0 ? 1 : 0);
        if (targetCube >= destination.size() || index > destination.size())
        {
            throw new IllegalArgumentException("Invalid cube insertion");
        }
        BaseType value = source.get(cube);
        source.remove(cube);
        if (bone.equals(target) && cube < index)
        {
            index--;
        }
        destination.add(index, value);
        groups.getMap(target).put("cubes", destination);
        return new Selection(target, index);
    }
}
