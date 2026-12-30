package mchorse.bbs_mod.cubic.animation.controller;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** What each held item tells the controller of who holds it, and how it sits in the hand from each view. */
public final class ControllerHeldItems
{
    private static final float RADIANS = (float) (Math.PI / 180D);
    /** The middle of a flat item of the game from the bone that holds it, in blocks. */
    private static final Vector3f GAME_ITEM = new Vector3f(0F, -1F / 16F, -5F / 16F);

    /** Nine channels: the position in pixels, the rotation in degrees and the scale. */
    private record Placement(List<ControllerScript> channels)
    {
        private Matrix4f matrix(ControllerContext context)
        {
            float[] values = new float[9];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = (float) this.channels.get(i).number(context);
            }

            return new Matrix4f()
                .translate(-values[0] / 16F, values[1] / 16F, values[2] / 16F)
                .rotateZYX(values[5] * RADIANS, -values[4] * RADIANS, -values[3] * RADIANS)
                .scale(values[6], values[7], values[8]);
        }
    }

    /** The place of an item in each view, the middle of its geometry in pixels, and whether both views need it. */
    private record Pose(Placement first, Placement third, Vector3f center, boolean always)
    {}

    private record Item(int setup, int pose, boolean hangs)
    {}

    private final List<ControllerScript> setups = new ArrayList<>();
    private final List<Pose> poses = new ArrayList<>();
    private final Map<String, Item> items = new HashMap<>();
    private final String fallbackItem;
    private final String fallbackBlock;

    public ControllerHeldItems(MapType data, Function<BaseType, ControllerScript> compiler)
    {
        for (BaseType setup : data.getList("setups"))
        {
            this.setups.add(compiler.apply(setup));
        }

        for (BaseType pose : data.getList("poses"))
        {
            MapType map = pose.asMap();
            ListType center = map.getList("center");

            this.poses.add(new Pose(
                placement(map.getList("first"), compiler), placement(map.getList("third"), compiler),
                center.size() == 3 ? new Vector3f(-center.getFloat(0), center.getFloat(1), center.getFloat(2)).div(16F) : null, map.getBool("always")
            ));
        }

        MapType items = data.getMap("items");

        for (String key : items.keys())
        {
            MapType item = items.getMap(key);

            this.items.put(key, new Item(item.getInt("setup", -1), item.getInt("pose", -1), item.getBool("hangs")));
        }

        this.fallbackItem = data.getString("fallback_item");
        this.fallbackBlock = data.getString("fallback_block");
    }

    private static Placement placement(ListType channels, Function<BaseType, ControllerScript> compiler)
    {
        List<ControllerScript> scripts = new ArrayList<>();

        for (BaseType channel : channels)
        {
            scripts.add(compiler.apply(channel));
        }

        if (scripts.size() != 9)
        {
            throw new IllegalArgumentException("A held item needs nine channels, not " + scripts.size());
        }

        return new Placement(List.copyOf(scripts));
    }

    /** Lets an item that is held set the variables of who holds it, as it does before every update. */
    public void setup(ControllerContext context, String item, boolean block, String slot)
    {
        Item entry = this.find(item, block);

        if (entry == null || entry.setup() < 0)
        {
            return;
        }

        context.set("c.item_slot", slot);
        this.setups.get(entry.setup()).evaluate(context);
        context.set("c.item_slot", 0D);
    }

    /**
     * What takes an item from where the game holds it in the third person to its place, in blocks; for a block (see {@link #stands})
     * from the bone that holds it instead, to stand on its base.
     */
    public Matrix4f place(ControllerContext context, String item, boolean block, String slot, boolean firstPerson, float partial)
    {
        Item entry = this.find(item, block);

        if (entry == null || entry.pose() < 0 || !firstPerson && !this.poses.get(entry.pose()).always())
        {
            return new Matrix4f();
        }

        try (ControllerContext.Scope scope = context.render(partial))
        {
            context.set("c.item_slot", slot);

            Pose pose = this.poses.get(entry.pose());
            Matrix4f change = pose.first().matrix(context);

            if (block)
            {
                change.translate(0F, 0.5F, 0F);
            }
            else
            {
                Matrix4f back = pose.third().matrix(context).invert();

                if (pose.center() != null)
                {
                    /* The mesh of the game has its middle elsewhere: it is brought to the one of the pack */
                    Vector3f middle = back.transformPosition(new Vector3f(GAME_ITEM));

                    change.translate(new Vector3f(pose.center()).sub(middle));
                }

                change.mul(back);
            }

            return change.isFinite() ? change : new Matrix4f();
        }
    }

    /** Whether the first person puts a block in its place from the bone that holds it. */
    public boolean stands(String item)
    {
        Item entry = this.find(item, true);

        return entry != null && entry.pose() >= 0;
    }

    /** Whether an item hangs upright under a raised hand. */
    public boolean hangs(String item)
    {
        Item entry = this.items.get(item);

        return entry != null && entry.hangs();
    }

    private Item find(String item, boolean block)
    {
        Item entry = this.items.get(item);

        return entry == null ? this.items.get(block ? this.fallbackBlock : this.fallbackItem) : entry;
    }
}
