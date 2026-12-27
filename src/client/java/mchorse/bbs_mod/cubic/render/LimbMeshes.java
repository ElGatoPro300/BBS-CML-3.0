package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.rendering.holes.HoleTexture;
import mchorse.bbs_mod.cubic.data.model.LimbSkin;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryDetail;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryGrain;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleOrder;
import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoledFaces;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The limbs of a model that are not drawn as they are at rest: bent by their joint, and then as the geometry modifiers leave them. The model is shared by
 * every form that uses it, so a limb keeps its last shapes. A shape is found by what made it and not by who asks: all the passes of a frame share one, and a
 * draw that waited in a queue finds its own, or makes it again.
 */
public final class LimbMeshes
{
    private static final int MAX_SHAPES = 16;
    /** The same for the ones that serve for every pose: there is one for each copy of a form. */
    private static final int MAX_LASTING = 64;
    /** What is known of a limb nothing is done to. */
    private static final GeometryKey STILL = new GeometryKey();

    private final BentLimbCache bends = new BentLimbCache();
    private final UnaryOperator<String> names;
    private final Map<ModelGroup, Limb> limbs = new HashMap<>();
    /** {@link #getGrain} by what the limbs are drawn with, from the one used longest ago to the last. */
    private final Map<List<LimbSkin>, Float> grains = limited(MAX_SHAPES);
    /** The detail of the settings they were worked out with. */
    private float detail;

    /** What is kept of a limb, always from the one used last to the one used longest ago. */
    private static final class Limb
    {
        private final List<Rest> rests = new ArrayList<>();
        private final List<DeformedLimb> shapes = new ArrayList<>();
        /** The last faces of the limb while it was bent, as the next angle has the same ones somewhere else. */
        private final Map<LimbSkin, GeometryMesh> bent = limited(MAX_SHAPES);
        /** The pictures of its holes. One is enough for all the copies of a form, but with two dissolves of a different pattern there is one for each. */
        private final Map<HolesOf, HoleTexture> holes = limited(MAX_LASTING);
        /** The last picture that was made: the next one usually has the same tiles. */
        private HolePicture lastHoles;
        /** The limb with no shape keys. */
        private LimbTriangles own;

        private GeometryMesh rest(ModelGroup group, String name, ShapeKeys keys, LimbSkin skin)
        {
            GeometryMesh other = null;

            for (int i = 0; i < this.rests.size(); i++)
            {
                Rest rest = this.rests.get(i);
                boolean dressed = skin.equals(rest.skin);

                other = other == null && dressed ? rest.faces : other;

                if (dressed && (keys == null ? rest.keys == null : keys.equals(rest.keys)))
                {
                    this.rests.add(0, this.rests.remove(i));

                    return rest.faces;
                }
            }

            if (this.own == null)
            {
                this.own = LimbTriangles.of(group, group.owner, null);
            }

            boolean[] seen = SeenFaces.ofTriangles(this.own.uvs(), skin);
            float[] own = LimbTriangles.pick(this.own.positions(), seen);
            LimbTriangles keyed = (keys == null ? this.own : LimbTriangles.of(group, group.owner, keys)).only(seen);
            GeometryMesh faces = other == null ? null : other.reshape(keyed.positions(), keyed.normals(), keyed.uvs(), own);

            if (faces == null)
            {
                faces = GeometryMesh.ofTriangles(name, keyed.positions(), keyed.normals(), keyed.uvs(), keyed.pieces(), own, group.owner.textureWidth, group.owner.textureHeight);
            }

            this.rests.add(0, new Rest(keys == null ? null : keys.copy(), skin, faces));

            if (this.rests.size() > MAX_SHAPES)
            {
                this.rests.remove(MAX_SHAPES);
            }

            return faces;
        }

        /** @return a new shape, or the one of its kind used longest ago when there are too many: the ones of a pose do not take the place of the ones that last */
        private DeformedLimb free(boolean lasting)
        {
            int count = 0;
            int last = -1;

            for (int i = 0; i < this.shapes.size(); i++)
            {
                if (this.shapes.get(i).isLasting() == lasting)
                {
                    count += 1;
                    last = i;
                }
            }

            return count < (lasting ? MAX_LASTING : MAX_SHAPES) ? new DeformedLimb() : this.shapes.remove(last);
        }

        /**
         * The limb with its holes told apart: it is only cut as much as its shape needs, and not at all when nothing moves its points.
         *
         * @param fromRest from the space its faces are at rest in to the one of the limb
         * @return {@code null} when there are too many blocks for a picture
         */
        private LimbMesh holed(GeometryMesh faces, HoledFaces holed, Matrix4f fromRest)
        {
            HoleOrder order = holed.order();
            HolesOf key = new HolesOf(faces.joins(), order.key());
            HoleTexture texture = this.holes.get(key);

            if (texture == null)
            {
                HolePicture picture = faces.picture(order, fromRest, this.lastHoles);

                if (picture == null)
                {
                    return null;
                }

                this.lastHoles = picture;
                texture = new HoleTexture(picture);
                this.holes.put(key, texture);
            }

            DeformedLimb shape = this.find(faces, holed.shape() != null && holed.shape().moves() ? holed.shape() : null);

            shape.hole(texture, order.amounts(texture.picture().box()));

            return shape;
        }

        /** The limb with what it loses out of its geometry. */
        private LimbMesh shape(GeometryMesh faces, BoneDeform deform)
        {
            DeformedLimb shape = this.find(faces, deform);

            /* It may have been one with its holes apart before */
            shape.hole(null, null);

            return shape;
        }

        private DeformedLimb find(GeometryMesh faces, BoneDeform deform)
        {
            /* The faces say how the joint is */
            GeometryKey key = deform == null ? STILL : deform.still();

            for (int i = 0; i < this.shapes.size(); i++)
            {
                DeformedLimb shape = this.shapes.get(i);

                if (shape.matches(faces, key))
                {
                    this.shapes.add(0, this.shapes.remove(i));

                    return shape;
                }
            }

            DeformedLimb shape = this.free(deform == null || deform.isStill());

            shape.deform(faces, key, deform);
            this.shapes.add(0, shape);

            return shape;
        }
    }

    /** The holes of some faces, however they are bent, in an order. */
    private record HolesOf(Object joins, GeometryKey order)
    {}

    /** The faces that can be seen of a straight limb with some shape keys, or {@code null} for none. */
    private record Rest(ShapeKeys keys, LimbSkin skin, GeometryMesh faces)
    {}

    private static <K, V> Map<K, V> limited(int most)
    {
        return new LinkedHashMap<>(MAX_SHAPES, 0.75F, true)
        {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest)
            {
                return this.size() > most;
            }
        };
    }

    /** @param names the limb a group is of: the materials of a limb can be groups apart */
    public LimbMeshes(UnaryOperator<String> names)
    {
        this.names = names;
    }

    /**
     * @param keys  the shape keys of the form that is drawn, or {@code null}
     * @param apart whether its holes are left out when it is drawn, if they can be told apart; if not, they are not in its geometry
     * @return the limb as it is now, or {@code null} when its own geometry is the one to draw
     */
    public LimbMesh get(ModelGroup group, ShapeKeys keys, boolean apart)
    {
        BentLimb bent = this.bends.get(group, keys);
        BoneDeform deform = group.shape == null ? null : group.shape.faces();

        if (deform == null || group.cubes.isEmpty() && group.meshes.isEmpty())
        {
            return bent;
        }

        Limb limb = this.limbs.computeIfAbsent(group, (key) -> new Limb());
        LimbSkin skin = group.shape.skin();
        String name = this.names.apply(group.id);
        boolean keyed = keys != null && !keys.shapeKeys.isEmpty() && !group.meshes.isEmpty();

        HoledFaces holed = apart ? group.shape.holed() : null;

        if (bent == null)
        {
            GeometryMesh faces = limb.rest(group, name, keyed ? keys : null, skin);
            LimbMesh mesh = holed == null ? null : limb.holed(faces, holed, new Matrix4f());

            return mesh == null ? limb.shape(faces, deform) : mesh;
        }

        GeometryMesh faces = bent.getFaces(name, limb.bent.get(skin), skin, group.owner.textureWidth, group.owner.textureHeight);

        limb.bent.put(skin, faces);

        LimbMesh mesh = holed == null ? null : limb.holed(faces, holed, BentLimb.fromRest(group.getLimb()));

        return mesh == null ? limb.shape(faces, deform) : mesh;
    }

    /**
     * @param skins what each limb is drawn with
     * @return how small something stuck to the surface of the model can be, in blocks ({@link GeometryGrain})
     */
    public float getGrain(Model model, Function<ModelGroup, LimbSkin> skins)
    {
        List<ModelGroup> groups = model.getAllGroups().stream().filter((group) -> !group.cubes.isEmpty() || !group.meshes.isEmpty()).toList();
        List<LimbSkin> drawn = groups.stream().map(skins).toList();

        if (this.detail != GeometryDetail.times())
        {
            this.detail = GeometryDetail.times();
            this.grains.clear();
        }

        Float known = this.grains.get(drawn);

        if (known == null)
        {
            List<GeometryMesh> faces = new ArrayList<>();

            for (int i = 0; i < groups.size(); i++)
            {
                ModelGroup group = groups.get(i);

                faces.add(this.limbs.computeIfAbsent(group, (key) -> new Limb()).rest(group, this.names.apply(group.id), null, drawn.get(i)));
            }

            known = GeometryGrain.ofMeshes(faces);
            this.grains.put(drawn, known);
        }

        return known;
    }

    /** @return the limb as its joint bends it, or {@code null} when it is straight */
    public LimbMesh getBent(ModelGroup group)
    {
        return this.bends.get(group, null);
    }

    public void delete()
    {
        this.bends.delete();
        this.limbs.values().forEach((limb) ->
        {
            limb.shapes.forEach(DeformedLimb::delete);
            limb.holes.values().forEach(HoleTexture::delete);
        });
        this.limbs.clear();
        this.grains.clear();
    }
}
