package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ModelBindingGeometry
{
    public record SurfaceTriangle(
        float x0, float y0, float z0, float u0, float v0,
        float x1, float y1, float z1, float u1, float v1,
        float x2, float y2, float z2, float u2, float v2
    )
    {}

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

        public float denormalizeX(float nx)
        {
            return this.minX + clamp01(nx) * this.extentX;
        }

        public float denormalizeY(float ny)
        {
            return this.minY + clamp01(ny) * this.extentY;
        }

        public float denormalizeZ(float nz)
        {
            return this.minZ + clamp01(nz) * this.extentZ;
        }

        private static float clamp01(float value)
        {
            return Math.max(0F, Math.min(1F, value));
        }
    }

    public record ExtractedGeometry(List<SurfaceTriangle> triangles, Bounds bounds)
    {}

    private static final float DEG_TO_RAD = (float) (Math.PI / 180D);
    private static final Map<Object, ExtractedGeometry> GEOMETRY_CACHE = new IdentityHashMap<>();

    private ModelBindingGeometry()
    {}

    public static synchronized void clearCache()
    {
        GEOMETRY_CACHE.clear();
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
            extractCubicModel(cubicModel, triangles);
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

    private static void extractCubicModel(Model model, List<SurfaceTriangle> triangles)
    {
        Map<ModelGroup, ModelGroup> parentByGroup = new HashMap<>();

        for (ModelGroup group : model.getAllGroups())
        {
            for (ModelGroup child : group.children)
            {
                parentByGroup.put(child, group);
            }
        }

        for (ModelGroup group : model.getAllGroups())
        {
            if (!group.visible)
            {
                continue;
            }

            Matrix4f groupTransform = buildGroupBindingMatrix(group, parentByGroup);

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

                    Vector3f p0 = transformPoint(cubeMatrix, v0.vertex);
                    Vector3f p1 = transformPoint(cubeMatrix, v1.vertex);
                    Vector3f p2 = transformPoint(cubeMatrix, v2.vertex);
                    Vector3f p3 = transformPoint(cubeMatrix, v3.vertex);

                    triangles.add(new SurfaceTriangle(
                        p0.x, p0.y, p0.z, v0.uv.x, v0.uv.y,
                        p1.x, p1.y, p1.z, v1.uv.x, v1.uv.y,
                        p2.x, p2.y, p2.z, v2.uv.x, v2.uv.y
                    ));
                    triangles.add(new SurfaceTriangle(
                        p2.x, p2.y, p2.z, v2.uv.x, v2.uv.y,
                        p3.x, p3.y, p3.z, v3.uv.x, v3.uv.y,
                        p0.x, p0.y, p0.z, v0.uv.x, v0.uv.y
                    ));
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
                        p2.x, p2.y, p2.z, uv2.x, 1F - uv2.y
                    ));
                }
            }
        }
    }

    private static Matrix4f buildGroupBindingMatrix(ModelGroup group, Map<ModelGroup, ModelGroup> parentByGroup)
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
            ModelGroup current = chain.get(i);
            Vector3f translate = new Vector3f(current.initial.translate).div(16F);

            matrix.translate(translate);
            matrix.rotateZ(current.initial.rotate.z * DEG_TO_RAD);
            matrix.rotateY(current.initial.rotate.y * DEG_TO_RAD);
            matrix.rotateX(current.initial.rotate.x * DEG_TO_RAD);
            matrix.scale(current.initial.scale);
            matrix.translate(-translate.x, -translate.y, -translate.z);
        }

        return matrix;
    }

    private static Vector3f transformPoint(Matrix4f matrix, Vector3f point)
    {
        Vector4f v = new Vector4f(point.x, point.y, point.z, 1F);
        matrix.transform(v);

        return new Vector3f(v.x, v.y, v.z);
    }

    private static Vector3f transformMeshVertex(Matrix4f matrix, Vector3f rawVertex, Vector3f origin)
    {
        float vx = rawVertex.x / 16F + origin.x;
        float vy = rawVertex.y / 16F + origin.y;
        float vz = rawVertex.z / 16F + origin.z;
        Vector4f v = new Vector4f(vx, vy, vz, 1F);

        matrix.transform(v);

        return new Vector3f(v.x, v.y, v.z);
    }

    private static void extractBobjModel(BOBJModel bobjModel, List<SurfaceTriangle> triangles)
    {
        BOBJLoader.CompiledData mesh = bobjModel.getMeshData();

        if (mesh == null)
        {
            return;
        }

        float[] pos = mesh.posData;
        float[] tex = mesh.texData;

        if (pos == null || tex == null)
        {
            return;
        }

        int vertexCount = Math.min(pos.length / 3, tex.length / 2);
        int triangleCount = vertexCount / 3;

        for (int i = 0; i < triangleCount; i++)
        {
            int v0 = i * 3;
            int v1 = v0 + 1;
            int v2 = v0 + 2;

            triangles.add(new SurfaceTriangle(
                pos[v0 * 3], pos[v0 * 3 + 1], pos[v0 * 3 + 2], tex[v0 * 2], tex[v0 * 2 + 1],
                pos[v1 * 3], pos[v1 * 3 + 1], pos[v1 * 3 + 2], tex[v1 * 2], tex[v1 * 2 + 1],
                pos[v2 * 3], pos[v2 * 3 + 1], pos[v2 * 3 + 2], tex[v2 * 2], tex[v2 * 2 + 1]
            ));
        }
    }
}
