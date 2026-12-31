package mchorse.bbs_mod.cubic.data.model;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class ModelQuad
{
    public List<ModelVertex> vertices = new ArrayList<>();
    public Vector3f normal = new Vector3f();

    public ModelQuad normal(float x, float y, float z)
    {
        this.normal.set(x, y, z);

        return this;
    }

    /** @return where the surface faces at one of its corners. It is read and never changed */
    public Vector3f normalOf(ModelVertex vertex)
    {
        return vertex.normal == null ? this.normal : vertex.normal;
    }

    public ModelQuad vertex(float x, float y, float z, float u, float v)
    {
        ModelVertex vertex = new ModelVertex();

        vertex.vertex.set(x, y, z);
        vertex.uv.set(u, v);
        this.vertices.add(vertex);

        return this;
    }
}
