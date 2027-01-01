package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * ModelBlockSolidCollisions
 *
 * Registers Model Blocks with structure/model solidHitbox and injects their
 * transformed voxel shapes into entity movement collision.
 */
public final class ModelBlockSolidCollisions
{
    public static final float CLIMB_STEP_HEIGHT = 0.9F;

    private static final Set<ModelBlockEntity> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Object ACTIVE_LOCK = new Object();

    private ModelBlockSolidCollisions()
    {}

    public static void updateRegistration(ModelBlockEntity entity)
    {
        if (entity == null || entity.isRemoved() || entity.getLevel() == null)
        {
            unregister(entity);

            return;
        }

        synchronized (ACTIVE_LOCK)
        {
            if (hasSolidFormHitbox(entity))
            {
                ACTIVE.add(entity);
            }
            else
            {
                ACTIVE.remove(entity);
            }
        }
    }

    public static void unregister(ModelBlockEntity entity)
    {
        if (entity != null)
        {
            synchronized (ACTIVE_LOCK)
            {
                ACTIVE.remove(entity);
            }
        }
    }

    private static List<ModelBlockEntity> snapshotActive()
    {
        synchronized (ACTIVE_LOCK)
        {
            if (ACTIVE.isEmpty())
            {
                return List.of();
            }

            return new ArrayList<>(ACTIVE);
        }
    }

    public static boolean hasSolidFormHitbox(ModelBlockEntity entity)
    {
        if (entity == null)
        {
            return false;
        }

        Form form = entity.getProperties().getForm();

        if (form instanceof StructureForm structure)
        {
            return structure.solidHitbox.get();
        }

        return false;
    }

    /** Whether the baked solid voxels of the structure are ready, so the block can leave the collision to them. */
    public static boolean hasSolidCollisionGeometry(ModelBlockEntity entity)
    {
        if (entity == null || !(entity.getProperties().getForm() instanceof StructureForm structure) || !structure.solidHitbox.get())
        {
            return false;
        }

        StructureCollisionData data = StructureCollisionData.get(structure.structure.get());

        return data != null && !data.localBoxes.isEmpty();
    }

    public static void appendShapes(Entity entity, AABB swept, Level world, List<VoxelShape> collisions)
    {
        if (entity == null || world == null || collisions == null)
        {
            return;
        }

        List<ModelBlockEntity> active = snapshotActive();

        if (active.isEmpty())
        {
            return;
        }

        AABB query = swept.inflate(0.25D);

        for (ModelBlockEntity model : active)
        {
            if (model.isRemoved() || model.getLevel() != world)
            {
                continue;
            }

            Form form = model.getProperties().getForm();

            if (form instanceof StructureForm structure && structure.solidHitbox.get())
            {
                appendStructureShapes(model, structure, query, collisions);
            }
        }
    }

    private static void appendStructureShapes(ModelBlockEntity entity, StructureForm structure, AABB query, List<VoxelShape> collisions)
    {
        StructureCollisionData data = StructureCollisionData.get(structure.structure.get());

        if (data == null || data.localBoxes.isEmpty())
        {
            return;
        }

        BlockGridLayout copies = BlockGridLayout.from(structure);
        Matrix4f matrix = buildStructureWorldMatrix(entity, structure);
        AABB worldBounds = transformBox(data.getBounds(copies), matrix);

        if (!worldBounds.intersects(query))
        {
            return;
        }

        Matrix4f inverse = new Matrix4f(matrix).invert();
        AABB localQuery = transformBox(query, inverse).inflate(0.05D);

        data.forEachOverlapping(localQuery, copies, (local) ->
        {
            AABB worldBox = transformBox(local, matrix);

            if (worldBox.intersects(query) && worldBox.getSize() > 1.0E-4D)
            {
                collisions.add(Shapes.create(worldBox));
            }
        });
    }

    private static Matrix4f buildStructureWorldMatrix(ModelBlockEntity entity, StructureForm structure)
    {
        BlockPos pos = entity.getBlockPos();
        ModelProperties properties = entity.getProperties();
        Transform modelTransform = properties.getTransform().copy();
        Transform formTransform = structure.transform.get();

        Matrix4f matrix = new Matrix4f()
            .translation(pos.getX() + 0.5F, pos.getY(), pos.getZ() + 0.5F);
        Matrix4f modelMat = new Matrix4f();
        Matrix4f formMat = new Matrix4f();

        modelTransform.setupMatrix(modelMat);
        formTransform.setupMatrix(formMat);
        matrix.mul(modelMat);
        matrix.mul(formMat);

        return matrix;
    }

    private static AABB transformBox(AABB box, Matrix4f matrix)
    {
        Vector4f c000 = new Vector4f((float) box.minX, (float) box.minY, (float) box.minZ, 1F).mul(matrix);
        Vector4f c001 = new Vector4f((float) box.minX, (float) box.minY, (float) box.maxZ, 1F).mul(matrix);
        Vector4f c010 = new Vector4f((float) box.minX, (float) box.maxY, (float) box.minZ, 1F).mul(matrix);
        Vector4f c011 = new Vector4f((float) box.minX, (float) box.maxY, (float) box.maxZ, 1F).mul(matrix);
        Vector4f c100 = new Vector4f((float) box.maxX, (float) box.minY, (float) box.minZ, 1F).mul(matrix);
        Vector4f c101 = new Vector4f((float) box.maxX, (float) box.minY, (float) box.maxZ, 1F).mul(matrix);
        Vector4f c110 = new Vector4f((float) box.maxX, (float) box.maxY, (float) box.minZ, 1F).mul(matrix);
        Vector4f c111 = new Vector4f((float) box.maxX, (float) box.maxY, (float) box.maxZ, 1F).mul(matrix);

        double minX = min8(c000.x, c001.x, c010.x, c011.x, c100.x, c101.x, c110.x, c111.x);
        double minY = min8(c000.y, c001.y, c010.y, c011.y, c100.y, c101.y, c110.y, c111.y);
        double minZ = min8(c000.z, c001.z, c010.z, c011.z, c100.z, c101.z, c110.z, c111.z);
        double maxX = max8(c000.x, c001.x, c010.x, c011.x, c100.x, c101.x, c110.x, c111.x);
        double maxY = max8(c000.y, c001.y, c010.y, c011.y, c100.y, c101.y, c110.y, c111.y);
        double maxZ = max8(c000.z, c001.z, c010.z, c011.z, c100.z, c101.z, c110.z, c111.z);

        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static double min8(float a, float b, float c, float d, float e, float f, float g, float h)
    {
        return Math.min(a, Math.min(b, Math.min(c, Math.min(d, Math.min(e, Math.min(f, Math.min(g, h)))))));
    }

    private static double max8(float a, float b, float c, float d, float e, float f, float g, float h)
    {
        return Math.max(a, Math.max(b, Math.max(c, Math.max(d, Math.max(e, Math.max(f, Math.max(g, h)))))));
    }

    public static List<VoxelShape> wrapMutable(List<VoxelShape> collisions)
    {
        if (collisions instanceof ArrayList)
        {
            return collisions;
        }

        return new ArrayList<>(collisions);
    }

    public static AABB sweptBox(Entity entity, Vec3 movement)
    {
        return entity.getBoundingBox().expandTowards(movement);
    }

    public static float boostStepHeight(Entity entity, float stepHeight)
    {
        if (entity == null || entity.level() == null)
        {
            return stepHeight;
        }

        if (stepHeight >= CLIMB_STEP_HEIGHT - 1.0E-3F)
        {
            return stepHeight;
        }

        List<ModelBlockEntity> active = snapshotActive();

        if (active.isEmpty())
        {
            return stepHeight;
        }

        AABB feet = entity.getBoundingBox();
        AABB probe = feet.inflate(0.4D, 0D, 0.4D).expandTowards(0D, CLIMB_STEP_HEIGHT + 0.05D, 0D);
        Level world = entity.level();

        for (ModelBlockEntity model : active)
        {
            if (model.isRemoved() || model.getLevel() != world)
            {
                continue;
            }

            Form form = model.getProperties().getForm();

            if (form instanceof StructureForm structure && structure.solidHitbox.get())
            {
                if (hasClimbableBox(model, structure, feet, probe))
                {
                    return CLIMB_STEP_HEIGHT;
                }
            }
        }

        return stepHeight;
    }

    private static boolean hasClimbableBox(ModelBlockEntity entity, StructureForm structure, AABB feet, AABB probe)
    {
        StructureCollisionData data = StructureCollisionData.get(structure.structure.get());

        if (data == null || data.localBoxes.isEmpty())
        {
            return false;
        }

        BlockGridLayout copies = BlockGridLayout.from(structure);
        Matrix4f matrix = buildStructureWorldMatrix(entity, structure);
        AABB worldBounds = transformBox(data.getBounds(copies), matrix);

        if (!worldBounds.intersects(probe))
        {
            return false;
        }

        Matrix4f inverse = new Matrix4f(matrix).invert();
        AABB localQuery = transformBox(probe, inverse).inflate(0.05D);
        boolean[] found = new boolean[1];

        data.forEachOverlapping(localQuery, copies, (local) ->
        {
            if (found[0])
            {
                return;
            }

            if (isClimbableWorldBox(transformBox(local, matrix), feet, probe))
            {
                found[0] = true;
            }
        });

        return found[0];
    }

    private static boolean isClimbableWorldBox(AABB worldBox, AABB feet, AABB probe)
    {
        double ledge = worldBox.maxY - feet.minY;

        if (ledge <= 1.0E-3D || ledge > CLIMB_STEP_HEIGHT + 0.05D)
        {
            return false;
        }

        if (worldBox.maxY <= feet.minY + 1.0E-3D)
        {
            return false;
        }

        return worldBox.intersects(probe);
    }
}
