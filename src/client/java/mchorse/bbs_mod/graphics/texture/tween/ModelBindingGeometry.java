package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.bend.BendMesh;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of a model at rest, with their texture coordinates and materials, and the frames its body parts hang from. All of it
 * is read from the data of the model, never from its pose on screen. Positions are in the space the model is drawn in, which
 * for meshes with bones is a half turn away from the one of their file.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md.
 */
public final class ModelBindingGeometry
{
    public record SurfaceTriangle(
        float x0, float y0, float z0, float u0, float v0,
        float x1, float y1, float z1, float u1, float v1,
        float x2, float y2, float z2, float u2, float v2,
        String material,
        String bone,
        Skin skin
    )
    {
        /** A face of one bone of a model of cubes. */
        public SurfaceTriangle(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            String material,
            String bone
        )
        {
            this(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, material, bone, null);
        }

        /** A face that belongs to no bone of its own: the faces of flat quads, meshes of scenes and mobs. */
        public SurfaceTriangle(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            String material
        )
        {
            this(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, material, "", null);
        }

        public SurfaceTriangle withBone(String bone)
        {
            return new SurfaceTriangle(
                this.x0, this.y0, this.z0, this.u0, this.v0,
                this.x1, this.y1, this.z1, this.u1, this.v1,
                this.x2, this.y2, this.z2, this.u2, this.v2,
                this.material, bone, this.skin
            );
        }

        /** The face with a skin, which takes the place of its bone. */
        public SurfaceTriangle withSkin(Skin skin)
        {
            return new SurfaceTriangle(
                this.x0, this.y0, this.z0, this.u0, this.v0,
                this.x1, this.y1, this.z1, this.u1, this.v1,
                this.x2, this.y2, this.z2, this.u2, this.v2,
                this.material, "", skin
            );
        }

        /** The face with each corner taken through a matrix. */
        public SurfaceTriangle transformed(Matrix4f matrix)
        {
            Vector3f a = matrix.transformPosition(this.x0, this.y0, this.z0, new Vector3f());
            Vector3f b = matrix.transformPosition(this.x1, this.y1, this.z1, new Vector3f());
            Vector3f c = matrix.transformPosition(this.x2, this.y2, this.z2, new Vector3f());

            return new SurfaceTriangle(
                a.x, a.y, a.z, this.u0, this.v0,
                b.x, b.y, b.z, this.u1, this.v1,
                c.x, c.y, c.z, this.u2, this.v2,
                this.material, this.bone, this.skin
            );
        }
    }

    /**
     * What moves each corner of a face of a skinned model: four influences a corner, one after the other and corner after corner.
     *
     * @param bones   the name of the bone of each influence, {@code null} where the corner has fewer; 12 of them
     * @param weights what each influence takes of its corner; 12 of them
     */
    public record Skin(String[] bones, float[] weights)
    {
        public static final int SLOTS = 4;
    }

    public record Bounds(
        float minX, float minY, float minZ,
        float maxX, float maxY, float maxZ,
        float extentX, float extentY, float extentZ
    )
    {
        public float normalizeX(float x)
        {
            return clamp01((x - this.minX) / this.extentX);
        }

        public float normalizeY(float y)
        {
            return clamp01((y - this.minY) / this.extentY);
        }

        public float normalizeZ(float z)
        {
            return clamp01((z - this.minZ) / this.extentZ);
        }

        /* An origin may lie outside the box, so these go beyond it */
        public float denormalizeX(float nx)
        {
            return this.minX + nx * this.extentX;
        }

        public float denormalizeY(float ny)
        {
            return this.minY + ny * this.extentY;
        }

        public float denormalizeZ(float nz)
        {
            return this.minZ + nz * this.extentZ;
        }

        /** What takes a position to where it is in this box, from 0 to 1 on each axis inside of it. */
        public Matrix4f normalization()
        {
            return new Matrix4f().scale(1F / this.extentX, 1F / this.extentY, 1F / this.extentZ).translate(-this.minX, -this.minY, -this.minZ);
        }

        private static float clamp01(float value)
        {
            return Math.max(0F, Math.min(1F, value));
        }
    }

    /** A geometry of faces taken from somewhere else, with the box they fill. */
    static ExtractedGeometry of(List<SurfaceTriangle> faces)
    {
        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();

        for (SurfaceTriangle face : faces)
        {
            point.set(face.x0(), face.y0(), face.z0());
            min.min(point);
            max.max(point);
            point.set(face.x1(), face.y1(), face.z1());
            min.min(point);
            max.max(point);
            point.set(face.x2(), face.y2(), face.z2());
            min.min(point);
            max.max(point);
        }

        return new ExtractedGeometry(faces, new Bounds(
            min.x, min.y, min.z, max.x, max.y, max.z,
            Math.max(1.0E-5F, max.x - min.x), Math.max(1.0E-5F, max.y - min.y), Math.max(1.0E-5F, max.z - min.z)
        ));
    }

    /** The two faces of a flat quad, given its corners in order around it. */
    static ExtractedGeometry quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d)
    {
        Vector3f min = new Vector3f(a).min(b).min(c).min(d);
        Vector3f max = new Vector3f(a).max(b).max(c).max(d);
        List<SurfaceTriangle> faces = List.of(face(a, b, c), face(a, c, d));

        return new ExtractedGeometry(faces, new Bounds(
            min.x, min.y, min.z, max.x, max.y, max.z,
            Math.max(1.0E-5F, max.x - min.x), Math.max(1.0E-5F, max.y - min.y), Math.max(1.0E-5F, max.z - min.z)
        ));
    }

    /* Only the positions of a flat face are read: its texels are placed by PlaneTextureCoordinates */
    private static SurfaceTriangle face(Vector3f a, Vector3f b, Vector3f c)
    {
        return new SurfaceTriangle(a.x, a.y, a.z, 0F, 0F, b.x, b.y, b.z, 0F, 0F, c.x, c.y, c.z, 0F, 0F, "");
    }

    public record ExtractedGeometry(List<SurfaceTriangle> triangles, Bounds bounds)
    {
        /* By identity, so a key that holds a geometry does not walk all of its faces each time it is looked up */
        @Override
        public boolean equals(Object other)
        {
            return this == other;
        }

        @Override
        public int hashCode()
        {
            return System.identityHashCode(this);
        }
    }

    private static final float DEG_TO_RAD = (float) (Math.PI / 180D);
    private static final Map<Object, ExtractedGeometry> GEOMETRY_CACHE = new IdentityHashMap<>();
    private static final Map<Object, Map<String, Matrix4f>> BONES_CACHE = new IdentityHashMap<>();

    private ModelBindingGeometry()
    {}

    public static synchronized void clearCache()
    {
        GEOMETRY_CACHE.clear();
        BONES_CACHE.clear();
    }

    public static synchronized ExtractedGeometry extract(ModelInstance modelInstance)
    {
        if (modelInstance == null || modelInstance.model == null)
        {
            return null;
        }

        Object key = modelInstance.model;
        ExtractedGeometry cached = GEOMETRY_CACHE.get(key);

        if (cached != null)
        {
            return cached;
        }

        List<SurfaceTriangle> triangles = new ArrayList<>();

        if (modelInstance.model instanceof Model cubicModel)
        {
            extractCubicModel(cubicModel, modelInstance.materialNames, triangles);
        }
        else if (modelInstance.model instanceof SceneModel scene)
        {
            extractSceneModel(scene, triangles);
        }
        else if (modelInstance.model instanceof BOBJModel bobjModel)
        {
            extractBobjModel(bobjModel, triangles);
        }

        if (triangles.isEmpty())
        {
            return null;
        }

        Bounds bounds = computeBounds(triangles);
        ExtractedGeometry extracted = new ExtractedGeometry(List.copyOf(triangles), bounds);

        GEOMETRY_CACHE.put(key, extracted);

        return extracted;
    }

    /**
     * The faces a texture of the model is drawn on.
     *
     * @param material {@code null} for every face; the name of a material for its faces; empty for the faces with no material,
     *                 or every face when all of them have one
     */
    public static List<SurfaceTriangle> facesOf(ExtractedGeometry geometry, String material)
    {
        if (material == null)
        {
            return geometry.triangles();
        }

        List<SurfaceTriangle> faces = geometry.triangles().stream().filter((triangle) -> triangle.material().equals(material)).toList();

        return faces.isEmpty() && material.isEmpty() ? geometry.triangles() : faces;
    }

    /**
     * The geometry with the faces of each bone moved by what its pose changes from rest.
     *
     * @param moves by bone, what takes a position of the model at rest to where the pose puts it; a bone with none stays
     */
    public static ExtractedGeometry posed(ExtractedGeometry geometry, Map<String, Matrix4f> moves)
    {
        List<SurfaceTriangle> faces = new ArrayList<>(geometry.triangles().size());

        for (SurfaceTriangle face : geometry.triangles())
        {
            if (face.skin() != null)
            {
                faces.add(skinned(face, moves));

                continue;
            }

            Matrix4f move = face.bone().isEmpty() ? null : moves.get(face.bone());

            faces.add(move == null ? face : face.transformed(move));
        }

        return of(faces);
    }

    /** A face of a skinned model: each corner is the blend of what the bones that move it do to it, as the skinning of the mesh does. */
    private static SurfaceTriangle skinned(SurfaceTriangle face, Map<String, Matrix4f> moves)
    {
        float[] corners = {face.x0(), face.y0(), face.z0(), face.x1(), face.y1(), face.z1(), face.x2(), face.y2(), face.z2()};
        float[] posed = new float[9];
        Vector3f point = new Vector3f();
        Skin skin = face.skin();

        for (int corner = 0; corner < 3; corner++)
        {
            float x = corners[corner * 3];
            float y = corners[corner * 3 + 1];
            float z = corners[corner * 3 + 2];
            float rx = 0F;
            float ry = 0F;
            float rz = 0F;
            float used = 0F;

            for (int slot = 0; slot < Skin.SLOTS; slot++)
            {
                int index = corner * Skin.SLOTS + slot;
                String name = skin.bones()[index];
                Matrix4f move = name == null ? null : moves.get(name);
                float weight = skin.weights()[index];

                if (move == null)
                {
                    continue;
                }

                move.transformPosition(x, y, z, point);
                rx += point.x * weight;
                ry += point.y * weight;
                rz += point.z * weight;
                used += weight;
            }

            /* What no bone of the pose moves stays where it is */
            float rest = Math.max(0F, 1F - used);

            posed[corner * 3] = rx + x * rest;
            posed[corner * 3 + 1] = ry + y * rest;
            posed[corner * 3 + 2] = rz + z * rest;
        }

        return new SurfaceTriangle(
            posed[0], posed[1], posed[2], face.u0(), face.v0(),
            posed[3], posed[4], posed[5], face.u1(), face.v1(),
            posed[6], posed[7], posed[8], face.u2(), face.v2(),
            face.material(), "", skin
        );
    }

    /** The frames body parts hang from, by bone, as the draw of a model at rest leaves them. The matrices are not to be changed. */
    public static synchronized Map<String, Matrix4f> restBones(ModelInstance modelInstance)
    {
        Map<String, Matrix4f> kept = BONES_CACHE.get(modelInstance.model);

        if (kept != null)
        {
            return kept;
        }

        Map<String, Matrix4f> frames = new HashMap<>();

        if (modelInstance.model instanceof Model model)
        {
            Map<ModelGroup, ModelGroup> parents = parentsOf(model);

            for (ModelGroup group : model.getAllGroups())
            {
                Vector3f pivot = group.initial.pivot;

                frames.put(group.id, restGroupMatrix(group, parents).translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F).rotateY((float) Math.PI));
            }
        }
        else if (modelInstance.model instanceof BOBJModel model)
        {
            for (BOBJBone bone : model.getArmature().orderedBones)
            {
                frames.put(bone.name, new Matrix4f().rotateY((float) Math.PI).mul(bone.boneMat));
            }
        }

        BONES_CACHE.put(modelInstance.model, frames);

        return frames;
    }

    private static Bounds computeBounds(List<SurfaceTriangle> triangles)
    {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        for (SurfaceTriangle triangle : triangles)
        {
            minX = Math.min(minX, Math.min(triangle.x0(), Math.min(triangle.x1(), triangle.x2())));
            minY = Math.min(minY, Math.min(triangle.y0(), Math.min(triangle.y1(), triangle.y2())));
            minZ = Math.min(minZ, Math.min(triangle.z0(), Math.min(triangle.z1(), triangle.z2())));
            maxX = Math.max(maxX, Math.max(triangle.x0(), Math.max(triangle.x1(), triangle.x2())));
            maxY = Math.max(maxY, Math.max(triangle.y0(), Math.max(triangle.y1(), triangle.y2())));
            maxZ = Math.max(maxZ, Math.max(triangle.z0(), Math.max(triangle.z1(), triangle.z2())));
        }

        float extentX = Math.max(1.0E-5F, maxX - minX);
        float extentY = Math.max(1.0E-5F, maxY - minY);
        float extentZ = Math.max(1.0E-5F, maxZ - minZ);

        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ, extentX, extentY, extentZ);
    }

    private static Map<ModelGroup, ModelGroup> parentsOf(Model model)
    {
        Map<ModelGroup, ModelGroup> parents = new HashMap<>();

        for (ModelGroup group : model.getAllGroups())
        {
            for (ModelGroup child : group.children)
            {
                parents.put(child, group);
            }
        }

        return parents;
    }

    private static void extractCubicModel(Model model, Map<String, String> materialNames, List<SurfaceTriangle> triangles)
    {
        Map<ModelGroup, ModelGroup> parentByGroup = parentsOf(model);

        for (ModelGroup group : model.getAllGroups())
        {
            if (!group.visible)
            {
                continue;
            }

            int firstOfGroup = triangles.size();
            Matrix4f groupTransform = restGroupMatrix(group, parentByGroup);
            /* The meshes of a material of a model of cubes are in a group of their own */
            String material = materialNames.getOrDefault(group.id, "");

            if (group.createDeformer(false) != null)
            {
                extractBent(group, groupTransform, material, triangles);

                continue;
            }

            for (ModelCube cube : group.cubes)
            {
                Matrix4f cubeMatrix = new Matrix4f(groupTransform);
                Vector3f pivot = new Vector3f(cube.pivot).div(16F);

                cubeMatrix.translate(pivot);
                cubeMatrix.rotateZ(cube.rotate.z * DEG_TO_RAD);
                cubeMatrix.rotateY(cube.rotate.y * DEG_TO_RAD);
                cubeMatrix.rotateX(cube.rotate.x * DEG_TO_RAD);
                cubeMatrix.translate(-pivot.x, -pivot.y, -pivot.z);

                for (ModelQuad quad : cube.quads)
                {
                    if (quad.vertices.size() < 4)
                    {
                        continue;
                    }

                    ModelVertex v0 = quad.vertices.get(0);
                    ModelVertex v1 = quad.vertices.get(1);
                    ModelVertex v2 = quad.vertices.get(2);
                    ModelVertex v3 = quad.vertices.get(3);

                    Vector3f p0 = cubeMatrix.transformPosition(v0.vertex, new Vector3f());
                    Vector3f p1 = cubeMatrix.transformPosition(v1.vertex, new Vector3f());
                    Vector3f p2 = cubeMatrix.transformPosition(v2.vertex, new Vector3f());
                    Vector3f p3 = cubeMatrix.transformPosition(v3.vertex, new Vector3f());

                    triangles.add(triangle(p0, v0.uv, p1, v1.uv, p2, v2.uv, material));
                    triangles.add(triangle(p2, v2.uv, p3, v3.uv, p0, v0.uv, material));
                }
            }

            for (ModelMesh mesh : group.meshes)
            {
                Matrix4f meshMatrix = new Matrix4f(groupTransform);
                Vector3f origin = new Vector3f(mesh.origin).div(16F);

                meshMatrix.translate(origin);
                meshMatrix.rotateZ(mesh.rotate.z * DEG_TO_RAD);
                meshMatrix.rotateY(mesh.rotate.y * DEG_TO_RAD);
                meshMatrix.rotateX(mesh.rotate.x * DEG_TO_RAD);
                meshMatrix.translate(-origin.x, -origin.y, -origin.z);

                ModelData baseData = mesh.baseData;
                int count = Math.min(baseData.vertices.size(), baseData.uvs.size()) / 3;

                for (int i = 0; i < count; i++)
                {
                    int idx = i * 3;
                    Vector3f p0 = transformMeshVertex(meshMatrix, baseData.vertices.get(idx), origin);
                    Vector3f p1 = transformMeshVertex(meshMatrix, baseData.vertices.get(idx + 1), origin);
                    Vector3f p2 = transformMeshVertex(meshMatrix, baseData.vertices.get(idx + 2), origin);
                    Vector2f uv0 = baseData.uvs.get(idx);
                    Vector2f uv1 = baseData.uvs.get(idx + 1);
                    Vector2f uv2 = baseData.uvs.get(idx + 2);

                    triangles.add(new SurfaceTriangle(
                        p0.x, p0.y, p0.z, uv0.x, 1F - uv0.y,
                        p1.x, p1.y, p1.z, uv1.x, 1F - uv1.y,
                        p2.x, p2.y, p2.z, uv2.x, 1F - uv2.y,
                        material
                    ));
                }
            }

            /* What the pose of a bone moves: the faces of the cubes and meshes of the group */
            for (int i = firstOfGroup; i < triangles.size(); i++)
            {
                triangles.set(i, triangles.get(i).withBone(group.id));
            }
        }
    }

    /** The faces of a limb that is bent at rest. */
    private static void extractBent(ModelGroup group, Matrix4f transform, String material, List<SurfaceTriangle> triangles)
    {
        BendMesh mesh = new BendMesh(group, group.getLimb().joint, null);
        float[] positions = new float[mesh.getVertexCount() * 3];
        float[] uvs = new float[mesh.getVertexCount() * 2];

        mesh.deform(group.createDeformer(false), positions, new float[positions.length], uvs);

        for (int i = 0; i < mesh.getVertexCount(); i += 3)
        {
            Vector3f[] points = new Vector3f[3];
            Vector2f[] coordinates = new Vector2f[3];

            for (int j = 0; j < 3; j++)
            {
                int vertex = i + j;

                points[j] = transform.transformPosition(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2], new Vector3f());
                coordinates[j] = new Vector2f(uvs[vertex * 2], uvs[vertex * 2 + 1]);
            }

            triangles.add(triangle(points[0], coordinates[0], points[1], coordinates[1], points[2], coordinates[2], material).withBone(group.id));
        }
    }

    /** The transform of a group at rest, the one the renderer of cubes applies before any pose. */
    private static Matrix4f restGroupMatrix(ModelGroup group, Map<ModelGroup, ModelGroup> parentByGroup)
    {
        List<ModelGroup> chain = new ArrayList<>();
        ModelGroup cursor = group;

        while (cursor != null)
        {
            chain.add(cursor);
            cursor = parentByGroup.get(cursor);
        }

        Matrix4f matrix = new Matrix4f();

        for (int i = chain.size() - 1; i >= 0; i--)
        {
            Matrix4f bend = chain.get(i).createParentBendMatrix(false);

            if (bend != null)
            {
                matrix.mul(bend);
            }

            Transform initial = chain.get(i).initial;
            Vector3f translate = initial.translate;
            Vector3f pivot = initial.pivot;

            matrix.translate(-(translate.x - pivot.x) / 16F, (translate.y - pivot.y) / 16F, (translate.z - pivot.z) / 16F);
            matrix.translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F);
            matrix.rotate(initial.createRotationDegrees());
            matrix.scale(initial.scale);
            matrix.translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
        }

        return matrix;
    }

    private static Vector3f transformMeshVertex(Matrix4f matrix, Vector3f rawVertex, Vector3f origin)
    {
        return matrix.transformPosition(rawVertex.x / 16F + origin.x, rawVertex.y / 16F + origin.y, rawVertex.z / 16F + origin.z, new Vector3f());
    }

    private static void extractBobjModel(BOBJModel bobjModel, List<SurfaceTriangle> triangles)
    {
        BOBJLoader.CompiledData mesh = bobjModel.getMeshData();

        if (mesh == null || mesh.posData == null || mesh.texData == null)
        {
            return;
        }

        float[] pos = mesh.posData;
        float[] tex = mesh.texData;
        int triangleCount = Math.min(pos.length / 3, tex.length / 2) / 3;
        String[] names = boneNames(bobjModel);

        for (int i = 0; i < triangleCount; i++)
        {
            int v0 = i * 3;
            int v1 = v0 + 1;
            int v2 = v0 + 2;

            triangles.add(new SurfaceTriangle(
                -pos[v0 * 3], pos[v0 * 3 + 1], -pos[v0 * 3 + 2], tex[v0 * 2], tex[v0 * 2 + 1],
                -pos[v1 * 3], pos[v1 * 3 + 1], -pos[v1 * 3 + 2], tex[v1 * 2], tex[v1 * 2 + 1],
                -pos[v2 * 3], pos[v2 * 3 + 1], -pos[v2 * 3 + 2], tex[v2 * 2], tex[v2 * 2 + 1],
                ""
            ).withSkin(skinOf(mesh, names, v0)));
        }
    }

    /** The names of the bones of a BOBJ by the index the weights of the mesh use. */
    private static String[] boneNames(BOBJModel model)
    {
        int size = 0;

        for (BOBJBone bone : model.getArmature().orderedBones)
        {
            size = Math.max(size, bone.index + 1);
        }

        String[] names = new String[size];

        for (BOBJBone bone : model.getArmature().orderedBones)
        {
            names[bone.index] = bone.name;
        }

        return names;
    }

    /** @return the influences of the three corners of the face that starts at a vertex, or {@code null} when no bone moves it */
    private static Skin skinOf(BOBJLoader.CompiledData mesh, String[] names, int firstVertex)
    {
        if (mesh.boneIndexData == null || mesh.weightData == null)
        {
            return null;
        }

        String[] bones = new String[3 * Skin.SLOTS];
        float[] weights = new float[3 * Skin.SLOTS];
        boolean any = false;

        for (int corner = 0; corner < 3; corner++)
        {
            for (int slot = 0; slot < Skin.SLOTS; slot++)
            {
                int source = (firstVertex + corner) * Skin.SLOTS + slot;
                int bone = source < mesh.boneIndexData.length ? mesh.boneIndexData[source] : -1;

                if (source < mesh.weightData.length && mesh.weightData[source] > 0F && bone >= 0 && bone < names.length && names[bone] != null)
                {
                    bones[corner * Skin.SLOTS + slot] = names[bone];
                    weights[corner * Skin.SLOTS + slot] = mesh.weightData[source];
                    any = true;
                }
            }
        }

        return any ? new Skin(bones, weights) : null;
    }

    /** Every part of a scene (glTF, FBX...) placed by the nodes and the skins at rest, with the name of its material. */
    private static void extractSceneModel(SceneModel model, List<SurfaceTriangle> triangles)
    {
        ModelScene scene = model.getScene();
        Matrix4f[] nodes = new Matrix4f[scene.nodes().size()];
        String[] nodeBones = new String[nodes.length];

        for (int i = 0; i < nodes.length; i++)
        {
            nodeMatrix(scene, nodes, i);
            nodeBones[i] = model.getNodeBoneName(i);
        }

        for (ModelScene.Primitive primitive : scene.primitives())
        {
            String material = primitive.material() < 0 ? "" : model.getSceneMaterialName(primitive.material());
            Matrix4f[] joints = jointsOf(scene, primitive, nodes);
            int[] indices = primitive.indices();
            float[] uv = primitive.uv();

            for (int i = 0; i + 2 < indices.length; i += 3)
            {
                int a = indices[i];
                int b = indices[i + 1];
                int c = indices[i + 2];

                triangles.add(triangle(
                    restVertex(primitive, nodes, joints, a), new Vector2f(uv[a * 2], uv[a * 2 + 1]),
                    restVertex(primitive, nodes, joints, b), new Vector2f(uv[b * 2], uv[b * 2 + 1]),
                    restVertex(primitive, nodes, joints, c), new Vector2f(uv[c * 2], uv[c * 2 + 1]),
                    material
                ).withSkin(sceneSkin(scene, primitive, nodeBones, a, b, c)));
            }
        }
    }

    /**
     * What moves the three corners of a face of a scene: the bones of the joints that skin them, or the bone of the node that
     * carries the mesh when nothing does. The weights add up to one, as the rest vertex takes them.
     */
    private static Skin sceneSkin(ModelScene scene, ModelScene.Primitive primitive, String[] nodeBones, int... vertices)
    {
        String[] bones = new String[3 * Skin.SLOTS];
        float[] weights = new float[3 * Skin.SLOTS];
        int[] skinJoints = primitive.skin() < 0 ? null : scene.skins().get(primitive.skin()).joints();

        for (int corner = 0; corner < 3; corner++)
        {
            float total = 0F;

            for (int slot = 0; skinJoints != null && slot < Skin.SLOTS; slot++)
            {
                total += Math.max(0F, primitive.weights()[vertices[corner] * 4 + slot]);
            }

            if (total <= 0F)
            {
                bones[corner * Skin.SLOTS] = nodeBones[primitive.node()];
                weights[corner * Skin.SLOTS] = 1F;

                continue;
            }

            for (int slot = 0; slot < Skin.SLOTS; slot++)
            {
                float weight = primitive.weights()[vertices[corner] * 4 + slot];

                if (weight > 0F)
                {
                    bones[corner * Skin.SLOTS + slot] = nodeBones[skinJoints[primitive.joints()[vertices[corner] * 4 + slot]]];
                    weights[corner * Skin.SLOTS + slot] = weight / total;
                }
            }
        }

        return new Skin(bones, weights);
    }

    private static Matrix4f nodeMatrix(ModelScene scene, Matrix4f[] nodes, int node)
    {
        if (nodes[node] == null)
        {
            ModelScene.Node definition = scene.nodes().get(node);
            Matrix4f parent = definition.parent() < 0 ? new Matrix4f() : new Matrix4f(nodeMatrix(scene, nodes, definition.parent()));

            nodes[node] = parent.mul(definition.local());
        }

        return nodes[node];
    }

    private static Matrix4f[] jointsOf(ModelScene scene, ModelScene.Primitive primitive, Matrix4f[] nodes)
    {
        if (primitive.skin() < 0)
        {
            return null;
        }

        ModelScene.Skin skin = scene.skins().get(primitive.skin());
        Matrix4f[] joints = new Matrix4f[skin.joints().length];

        for (int i = 0; i < joints.length; i++)
        {
            joints[i] = new Matrix4f(nodes[skin.joints()[i]]).mul(skin.inverseBind()[i]);
        }

        return joints;
    }

    private static Vector3f restVertex(ModelScene.Primitive primitive, Matrix4f[] nodes, Matrix4f[] joints, int vertex)
    {
        Vector3f source = new Vector3f(primitive.positions()[vertex * 3], primitive.positions()[vertex * 3 + 1], primitive.positions()[vertex * 3 + 2]);
        Vector3f result = new Vector3f();
        float total = 0F;

        for (int slot = 0; joints != null && slot < 4; slot++)
        {
            float weight = primitive.weights()[vertex * 4 + slot];

            if (weight > 0F)
            {
                result.add(joints[primitive.joints()[vertex * 4 + slot]].transformPosition(source, new Vector3f()).mul(weight));
                total += weight;
            }
        }

        if (total > 0F)
        {
            result.div(total);
        }
        else
        {
            nodes[primitive.node()].transformPosition(source, result);
        }

        /* A scene is drawn a half turn away from its file */
        return result.set(-result.x, result.y, -result.z);
    }

    private static SurfaceTriangle triangle(Vector3f p0, Vector2f uv0, Vector3f p1, Vector2f uv1, Vector3f p2, Vector2f uv2, String material)
    {
        return new SurfaceTriangle(
            p0.x, p0.y, p0.z, uv0.x, uv0.y,
            p1.x, p1.y, p1.z, uv1.x, uv1.y,
            p2.x, p2.y, p2.z, uv2.x, uv2.y,
            material
        );
    }
}
