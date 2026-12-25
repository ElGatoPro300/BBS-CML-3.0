package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryGrain;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * The limbs of a model that are not drawn as they are at rest: bent by their joint, and then as the geometry modifiers leave them. The model is shared by
 * every form that uses it, so a limb keeps its last shapes. A shape is found by what made it and not by who asks: all the passes of a frame share one, and a
 * draw that waited in a queue finds its own, or makes it again.
 */
public final class LimbMeshes
{
    private static final int MAX_SHAPES = 8;

    private final BentLimbCache bends = new BentLimbCache();
    private final UnaryOperator<String> names;
    private final Map<ModelGroup, Limb> limbs = new HashMap<>();
    /** {@link #getGrain}, or 0 when nobody asked for it. */
    private float grain;

    /** What is kept of a limb, always from the one used last to the one used longest ago. */
    private static final class Limb
    {
        private final List<Rest> rests = new ArrayList<>();
        private final List<DeformedLimb> shapes = new ArrayList<>();
        /** The last faces of the limb while it was bent, as the next angle has the same ones somewhere else. */
        private GeometryMesh bent;
        /** The limb with no shape keys. */
        private LimbTriangles own;

        private GeometryMesh rest(ModelGroup group, String name, ShapeKeys keys)
        {
            for (int i = 0; i < this.rests.size(); i++)
            {
                Rest rest = this.rests.get(i);

                if (keys == null ? rest.keys == null : keys.equals(rest.keys))
                {
                    this.rests.add(0, this.rests.remove(i));

                    return rest.faces;
                }
            }

            if (this.own == null)
            {
                this.own = LimbTriangles.of(group, group.owner, null);
            }

            LimbTriangles keyed = keys == null ? this.own : LimbTriangles.of(group, group.owner, keys);
            GeometryMesh faces = this.rests.isEmpty() ? null : this.rests.get(0).faces.reshape(keyed.positions(), keyed.normals(), keyed.uvs(), this.own.positions());

            if (faces == null)
            {
                faces = GeometryMesh.ofTriangles(name, keyed.positions(), keyed.normals(), keyed.uvs(), keyed.pieces(), this.own.positions(), group.owner.textureWidth, group.owner.textureHeight);
            }

            this.rests.add(0, new Rest(keys == null ? null : keys.copy(), faces));

            if (this.rests.size() > MAX_SHAPES)
            {
                this.rests.remove(MAX_SHAPES);
            }

            return faces;
        }

        private LimbMesh shape(GeometryMesh faces, BoneDeform deform)
        {
            for (int i = 0; i < this.shapes.size(); i++)
            {
                DeformedLimb shape = this.shapes.get(i);

                if (shape.matches(faces, deform.key()))
                {
                    this.shapes.add(0, this.shapes.remove(i));

                    return shape;
                }
            }

            DeformedLimb shape = this.shapes.size() < MAX_SHAPES ? new DeformedLimb() : this.shapes.remove(this.shapes.size() - 1);

            shape.deform(faces, deform);
            this.shapes.add(0, shape);

            return shape;
        }
    }

    /** The faces of a straight limb with some shape keys, or {@code null} for none. */
    private record Rest(ShapeKeys keys, GeometryMesh faces)
    {}

    /** @param names the limb a group is of: the materials of a limb can be groups apart */
    public LimbMeshes(UnaryOperator<String> names)
    {
        this.names = names;
    }

    /**
     * @param keys the shape keys of the form that is drawn, or {@code null}
     * @return the limb as it is now, or {@code null} when its own geometry is the one to draw
     */
    public LimbMesh get(ModelGroup group, ShapeKeys keys)
    {
        BentLimb bent = this.bends.get(group, keys);
        BoneDeform deform = group.shape == null ? null : group.shape.faces();

        if (deform == null || group.cubes.isEmpty() && group.meshes.isEmpty())
        {
            return bent;
        }

        Limb limb = this.limbs.computeIfAbsent(group, (key) -> new Limb());
        String name = this.names.apply(group.id);
        boolean keyed = keys != null && !keys.shapeKeys.isEmpty() && !group.meshes.isEmpty();

        if (bent == null)
        {
            return limb.shape(limb.rest(group, name, keyed ? keys : null), deform);
        }

        limb.bent = bent.getFaces(name, limb.bent, group.owner.textureWidth, group.owner.textureHeight);

        return limb.shape(limb.bent, deform);
    }

    /** @return how small something stuck to the surface of the model can be, in blocks ({@link GeometryGrain}) */
    public float getGrain(Model model)
    {
        if (this.grain <= 0F)
        {
            List<GeometryMesh> faces = new ArrayList<>();

            for (ModelGroup group : model.getAllGroups())
            {
                if (!group.cubes.isEmpty() || !group.meshes.isEmpty())
                {
                    faces.add(this.limbs.computeIfAbsent(group, (key) -> new Limb()).rest(group, this.names.apply(group.id), null));
                }
            }

            this.grain = GeometryGrain.ofMeshes(faces);
        }

        return this.grain;
    }

    /** @return the limb as its joint bends it, or {@code null} when it is straight */
    public LimbMesh getBent(ModelGroup group)
    {
        return this.bends.get(group, null);
    }

    public void delete()
    {
        this.bends.delete();
        this.limbs.values().forEach((limb) -> limb.shapes.forEach(DeformedLimb::delete));
        this.limbs.clear();
        this.grain = 0F;
    }
}
