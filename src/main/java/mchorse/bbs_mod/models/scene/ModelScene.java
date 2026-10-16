package mchorse.bbs_mod.models.scene;

import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;

/** Format-neutral scene data. Times are seconds; geometry and transforms are metres. */
public record ModelScene(List<Node> nodes, List<Primitive> primitives, List<Skin> skins,
                         List<Material> materials, List<Clip> clips)
{
    public record Node(String name, int parent, Matrix4f local, float[] weights) {}

    public record Primitive(int node, int skin, int material, float[] positions, float[] normals,
                            float[] uv, int[] indices, int[] joints, float[] weights,
                            Map<String, Morph> morphs) {}

    public record Morph(float[] positions, float[] normals) {}

    public record Skin(int[] joints, Matrix4f[] inverseBind) {}

    public record Material(String name, byte[] baseColorImage, byte[] normalImage,
                           byte[] metallicRoughnessImage, float[] color, boolean doubleSided,
                           String alphaMode, float alphaCutoff, float metallicFactor, float roughnessFactor) {}

    public record Clip(String name, List<Track> tracks, float duration) {}

    public record Track(int node, String path, String interpolation, float[] times,
                        float[] values, int components) {}
}
