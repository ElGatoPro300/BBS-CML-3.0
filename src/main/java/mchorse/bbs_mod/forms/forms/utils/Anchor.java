package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.MatrixData;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Matrix4f;

public class Anchor implements IMapSerializable
{
    public static final int NO_ATTACHMENT = -1;

    public int replay = NO_ATTACHMENT;
    public String attachment = "";
    public boolean translate = false;
    public boolean scale = false;
    public boolean world = false;
    public boolean instant = false;

    public final Matrix4f offset = new Matrix4f();

    /* Interpolation data */
    public Anchor previous;
    public float x;

    public Anchor()
    {}

    public Anchor(int replay, String attachment, boolean translate, boolean scale)
    {
        this.replay = replay;
        this.attachment = attachment;
        this.translate = translate;
        this.scale = scale;
    }

    public boolean isFadeIn()
    {
        return this.previous != null && this.replay != Anchor.NO_ATTACHMENT && this.previous.replay == Anchor.NO_ATTACHMENT;
    }

    public boolean isFadeOut()
    {
        return this.previous != null && this.replay == Anchor.NO_ATTACHMENT && this.previous.replay != Anchor.NO_ATTACHMENT;
    }

    public Anchor copy()
    {
        Anchor copy = new Anchor(this.replay, this.attachment, this.translate, this.scale);
        copy.offset.set(this.offset);
        copy.world = this.world;
        copy.instant = this.instant;
        return copy;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (super.equals(obj))
        {
            return true;
        }

        if (obj instanceof Anchor anchor)
        {
            return this.replay == anchor.replay
                && this.attachment.equals(anchor.attachment)
                && this.translate == anchor.translate
                && this.scale == anchor.scale
                && this.offset.equals(anchor.offset)
                && this.world == anchor.world
                && this.instant == anchor.instant;
        }

        return false;
    }

    @Override
    public void fromData(MapType data)
    {
        this.replay = data.getInt("actor", NO_ATTACHMENT);
        this.attachment = data.getString("attachment");
        this.translate = data.getBool("translate", false);
        this.scale = data.getBool("scale", false);
        this.offset.set(MatrixData.fromData(data.getList("offset")));
        this.world = data.getBool("world", false);
        this.instant = data.getBool("instant", false);
        if (this.world)
        {
            this.replay = NO_ATTACHMENT;
            this.attachment = "";
        }
        this.previous = null;
        this.x = 0F;
    }

    @Override
    public void toData(MapType data)
    {
        data.putInt("actor", this.replay);
        data.putString("attachment", this.attachment);
        data.putBool("translate", this.translate);
        data.putBool("scale", this.scale);
        if (this.world)
        {
            data.putBool("world", true);
        }
        if (this.instant)
        {
            data.putBool("instant", true);
        }
        if (!this.offset.equals(new Matrix4f()))
        {
            data.put("offset", MatrixData.toData(this.offset));
        }
    }
}
