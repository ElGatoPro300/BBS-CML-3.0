package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidHeightField;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidImpact;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.List;

/** Swept live body/stack/item contact, including when a film's timeline is paused. */
public final class FluidWorldSampler
{
    private FluidWorldSampler()
    {}

    public static void sample(
        IEntity self,
        Matrix4f surface,
        Matrix4f previousSurface,
        FluidParameters parameters,
        float sensitivity,
        FluidRuntime runtime
    )
    {
        if (self.getWorld() == null || Math.abs(surface.determinant()) < 0.000001F
            || Math.abs(previousSurface.determinant()) < 0.000001F)
        {
            return;
        }

        Matrix4f inverse = new Matrix4f(surface).invert();
        Matrix4f previousInverse = new Matrix4f(previousSurface).invert();
        AABB localArea = new AABB(
            -parameters.width() * 0.5D,
            -8D,
            -parameters.depth() * 0.5D,
            parameters.width() * 0.5D,
            8D,
            parameters.depth() * 0.5D
        );
        AABB area = transform(localArea, surface).inflate(2D, 4D, 2D);
        Entity excluded = self instanceof MCEntity mc ? mc.getMcEntity() : null;
        List<Entity> entities = self.getWorld().getEntities(
            excluded,
            area,
            (entity) -> entity.isAlive() && !entity.isSpectator()
        );
        Vector3f center = surface.getTranslation(new Vector3f());
        FluidHeightField field = runtime.live(parameters);

        entities.sort(Comparator.comparingDouble((entity) -> entity.distanceToSqr(center.x, center.y, center.z)));

        for (int i = 0; i < Math.min(32, entities.size()); i++)
        {
            Entity entity = entities.get(i);
            AABB current = transform(entity.getBoundingBox(), inverse);
            AABB previous = transform(
                entity.getBoundingBox().move(
                    entity.xOld - entity.getX(),
                    entity.yOld - entity.getY(),
                    entity.zOld - entity.getZ()
                ),
                previousInverse
            );
            float x = (float) current.getCenter().x;
            float z = (float) current.getCenter().z;
            float waterHeight = runtime.height(parameters, x, z);
            FluidImpact contact = FluidImpact.intersect(
                (float) previous.getCenter().x,
                (float) previous.getCenter().y,
                (float) previous.getCenter().z,
                x,
                (float) current.getCenter().y,
                z,
                (float) Math.max((current.maxX - current.minX), (previous.maxX - previous.minX)) * 0.5F,
                (float) Math.max((current.maxY - current.minY), (previous.maxY - previous.minY)) * 0.5F,
                (float) Math.max((current.maxZ - current.minZ), (previous.maxZ - previous.minZ)) * 0.5F,
                waterHeight,
                parameters,
                sensitivity
            );

            if (contact != null)
            {
                field.impulse(
                    contact.x() / parameters.width() + 0.5F,
                    contact.z() / parameters.depth() + 0.5F,
                    contact.radius() / parameters.width(),
                    contact.radius() / parameters.depth(),
                    contact.strength()
                );
            }
        }
    }

    private static AABB transform(AABB box, Matrix4f matrix)
    {
        Vector3f point = new Vector3f();
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (int corner = 0; corner < 8; corner++)
        {
            matrix.transformPosition(
                (float) ((corner & 1) == 0 ? box.minX : box.maxX),
                (float) ((corner & 2) == 0 ? box.minY : box.maxY),
                (float) ((corner & 4) == 0 ? box.minZ : box.maxZ),
                point
            );
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            minZ = Math.min(minZ, point.z);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
            maxZ = Math.max(maxZ, point.z);
        }

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
