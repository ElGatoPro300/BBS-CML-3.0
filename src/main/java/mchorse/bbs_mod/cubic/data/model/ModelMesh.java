package mchorse.bbs_mod.cubic.data.model;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

public class ModelMesh implements IMapSerializable
{
    public String material = "";
    public Vector3f origin = new Vector3f();
    public Vector3f rotate = new Vector3f();
    public ModelData baseData = new ModelData();
    public Map<String, ModelData> data = new HashMap<>();

    private static void shift(Vector3f vector, Vector3f initial, Vector3f current, float x)
    {
        /* final = temporary + lerp(initial, current, x) - initial */
        vector.x = vector.x + Lerps.lerp(initial.x, current.x, x) - initial.x;
        vector.y = vector.y + Lerps.lerp(initial.y, current.y, x) - initial.y;
        vector.z = vector.z + Lerps.lerp(initial.z, current.z, x) - initial.z;
    }

    private static void shift(Vector2f vector, Vector2f initial, Vector2f current, float x)
    {
        vector.x = vector.x + Lerps.lerp(initial.x, current.x, x) - initial.x;
        vector.y = vector.y + Lerps.lerp(initial.y, current.y, x) - initial.y;
    }

    /** Reads a vertex as the shape keys leave it ({@code keys} may be {@code null}). */
    public void readVertex(int index, ShapeKeys keys, Vector3f vertex, Vector3f normal, Vector2f uv)
    {
        vertex.set(this.baseData.vertices.get(index));
        normal.set(this.baseData.normals.get(index));
        uv.set(this.baseData.uvs.get(index));

        if (keys == null)
        {
            return;
        }

        for (Map.Entry<String, Float> entry : keys.shapeKeys.entrySet())
        {
            ModelData data = this.data.get(entry.getKey());

            if (data != null)
            {
                shift(vertex, this.baseData.vertices.get(index), data.vertices.get(index), entry.getValue());
                shift(normal, this.baseData.normals.get(index), data.normals.get(index), entry.getValue());
                shift(uv, this.baseData.uvs.get(index), data.uvs.get(index), entry.getValue());
            }
        }
    }

    @Override
    public void fromData(MapType data)
    {
        this.baseData.clear();
        this.material = data.getString("material");
        this.data.clear();

        this.origin.set(DataStorageUtils.vector3fFromData(data.getList("origin"), this.origin));
        this.rotate.set(DataStorageUtils.vector3fFromData(data.getList("rotate"), this.rotate));

        ListType vertices = data.getList("vertices");
        ListType uvs = data.getList("uvs");
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();

        if (vertices.size() / 3 == uvs.size() / 2)
        {
            for (int i = 0, c = vertices.size() / 3; i < c; i++)
            {
                int indexV = i * 3;
                int indexU = i * 2;

                this.baseData.vertices.add(new Vector3f(vertices.getFloat(indexV), vertices.getFloat(indexV + 1), vertices.getFloat(indexV + 2)).add(this.origin));
                this.baseData.uvs.add(new Vector2f(uvs.getFloat(indexU), uvs.getFloat(indexU + 1)));
            }

            for (int i = 0, c = this.baseData.vertices.size() / 3; i < c; i++)
            {
                Vector3f p1 = this.baseData.vertices.get(i * 3);
                Vector3f p2 = this.baseData.vertices.get(i * 3 + 1);
                Vector3f p3 = this.baseData.vertices.get(i * 3 + 2);
                Vector3f normal = new Vector3f();

                a.set(p2).sub(p1);
                b.set(p3).sub(p1);

                a.cross(b, normal);
                normal.normalize();

                this.baseData.normals.add(normal);
                this.baseData.normals.add(normal);
                this.baseData.normals.add(normal);
            }
        }
    }

    @Override
    public void toData(MapType data)
    {
        ListType vertices = new ListType();
        ListType uvs = new ListType();

        for (Vector3f v : this.baseData.vertices)
        {
            /* They are read from the origin of the mesh */
            vertices.addFloat(v.x - this.origin.x);
            vertices.addFloat(v.y - this.origin.y);
            vertices.addFloat(v.z - this.origin.z);
        }

        for (Vector2f v : this.baseData.uvs)
        {
            uvs.addFloat(v.x);
            uvs.addFloat(v.y);
        }

        data.put("origin", DataStorageUtils.vector3fToData(this.origin));
        if (!this.material.isEmpty()) data.putString("material", this.material);
        data.put("rotate", DataStorageUtils.vector3fToData(this.rotate));
        data.put("vertices", vertices);
        data.put("uvs", uvs);
    }
}
