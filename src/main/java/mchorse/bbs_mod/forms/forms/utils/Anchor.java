package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.MatrixData;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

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

    /**
     * Where a form fixed in the world stands, as the offset loses its place far from the origin. The offset has it too, for the
     * films saved before and for the versions that only read that.
     */
    public final Vector3d position = new Vector3d();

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

    /** Fixes the anchor in the world, with the rotation and scale of the matrix. */
    public void fix(Matrix4f basis, Vector3d position)
    {
        this.replay = NO_ATTACHMENT;
        this.attachment = "";
        this.world = true;
        this.offset.set(basis).setTranslation((float) position.x, (float) position.y, (float) position.z);
        this.position.set(position);
    }

    public Anchor copy()
    {
        Anchor copy = new Anchor(this.replay, this.attachment, this.translate, this.scale);
        copy.offset.set(this.offset);
        copy.position.set(this.position);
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
                && this.position.equals(anchor.position)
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
        this.position.zero();
        if (this.world)
        {
            Vector3d position = MatrixData.positionFromData(data.getList("position"));
            this.replay = NO_ATTACHMENT;
            this.attachment = "";
            this.position.set(position == null ? new Vector3d(this.offset.getTranslation(new Vector3f())) : position);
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
            data.put("position", MatrixData.positionToData(this.position));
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
