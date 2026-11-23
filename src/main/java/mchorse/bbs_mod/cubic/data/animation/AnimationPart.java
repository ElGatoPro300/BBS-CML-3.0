package mchorse.bbs_mod.cubic.data.animation;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

public class AnimationPart implements IMapSerializable
{
    public final KeyframeChannel<MolangExpression> x = new KeyframeChannel<>("x", null);
    public final KeyframeChannel<MolangExpression> y = new KeyframeChannel<>("y", null);
    public final KeyframeChannel<MolangExpression> z = new KeyframeChannel<>("z", null);

    public final KeyframeChannel<MolangExpression> sx = new KeyframeChannel<>("sx", null);
    public final KeyframeChannel<MolangExpression> sy = new KeyframeChannel<>("sy", null);
    public final KeyframeChannel<MolangExpression> sz = new KeyframeChannel<>("sz", null);

    public final KeyframeChannel<MolangExpression> rx = new KeyframeChannel<>("rx", null);
    public final KeyframeChannel<MolangExpression> ry = new KeyframeChannel<>("ry", null);
    public final KeyframeChannel<MolangExpression> rz = new KeyframeChannel<>("rz", null);

    public final List<KeyframeChannel<MolangExpression>> channels = List.of(this.x, this.y, this.z, this.sx, this.sy, this.sz, this.rx, this.ry, this.rz);

    private MolangParser parser;
    public boolean entityRotation;

    public AnimationPart(MolangParser parser)
    {
        this.parser = parser;
    }

    @Override
    public void fromData(MapType data)
    {
        this.entityRotation = data.getMap("relative_to").getString("rotation").equals("entity");
        if (data.has("translate")) parseChannel(this.x, this.y, this.z, data.get("translate"), MolangParser.ZERO);
        if (data.has("scale")) parseChannel(this.sx, this.sy, this.sz, data.get("scale"), MolangParser.ONE);
        if (data.has("rotate")) parseChannel(this.rx, this.ry, this.rz, data.get("rotate"), MolangParser.ZERO);
        for (KeyframeChannel<MolangExpression> channel : this.channels)
        {
            if (channel.isEmpty() && data.has(channel.getId())) this.parseLegacyAxis(channel, data.get(channel.getId()));
        }
    }

    private void parseLegacyAxis(KeyframeChannel<MolangExpression> channel, BaseType data)
    {
        ListType keys = data.isMap() ? data.asMap().getList("keyframes") : data.isList() ? data.asList() : new ListType();
        for (BaseType element : keys)
        {
            if (!element.isMap()) continue;
            MapType key = element.asMap();
            MolangExpression fallback = channel.getId().startsWith("s") ? MolangParser.ONE : MolangParser.ZERO;
            MolangExpression expression = key.has("value") ? this.parseValue(this.parser, key.get("value"), fallback) : fallback;
            int index = channel.insert(key.getFloat("tick"), expression);
            Keyframe<MolangExpression> frame = channel.get(index);
            if (key.has("interp")) frame.getInterpolation().fromData(key.get("interp"));
            if (key.has("curves")) frame.curves.fromData(key.get("curves"));
            frame.setDuration(key.getFloat("duration"));
            if (key.has("lx")) frame.lx = key.getFloat("lx");
            if (key.has("ly")) frame.ly = key.getFloat("ly");
            if (key.has("rx")) frame.rx = key.getFloat("rx");
            if (key.has("ry")) frame.ry = key.getFloat("ry");
        }
        channel.sort();
    }

    private void parseChannel(KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z, BaseType data, MolangExpression defaultValue)
    {
        if (BaseType.isList(data))
        {
            for (BaseType keyframe : (ListType) data)
            {
                this.parseAnimationVector(x, y, z, keyframe, defaultValue);
            }
        }

        x.sort();
        y.sort();
        z.sort();
    }

    private void parseAnimationVector(KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z, BaseType data, MolangExpression defaultValue)
    {
        ListType values = (ListType) data;

        if (values.size() >= 5)
        {
            double time = values.getDouble(0) * 20F;
            IInterp interp = AnimationInterpolation.byName(values.getString(1));

            int xIndex = x.insert((float) time, this.parseValue(this.parser, values.get(2), defaultValue));
            int yIndex = y.insert((float) time, this.parseValue(this.parser, values.get(3), defaultValue));
            int zIndex = z.insert((float) time, this.parseValue(this.parser, values.get(4), defaultValue));

            x.get(xIndex).getInterpolation().setInterp(interp);
            y.get(yIndex).getInterpolation().setInterp(interp);
            z.get(zIndex).getInterpolation().setInterp(interp);
        }
    }

    private MolangExpression parseValue(MolangParser parser, BaseType element, MolangExpression defaultValue)
    {
        if (element.isNumeric())
        {
            return new MolangValue(parser, new Constant(element.asNumeric().doubleValue()));
        }

        try
        {
            return parser.parseExpression(((StringType) element).value);
        }
        catch (Exception ignored)
        {}

        return defaultValue;
    }

    @Override
    public void toData(MapType data)
    {
        if (this.entityRotation)
        {
            MapType relative = new MapType();
            relative.putString("rotation", "entity");
            data.put("relative_to", relative);
        }
        data.put("translate", new ListType());
        data.put("scale", new ListType());
        data.put("rotate", new ListType());
        for (KeyframeChannel<MolangExpression> channel : this.channels)
        {
            if (!channel.isEmpty()) data.put(channel.getId(), this.serializeAxis(channel));
        }
    }

    private MapType serializeAxis(KeyframeChannel<MolangExpression> channel)
    {
        MapType data = new MapType();
        ListType keyframes = new ListType();
        for (Keyframe<MolangExpression> frame : channel.getKeyframes())
        {
            MapType key = new MapType();
            key.putFloat("tick", frame.getTick());
            key.put("value", frame.getValue().toData());
            if (!frame.curves.isEmpty()) key.put("curves", frame.curves.toData());
            if (frame.getDuration() != 0F) key.putFloat("duration", frame.getDuration());
            if (!frame.getInterpolation().getInterp().equals(Interpolations.LINEAR)) key.put("interp", frame.getInterpolation().toData());
            if (frame.lx != 5F) key.putFloat("lx", frame.lx);
            if (frame.ly != 0F) key.putFloat("ly", frame.ly);
            if (frame.rx != 5F) key.putFloat("rx", frame.rx);
            if (frame.ry != 0F) key.putFloat("ry", frame.ry);
            keyframes.add(key);
        }
        data.put("keyframes", keyframes);
        return data;
    }
}
