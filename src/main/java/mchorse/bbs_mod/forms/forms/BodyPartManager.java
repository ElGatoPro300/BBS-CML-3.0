package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.modifiers.model.ModifierTreeIds;
import mchorse.bbs_mod.settings.values.core.ValueList;

import java.util.UUID;

public class BodyPartManager extends ValueList<BodyPart>
{
    public BodyPartManager(String id)
    {
        super(id);
    }

    public Form getOwner()
    {
        return this.parent instanceof Form form ? form : null;
    }

    public void addBodyPart(BodyPart part)
    {
        this.ensureUid(part);

        /* A pasted or duplicated form must not reuse modifier ids already in the tree. */
        ModifierTreeIds.ensureUnique(this.getOwner(), part.getForm());

        this.preNotify();
        this.add(part);
        this.sync();
        this.postNotify();
    }

    /**
     * @return the part with the persistent id {@code uid}, or {@code null}
     */
    public BodyPart findByUid(String uid)
    {
        if (uid == null || uid.isEmpty())
        {
            return null;
        }

        for (BodyPart part : this.list)
        {
            if (uid.equals(part.getUid()))
            {
                return part;
            }
        }

        return null;
    }

    /**
     * Gives {@code part} a persistent id when it has none or when a sibling
     * already uses it (pasted or duplicated part).
     */
    private void ensureUid(BodyPart part)
    {
        String uid = part.getUid();
        BodyPart owner = this.findByUid(uid);

        if (uid.isEmpty() || (owner != null && owner != part))
        {
            part.uid.set(this.newUid());
        }
    }

    private String newUid()
    {
        String uid;

        do
        {
            uid = "p" + UUID.randomUUID().toString().substring(0, 8);
        }
        while (this.findByUid(uid) != null);

        return uid;
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        /* Data saved before persistent ids: the old id was the list position. */
        for (int i = 0; i < this.list.size(); i++)
        {
            BodyPart part = this.list.get(i);

            if (part.getUid().isEmpty())
            {
                /* Loading is not an edit: assign without notifying listeners. */
                part.uid.fromData(new StringType(String.valueOf(i)));
            }
        }
    }

    public void removeBodyPart(BodyPart part)
    {
        this.preNotify();

        if (this.list.remove(part))
        {
            this.sync();
        }

        this.postNotify();
    }

    public void moveBodyPart(BodyPart part, int index)
    {
        this.preNotify();

        if (this.list.remove(part))
        {
            this.list.add(index, part);
        }

        this.sync();
        this.postNotify();
    }

    public void update(IEntity target)
    {
        for (BodyPart part : this.list)
        {
            part.update(target);
        }
    }

    @Override
    protected BodyPart create(String id)
    {
        return new BodyPart(id);
    }
}
