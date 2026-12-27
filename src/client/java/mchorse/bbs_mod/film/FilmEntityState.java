package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Lerps;

/** The place and the angles of an entity, to put them back after it was moved through the past (the copies of a Trail, the motion of a form). */
record FilmEntityState(
    double x, double y, double z, double prevX, double prevY, double prevZ,
    float yaw, float pitch, float headYaw, float bodyYaw,
    float prevYaw, float prevPitch, float prevHeadYaw, float prevBodyYaw
)
{
    static FilmEntityState capture(IEntity entity)
    {
        return new FilmEntityState(
            entity.getX(), entity.getY(), entity.getZ(), entity.getPrevX(), entity.getPrevY(), entity.getPrevZ(),
            entity.getYaw(), entity.getPitch(), entity.getHeadYaw(), entity.getBodyYaw(),
            entity.getPrevYaw(), entity.getPrevPitch(), entity.getPrevHeadYaw(), entity.getPrevBodyYaw()
        );
    }

    /**
     * Puts the entity where the form is drawn: the interpolation between the previous tick and the current one, like the original
     * (the current tick alone would put a copy that follows the form up to one tick ahead of it).
     *
     * @param transition the partial tick the original is drawn at
     */
    void follow(IEntity entity, boolean rotation, float transition)
    {
        double x = Lerps.lerp(this.prevX, this.x, transition);
        double y = Lerps.lerp(this.prevY, this.y, transition);
        double z = Lerps.lerp(this.prevZ, this.z, transition);

        entity.setPosition(x, y, z);
        entity.setPrevX(x);
        entity.setPrevY(y);
        entity.setPrevZ(z);

        if (rotation)
        {
            float yaw = Lerps.lerp(this.prevYaw, this.yaw, transition);
            float pitch = Lerps.lerp(this.prevPitch, this.pitch, transition);
            float headYaw = Lerps.lerp(this.prevHeadYaw, this.headYaw, transition);
            float bodyYaw = Lerps.lerp(this.prevBodyYaw, this.bodyYaw, transition);

            entity.setYaw(yaw);
            entity.setPitch(pitch);
            entity.setHeadYaw(headYaw);
            entity.setBodyYaw(bodyYaw);
            entity.setPrevYaw(yaw);
            entity.setPrevPitch(pitch);
            entity.setPrevHeadYaw(headYaw);
            entity.setPrevBodyYaw(bodyYaw);
        }
    }

    void restore(IEntity entity)
    {
        entity.setPosition(this.x, this.y, this.z);
        entity.setPrevX(this.prevX);
        entity.setPrevY(this.prevY);
        entity.setPrevZ(this.prevZ);
        entity.setYaw(this.yaw);
        entity.setPitch(this.pitch);
        entity.setHeadYaw(this.headYaw);
        entity.setBodyYaw(this.bodyYaw);
        entity.setPrevYaw(this.prevYaw);
        entity.setPrevPitch(this.prevPitch);
        entity.setPrevHeadYaw(this.prevHeadYaw);
        entity.setPrevBodyYaw(this.prevBodyYaw);
    }
}
