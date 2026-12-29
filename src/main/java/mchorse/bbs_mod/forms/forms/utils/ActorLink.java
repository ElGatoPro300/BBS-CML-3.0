package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Vector3f;

/** What an actor takes from another one: from which actor and bone, how much of it, in which axes and with what difference. */
public final class ActorLink implements IMapSerializable
{
    public static final int NO_ACTOR = -1;

    public int actor = NO_ACTOR;
    public String attachment = "";
    /** From 0, nothing, to 1, all of it. */
    public float amount = 1F;
    public boolean x = true;
    public boolean y = true;
    public boolean z = true;
    /** Blocks for the place, degrees for what turns, and what is added to the size. */
    public final Vector3f offset = new Vector3f();

    /* Interpolation data */
    public ActorLink previous;
    public float blend;

    /** Whether it can do something. */
    public boolean isActive()
    {
        return this.isUsed() || (this.previous != null && this.previous.isUsed());
    }

    private boolean isUsed()
    {
        return this.actor != NO_ACTOR && this.amount > 0F && (this.x || this.y || this.z);
    }

    public ActorLink copy()
    {
        ActorLink copy = new ActorLink();

        copy.actor = this.actor;
        copy.attachment = this.attachment;
        copy.amount = this.amount;
        copy.x = this.x;
        copy.y = this.y;
        copy.z = this.z;
        copy.offset.set(this.offset);

        return copy;
    }

    @Override
    public boolean equals(Object object)
    {
        return object instanceof ActorLink link
            && this.actor == link.actor
            && this.attachment.equals(link.attachment)
            && this.amount == link.amount
            && this.x == link.x
            && this.y == link.y
            && this.z == link.z
            && this.offset.equals(link.offset);
    }

    @Override
    public int hashCode()
    {
        return this.actor * 31 + this.attachment.hashCode();
    }

    @Override
    public void fromData(MapType data)
    {
        this.actor = data.getInt("actor", NO_ACTOR);
        this.attachment = data.getString("attachment");
        this.amount = data.getFloat("amount", 1F);
        this.x = data.getBool("x", true);
        this.y = data.getBool("y", true);
        this.z = data.getBool("z", true);
        this.offset.set(data.getFloat("offset_x"), data.getFloat("offset_y"), data.getFloat("offset_z"));
        this.previous = null;
        this.blend = 0F;
    }

    @Override
    public void toData(MapType data)
    {
        data.putInt("actor", this.actor);
        data.putString("attachment", this.attachment);
        data.putFloat("amount", this.amount);
        data.putBool("x", this.x);
        data.putBool("y", this.y);
        data.putBool("z", this.z);
        data.putFloat("offset_x", this.offset.x);
        data.putFloat("offset_y", this.offset.y);
        data.putFloat("offset_z", this.offset.z);
    }
}
