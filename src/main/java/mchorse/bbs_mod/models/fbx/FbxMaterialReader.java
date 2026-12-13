package mchorse.bbs_mod.models.fbx;

import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneResources;

import org.joml.Vector3f;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/** Resolves source material connections without confusing normal, emission and diffuse images. */
final class FbxMaterialReader
{
    private final FbxConnections graph;
    private final SceneResources resources;
    private final double defaultEmissiveFactor;

    FbxMaterialReader(FbxConnections graph, SceneResources resources, double defaultEmissiveFactor)
    {
        this.graph = graph;
        this.resources = resources;
        this.defaultEmissiveFactor = defaultEmissiveFactor;
    }

    ModelScene.Material read(long id) throws IOException
    {
        FbxDocument.Node material = this.graph.object(id);
        byte[] base = null;
        byte[] normal = null;
        byte[] specular = null;
        byte[] roughness = null;
        byte[] metalness = null;
        byte[] emission = null;
        String basePath = "";

        for (FbxConnections.Edge edge : this.graph.children(id))
        {
            FbxDocument.Node texture = this.graph.object(edge.child());
            if (texture == null || !texture.name().equals("Texture")) continue;
            String slot = edge.property().toLowerCase(Locale.ROOT);

            if (slot.contains("diffuse") || slot.contains("basecolor"))
            {
                base = this.texture(texture);
                basePath = path(texture);
            }
            else if (slot.contains("normal")) normal = this.texture(texture);
            else if (slot.contains("emissive") || slot.contains("emission")) emission = this.texture(texture);
            else if (slot.contains("roughness")) roughness = this.texture(texture);
            else if (slot.contains("metalness") || slot.contains("metallic")) metalness = this.texture(texture);
            else if (slot.contains("specular")) specular = this.texture(texture);
        }

        boolean packed = false;
        if (basePath.lastIndexOf('.') > basePath.lastIndexOf('/'))
        {
            String stem = basePath.substring(0, basePath.lastIndexOf('.'));
            if (normal == null) normal = this.optional(stem + "_n.png");
            if (specular == null)
            {
                specular = this.optional(stem + "_s.png");
                packed = specular != null;
            }
        }

        /* SNB uses the diffuse image directly; FBX's default 0.8 diffuse colour only supplies untextured materials. */
        Vector3f color = base == null ? FbxTransforms.vector(material, "DiffuseColor", 1F) : new Vector3f(1F);
        float opacity = clamp((float) FbxTransforms.scalar(material, "Opacity", 1D - FbxTransforms.scalar(material, "TransparencyFactor", 0D)));
        float metallic = clamp((float) FbxTransforms.scalar(material, "Metalness", FbxTransforms.scalar(material, "Metallic", 0D)));
        float rough = clamp((float) FbxTransforms.scalar(material, "Roughness", 1D));
        float emissiveFactor = Math.max(0F, (float) FbxTransforms.scalar(material, "EmissiveFactor", this.defaultEmissiveFactor));
        Vector3f emissive = (emission == null ? FbxTransforms.vector(material, "EmissiveColor", 0F) : new Vector3f(1F)).mul(emissiveFactor);
        ModelScene.Surface surface = new ModelScene.Surface(specular, packed, roughness, metalness, emission,
            new float[] {emissive.x, emissive.y, emissive.z}, 1F);

        return new ModelScene.Material(FbxTransforms.name(material), base, normal, null,
            new float[] {color.x, color.y, color.z, opacity}, true, "BLEND", 0.5F, metallic, rough, surface);
    }

    private byte[] texture(FbxDocument.Node texture) throws IOException
    {
        String filename = path(texture);

        for (FbxConnections.Edge edge : this.graph.children(texture.id()))
        {
            FbxDocument.Node video = this.graph.object(edge.child());
            if (video == null || !video.name().equals("Video")) continue;
            List<Object> content = video.child("Content").properties();
            if (!content.isEmpty() && content.getFirst() instanceof byte[] bytes && bytes.length > 0) return bytes;
            if (filename.isEmpty()) filename = path(video);
        }

        byte[] bytes = this.optional(filename);
        if (bytes == null && !filename.isBlank()) System.err.println("FBX image unavailable: " + filename);
        return bytes;
    }

    private byte[] optional(String filename) throws IOException
    {
        if (filename.isBlank()) return null;
        filename = filename.replace('\\', '/');

        try
        {
            return this.resources.read(filename);
        }
        catch (IOException exception)
        {
            try
            {
                return this.resources.read(filename.substring(filename.lastIndexOf('/') + 1));
            }
            catch (IOException missing)
            {
                return null;
            }
        }
    }

    private static String path(FbxDocument.Node texture)
    {
        String path = texture.child("RelativeFilename").text(0);
        if (path.isEmpty()) path = texture.child("FileName").text(0);
        if (path.isEmpty()) path = texture.child("Filename").text(0);
        return path;
    }

    private static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
