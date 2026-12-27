package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJMeshPart;
import mchorse.bbs_mod.bobj.BOBJSkinning;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.cubic.render.vao.SkinnedHoleDraw;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedCut;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedHoles;
import mchorse.bbs_mod.modifiers.geometry.mesh.SkinnedMesh;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The mesh the hull of a skinned model ({@link OutlineBobjHull}) goes around. An imported scene has a mesh for each material, and each one has matrices of its own: they are joined into one, as
 * they are drawn, so the edge between two materials is an edge like any other and the outline has no walls in the middle of a surface. Render thread only.
 */
final class OutlineHullSource
{
    /** Parts of a block a place at rest is rounded to: two meshes may reach the same one with other matrices. */
    private static final double GRID = 1 << 20;

    /** One mesh of the model, and its pose. */
    private static final class Mesh
    {
        private final BOBJMeshPart part;
        private final BOBJSkinning skinning;
        /** The normals the hull is lit with, at rest. */
        private final float[] lit;
        private final float[] positions;
        private final float[] normals;
        /** The mesh for the geometry modifiers that move its points. */
        private SkinnedMesh skin;
        /** What it loses in the last pose, or {@code null}. */
        private SkinnedHoleDraw holes;
        /** Which bones turn the triangles of the mesh inside out in the file, or {@code null} when none does. */
        private final boolean[] mirrored;

        private Mesh(BOBJMeshPart part, float[] live, float[] lit)
        {
            this.part = part;
            this.lit = lit;
            this.skinning = new BOBJSkinning(part.data().posData, live, part.data().boneIndexData, part.data().weightData);
            this.positions = new float[part.positions().length];
            this.normals = new float[part.normals().length];
            this.mirrored = mirrored(part.open());
        }

        private static boolean[] mirrored(Matrix4f[] rest)
        {
            boolean[] mirrored = new boolean[rest == null ? 0 : rest.length];
            boolean any = false;

            for (int bone = 0; bone < mirrored.length; bone++)
            {
                mirrored[bone] = rest[bone].determinant3x3() < 0F;
                any |= mirrored[bone];
            }

            return any ? mirrored : null;
        }

        private int triangles()
        {
            return this.positions.length / 9;
        }

        private SkinnedMesh.Shape pose(Matrix4f[] shapes, BoneDeform[] deforms, BOBJModelVAO body)
        {
            this.skinning.updatePose(this.part.armature().matrices, shapes);
            this.skinning.deform(this.positions, this.normals);
            this.holes = null;

            if (deforms == null || body == null)
            {
                return new SkinnedMesh.Shape(this.positions, this.normals, null, null, null, null);
            }

            this.skin = this.skin == null ? body.createSkin(this.lit) : this.skin;

            SkinnedHoles.Told told = body.tell(deforms);

            if (told != null)
            {
                SkinnedMesh.Shape shape = body.shaped(this.skin, deforms, told, shapes, this.positions, this.normals);

                this.holes = new SkinnedHoleDraw(told, shape.cut());

                return shape;
            }

            /* As the body does it, so both are cut alike and lose the same blocks */
            return body.deform(this.skin, deforms, shapes, this.positions, this.normals);
        }
    }

    /**
     * @param holes what each mesh loses when it is drawn ({@code null} for one that loses nothing), or {@code null} when none does
     * @param counts how many vertices each mesh has
     * @param cuts how the faces of each mesh are cut ({@code null} for one that is not), or {@code null} when none is
     */
    record Posed(float[] positions, float[] normals, boolean[] kept, List<SkinnedHoleDraw> holes, int[] counts, List<SkinnedCut> cuts)
    {}

    private final BOBJModel model;
    private final List<Mesh> meshes = new ArrayList<>();
    /** Whether the meshes have to be joined: the only one of a BOBJ model is the hull's as it is. */
    private final boolean joined;
    /** All the meshes, as they are drawn with no pose and nothing hidden, with the corners in the order of the file. */
    private final float[] restPositions;
    private final float[] restNormals;
    private final float[] texCoords;
    private final int[] bones;
    private final float[] weights;
    /** Follows the bones and nothing else: it says when the meshes have to be posed again. */
    private final BOBJSkinning tracker = new BOBJSkinning(new float[0], new float[0], new int[0], new float[0]);
    /** What the matrices of the meshes of a scene are made of, for the tracker. */
    private final Matrix4f[] nodes;
    private int shapeVersion;
    private GeometryKey deformKey;
    /** Whether what it loses is left out when it is drawn, which goes with the programs there are. */
    private boolean apart;

    OutlineHullSource(BOBJModel model)
    {
        List<BOBJMeshPart> parts = model.getMeshParts();

        this.model = model;
        this.joined = parts.size() > 1 || parts.getFirst().rest() != null;
        this.nodes = !this.joined ? null : model.getArmature().orderedBones.stream().map((bone) -> new Matrix4f()).toArray(Matrix4f[]::new);

        if (!this.joined)
        {
            BOBJMeshPart part = parts.getFirst();
            /* The normals of a mesh are usually hard, and the hull is lit as one piece */
            float[] smooth = OutlineWeld.smooth(part.positions(), part.normals());

            this.meshes.add(new Mesh(part, smooth, smooth));
            this.restPositions = part.positions();
            this.restNormals = part.normals();
        }
        else
        {
            List<BOBJMeshPart.Rest> rests = parts.stream().map(BOBJMeshPart::opened).toList();

            /* The meshes have no space in common until they are posed: their normals are averaged there */
            parts.forEach((part) -> this.meshes.add(new Mesh(part, part.data().normData, part.normals())));
            this.restPositions = join(rests.stream().map(BOBJMeshPart.Rest::positions).toList());
            this.restNormals = join(rests.stream().map(BOBJMeshPart.Rest::normals).toList());

            for (int i = 0; i < this.restPositions.length; i++)
            {
                this.restPositions[i] = (float) (Math.rint(this.restPositions[i] * GRID) / GRID);
            }
        }

        this.texCoords = join(parts.stream().map((part) -> Arrays.copyOf(part.data().texData, part.positions().length / 3 * 2)).toList());
        this.bones = joinBones(parts.stream().map((part) -> part.data().boneIndexData).toList());
        this.weights = join(parts.stream().map((part) -> part.data().weightData).toList());
    }

    private static float[] join(List<float[]> arrays)
    {
        float[] joined = new float[arrays.stream().mapToInt((array) -> array.length).sum()];
        int at = 0;

        for (float[] array : arrays)
        {
            System.arraycopy(array, 0, joined, at, array.length);
            at += array.length;
        }

        return joined;
    }

    private static int[] joinBones(List<int[]> arrays)
    {
        return arrays.stream().flatMapToInt(Arrays::stream).toArray();
    }

    /**
     * @param keys the shape keys of the form that is drawn, or {@code null}
     * @return whether something changed since the last call, so the hull has to be posed again
     */
    boolean update(ShapeKeys keys)
    {
        int version = this.model.shapeMeshes(keys);
        GeometryKey key = SkinnedMesh.key(this.model.getArmature().deforms());
        boolean apart = key != null && Holes.areSupportedByBlocks();

        this.model.getArmature().setupMatrices();

        boolean changed = this.tracker.updatePose(this.followed()) | version != this.shapeVersion | !Objects.equals(this.deformKey, key) | this.apart != apart;

        this.shapeVersion = version;
        this.deformKey = key;
        this.apart = apart;

        return changed;
    }

    /**
     * What the pose of the meshes depends on. The matrices of the armature go back from the rest pose of each bone, and there is no way back from one with no size: a scene, which may have
     * them, is followed by where its nodes are.
     */
    private Matrix4f[] followed()
    {
        if (!this.joined)
        {
            return this.model.getArmature().matrices;
        }

        List<BOBJBone> bones = this.model.getArmature().orderedBones;

        for (int i = 0; i < this.nodes.length; i++)
        {
            bones.get(i).shape(this.nodes[i].set(bones.get(i).mat));
        }

        return this.nodes;
    }

    /** The mesh in the pose the model has now. The arrays are written again by the next call. */
    Posed pose()
    {
        Matrix4f[] shapes = this.model.getArmature().shapes();
        BoneDeform[] deforms = this.model.getArmature().deforms();
        List<BOBJModelVAO> bodies = this.model.getVaos();
        List<SkinnedMesh.Shape> posed = new ArrayList<>();

        this.model.poseMeshes();

        for (int i = 0; i < this.meshes.size(); i++)
        {
            posed.add(this.meshes.get(i).pose(shapes, deforms, i < bodies.size() ? bodies.get(i) : null));
        }

        List<SkinnedCut> cuts = posed.stream().allMatch((shape) -> shape.cut() == null) ? null : Arrays.asList(posed.stream().map(SkinnedMesh.Shape::cut).toArray(SkinnedCut[]::new));

        List<SkinnedHoleDraw> holes = this.meshes.stream().allMatch((mesh) -> mesh.holes == null) ? null : this.meshes.stream().map((mesh) -> mesh.holes).collect(Collectors.toList());
        int[] counts = posed.stream().mapToInt((shape) -> shape.positions().length / 3).toArray();

        if (!this.joined)
        {
            return new Posed(posed.getFirst().positions(), posed.getFirst().normals(), posed.getFirst().kept(), holes, counts, cuts);
        }

        return new Posed(join(posed.stream().map(SkinnedMesh.Shape::positions).toList()), join(posed.stream().map(SkinnedMesh.Shape::normals).toList()), this.kept(posed), holes, counts, cuts);
    }

    /** Whether each triangle of all the meshes is drawn, or {@code null} when all of them are. */
    private boolean[] kept(List<SkinnedMesh.Shape> posed)
    {
        /* The dissolve goes by the bone: a mesh it does not reach has nothing to say */
        if (posed.stream().allMatch((shape) -> shape.kept() == null))
        {
            return null;
        }

        boolean[] kept = new boolean[posed.stream().mapToInt((shape) -> shape.positions().length / 9).sum()];
        int at = 0;

        for (SkinnedMesh.Shape shape : posed)
        {
            int count = shape.positions().length / 9;

            if (shape.kept() == null)
            {
                Arrays.fill(kept, at, at + count, true);
            }
            else
            {
                System.arraycopy(shape.kept(), 0, kept, at, count);
            }

            at += count;
        }

        return kept;
    }

    /** The hull of the mesh with nothing cut. */
    OutlineBobjShells whole()
    {
        int[] firsts = new int[this.meshes.size()];

        for (int i = 1; i < firsts.length; i++)
        {
            firsts[i] = firsts[i - 1] + this.meshes.get(i - 1).triangles();
        }

        return this.shells(this.restPositions, this.restNormals, this.texCoords, this.bones, this.weights, this.ranges(), firsts);
    }

    private List<BoneTextureRanges.Range> ranges()
    {
        return BoneTextureRanges.compile(this.bones, this.weights);
    }

    /** @param firsts the first triangle of each mesh */
    private OutlineBobjShells shells(float[] positions, float[] normals, float[] texCoords, int[] bones, float[] weights, List<BoneTextureRanges.Range> ranges, int[] firsts)
    {
        boolean[] mirrored = this.mirrored(ranges, firsts, positions.length / 9);

        if (mirrored != null)
        {
            positions = turned(positions, 3, mirrored);
            normals = turned(normals, 3, mirrored);
            texCoords = turned(texCoords, 2, mirrored);
            weights = turned(weights, 4, mirrored);
            bones = turned(bones, mirrored);
        }

        OutlineHullLayout layout = new OutlineHullLayout(positions, normals, texCoords, bones, weights);

        return new OutlineBobjShells(layout, ranges, firsts, this.joined ? OutlineWeld.number(layout.restPositions(), null, layout.count()) : null, mirrored);
    }

    private static float[] turned(float[] values, int size, boolean[] mirrored)
    {
        float[] turned = values.clone();

        OutlineBobjShells.turn(turned, size, mirrored);

        return turned;
    }

    private static int[] turned(int[] bones, boolean[] mirrored)
    {
        int[] turned = bones.clone();

        for (int triangle = 0; triangle < mirrored.length; triangle++)
        {
            if (mirrored[triangle])
            {
                System.arraycopy(bones, triangle * 12 + 4, turned, triangle * 12 + 8, 4);
                System.arraycopy(bones, triangle * 12 + 8, turned, triangle * 12 + 4, 4);
            }
        }

        return turned;
    }

    /** Which triangles are in a mirrored part, by the bone that pulls them the most, or {@code null} when none is. */
    private boolean[] mirrored(List<BoneTextureRanges.Range> ranges, int[] firsts, int triangles)
    {
        if (this.meshes.stream().allMatch((mesh) -> mesh.mirrored == null))
        {
            return null;
        }

        boolean[] mirrored = new boolean[triangles];

        for (BoneTextureRanges.Range range : ranges)
        {
            for (int triangle = range.first() / 3; triangle < (range.first() + range.count()) / 3; triangle++)
            {
                boolean[] bones = this.meshes.get(OutlineBobjShells.meshOf(triangle, firsts)).mirrored;

                mirrored[triangle] = bones != null && range.bone() >= 0 && range.bone() < bones.length && bones[range.bone()];
            }
        }

        return mirrored;
    }

    /** The hull of the mesh with its faces cut by a geometry modifier. */
    OutlineBobjShells cut(List<SkinnedCut> cuts)
    {
        List<float[]> positions = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();
        List<float[]> texCoords = new ArrayList<>();
        List<int[]> bones = new ArrayList<>();
        List<float[]> weights = new ArrayList<>();
        int[] firsts = new int[this.bones.length / 12 + 1];
        int[] meshFirsts = new int[cuts.size()];
        int triangle = 0;
        int made = 0;

        for (int i = 0; i < cuts.size(); i++)
        {
            SkinnedCut cut = cuts.get(i);
            int count = this.meshes.get(i).triangles();
            float[] restPositions = Arrays.copyOfRange(this.restPositions, triangle * 9, (triangle + count) * 9);
            float[] restNormals = Arrays.copyOfRange(this.restNormals, triangle * 9, (triangle + count) * 9);
            float[] restTexCoords = Arrays.copyOfRange(this.texCoords, triangle * 6, (triangle + count) * 6);
            int[] restBones = Arrays.copyOfRange(this.bones, triangle * 12, (triangle + count) * 12);
            float[] restWeights = Arrays.copyOfRange(this.weights, triangle * 12, (triangle + count) * 12);
            SkinnedCut.Pulls pulls = cut == null ? new SkinnedCut.Pulls(restBones, restWeights) : cut.pulls(restBones, restWeights);

            positions.add(cut == null ? restPositions : cut.mixPlaces(restPositions));
            normals.add(cut == null ? restNormals : cut.mix(restNormals, 3));
            texCoords.add(cut == null ? restTexCoords : cut.mix(restTexCoords, 2));
            bones.add(pulls.bones());
            weights.add(pulls.weights());

            for (int t = 0; t < count; t++)
            {
                firsts[triangle + t] = made + (cut == null ? t : cut.first(t));
            }

            meshFirsts[i] = made;
            triangle += count;
            made += pulls.bones().length / 12;
        }

        firsts[triangle] = made;

        return this.shells(join(positions), join(normals), join(texCoords), joinBones(bones), join(weights), BoneTextureRanges.cut(this.ranges(), (t) -> firsts[t]), meshFirsts);
    }
}
