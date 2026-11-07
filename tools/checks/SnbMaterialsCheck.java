import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.animation.EmoticonRetargeter;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.models.fbx.FbxSceneReader;
import mchorse.bbs_mod.models.gltf.GltfSceneReader;
import mchorse.bbs_mod.models.scene.MixamoRetargeter;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneImportPlan;
import mchorse.bbs_mod.models.scene.SceneMaterialImages;
import mchorse.bbs_mod.models.scene.SceneShading;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.interps.Interpolations;

import org.joml.Matrix4f;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Source-slot regressions exercise the actual readers and encoders, not textual implementation checks. */
public class SnbMaterialsCheck
{
    public static void main(String[] args) throws Exception
    {
        values();
        maps();
        gltf();
        fbx();
        dependencies();
        smoothing();
        retarget();
        legacyAxes();
        stockAxes();
        System.out.println("PASS: SNB material persistence/isolation, FBX slots, diffuse factors, emission/specular encoding, companions, smooth seams and Mixamo retargeting");
    }

    private static void values()
    {
        ValueMaterials a = new ValueMaterials("materials");
        String name = "body/metal:skin";
        a.ensure(name).texture.set(Link.assets("a.png"));
        a.ensure(name).normal.set(0.5F);
        a.ensure(name).normal.setRuntimeValue(2F);
        ValueMaterials b = new ValueMaterials("materials");
        b.copy(a);
        require(b.material(name).normal.get() == 0.5F, "Runtime intensity was persisted");
        b.material(name).texture.set(Link.assets("b.png"));
        require(a.material(name).texture.get().path.equals("a.png"), "Material choices leaked between forms");
        require(ValueMaterials.name(ValueMaterials.key(name)).equals(name), "Material path encoding");
        ValueGroup root = new ValueGroup("root");
        ValueGroup branch = new ValueGroup("branch");
        root.add(branch);
        branch.add(a);
        String relative = "branch/materials/" + ValueMaterials.key(name) + "/pbr_normal_intensity";
        require(root.getRecursively(new DataPath(relative)) == a.material(name).normal, "Relative nested path stops before leaf");
        require(root.getRecursively(new DataPath("root/" + relative)) == a.material(name).normal, "Absolute nested path");
        require(a.getRecursively(new DataPath("root/" + relative)) == a.material(name).normal, "Absolute path from nested group");
        require(a.getRecursively(new DataPath(ValueMaterials.key(name) + "/pbr_normal_intensity")) == a.material(name).normal, "Relative path from nested group");

    }

    private static byte[] image(int color) throws Exception
    {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, color);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static int pixel(byte[] bytes) throws Exception
    {
        return ImageIO.read(new ByteArrayInputStream(bytes)).getRGB(0, 0);
    }

    private static void maps() throws Exception
    {
        ModelScene.Surface surface = new ModelScene.Surface(image(0xFF804020), true, null, null,
            image(0xFF008000), new float[] {1F, 1F, 1F}, 1F);
        ModelScene.Material material = new ModelScene.Material("fixture", image(0xFF804020), image(0xFF8080FF), null,
            new float[] {1F, 1F, 1F, 1F}, true, "OPAQUE", 0.5F, 0F, 1F, surface);
        int encoded = pixel(SceneMaterialImages.specular(material));
        require((encoded & 0xFFFFFF) == 0x804020, "Packed specular channels were changed");
        require((encoded >>> 24) == 128, "Emissive image was discarded or packed into the wrong channel");
        require(pixel(SceneMaterialImages.baseColor(material)) == 0xFF804020, "Texture colour was tinted");
        int normal = pixel(SceneMaterialImages.normal(material, 0F));
        require((normal & 0xFFFFFF) == 0x8080FF, "Neutral normal intensity");
        ModelScene.Material packed = new ModelScene.Material("packed", null, image(0x7F908055), null,
            new float[]{1F,1F,1F,1F}, true, "OPAQUE", 0.5F, 0F, 1F);
        require((pixel(SceneMaterialImages.normal(packed, 0.5F)) & 0xFF0000FF) == 0x7F000055, "Normal map AO/height channels lost");

    }

    private static void gltf() throws Exception
    {
        byte[] source = ("{\"asset\":{\"version\":\"2.0\"},\"extensionsRequired\":[\"KHR_materials_emissive_strength\"],"
            + "\"materials\":[{\"emissiveFactor\":[0.1,0.2,0.3],\"extensions\":{\"KHR_materials_emissive_strength\":{\"emissiveStrength\":2}}}]}").getBytes(StandardCharsets.UTF_8);
        float[] emission = GltfSceneReader.read(source, name -> null).materials().getFirst().surface().emission();
        require(Math.abs(emission[0] - 0.2F) < 0.0001F && Math.abs(emission[2] - 0.6F) < 0.0001F, "glTF emissive strength ignored");
    }

    private static void fbx() throws Exception
    {
        String source = """
            Objects: {
              Material: 1, "Material::body", "" {
                Properties70: { P: "DiffuseColor", "Color", "", "A", 0.8, 0.8, 0.8 }
              }
              Texture: 2, "Texture::base", "" { RelativeFilename: "body.png" }
              Texture: 3, "Texture::normal", "" { RelativeFilename: "normal.png" }
              Texture: 4, "Texture::emission", "" { RelativeFilename: "emission.png" }
              Texture: 5, "Texture::specular", "" { RelativeFilename: "specular.png" }
            }
            Connections: {
              C: "OP", 2, 1, "DiffuseColor"
              C: "OP", 3, 1, "NormalMap"
              C: "OP", 4, 1, "EmissiveColor"
              C: "OP", 5, 1, "SpecularColor"
            }
            """;
        Map<String, byte[]> images = Map.of("body.png", image(0xFFFF0000), "normal.png", image(0xFF8080FF),
            "emission.png", image(0xFF00FF00), "specular.png", image(0xFF404040));
        ModelScene.Material material = FbxSceneReader.read(source.getBytes(StandardCharsets.UTF_8), path -> images.get(path)).materials().getFirst();
        require(pixel(material.baseColorImage()) == 0xFFFF0000 && material.color()[0] == 1F, "Textured FBX applies the default grey tint");
        require(pixel(material.normalImage()) == 0xFF8080FF, "FBX normal slot");
        require(pixel(material.surface().emissiveImage()) == 0xFF00FF00, "FBX emission slot");
        require(pixel(material.surface().specularImage()) == 0xFF404040, "FBX specular slot");
    }

    private static void dependencies() throws Exception
    {
        Path folder = Files.createTempDirectory("bbs-snb-materials-");
        Files.write(folder.resolve("base.png"), image(0xFFFFFFFF));
        Files.write(folder.resolve("base_n.png"), image(0xFF8080FF));
        Files.write(folder.resolve("base_s.png"), image(0xFF000000));
        Path source = folder.resolve("scene.gltf");
        Files.writeString(source, """
            {"asset":{"version":"2.0"},"images":[{"uri":"base.png"}],"textures":[{"source":0}],
            "materials":[{"pbrMetallicRoughness":{"baseColorTexture":{"index":0}}}]}
            """);
        SceneImportPlan plan = SceneImportPlan.collect(source);
        require(plan.files().contains(folder.resolve("base_n.png")) && plan.files().contains(folder.resolve("base_s.png")), "Import lost PBR companion images");
    }

    private static void smoothing()
    {
        float[] a = {0F,0F,0F, 1F,0F,0F, 0F,1F,0F};
        float[] b = {0F,0F,0F, 0F,1F,0F, 0F,0F,1F};
        List<ModelScene.Primitive> primitives = new ArrayList<>();
        for (float[] positions : List.of(a, b)) primitives.add(new ModelScene.Primitive(0,-1,primitives.size(),positions,new float[0],new float[6],new int[]{0,1,2},new int[12],new float[12],Map.of()));
        ModelScene scene = new ModelScene(List.of(new ModelScene.Node("mesh",-1,new Matrix4f(),new float[0])),primitives,List.of(),List.of(),List.of());
        ModelScene smooth = SceneShading.smooth(scene);
        float[] first = smooth.primitives().get(0).normals();
        float[] second = smooth.primitives().get(1).normals();
        require(Math.abs(first[0] - 0.70710677F) < 0.001F && first[0] == second[0] && first[2] == second[2], "Material seam was not smoothed");
    }

    private static void retarget()
    {
        ModelScene.Node hips = new ModelScene.Node("mixamorig:Hips", -1, new Matrix4f().translation(0F, 1F, 0F), new float[0]);
        ModelScene.Track track = new ModelScene.Track(0,"translation","LINEAR",new float[]{0F,1F},new float[]{0F,1F,0F,1F,1F,0F},3);
        ModelScene scene = new ModelScene(List.of(hips),List.of(),List.of(),List.of(),List.of(new ModelScene.Clip("walk",List.of(track),1F)));
        Animation animation = MixamoRetargeter.convert("walk", scene, new MolangParser());
        require(animation != null && animation.parts.size() == 13, "Mixamo target channels missing");
        require(animation.parts.get("body").x.getKeyframes().size() == 21, "Mixamo time sampling");
    }

    private static void stockAxes()
    {
        BOBJArmature source = new BOBJArmature("source");
        BOBJArmature target = new BOBJArmature("target");
        source.addBone(new BOBJBone(0, "body", "", new Matrix4f().rotateY((float) Math.PI / 2F)));
        target.addBone(new BOBJBone(0, "body", "", new Matrix4f()));
        Animation animation = new Animation("walk", new MolangParser());
        AnimationPart part = new AnimationPart(animation.parser);
        part.x.insert(0F, new MolangValue(animation.parser, new Constant(2D)));
        animation.parts.put("body", part);
        Animation converted = EmoticonRetargeter.convert(animation, source, target);
        require(converted.parts.get("body").z.get(0).getValue().get() == -2D, "Stock Emoticons bind axes not retargeted");
        require(part.x.get(0).getValue().get() == 2D, "Stock source animation mutated");
    }

    private static void legacyAxes()
    {
        AnimationPart part = new AnimationPart(new MolangParser());
        part.fromData(DataToString.mapFromString("{\"rx\":{\"keyframes\":[{\"tick\":10,\"value\":0.5,\"lx\":3,\"ry\":2,\"duration\":4,\"interp\":\"step\"}]}}"));
        require(part.rx.getKeyframes().size() == 1 && part.rx.get(0).getTick() == 10F && part.rx.get(0).getValue().get() == 0.5D, "Legacy animation axis missing");
        require(part.rx.get(0).lx == 3F && part.rx.get(0).ry == 2F, "Legacy animation handles lost");
        MapType saved = new MapType();
        part.toData(saved);
        AnimationPart reopened = new AnimationPart(new MolangParser());
        reopened.fromData(saved);
        require(reopened.rx.getKeyframes().size() == 1 && reopened.rx.get(0).getValue().get() == 0.5D, "Legacy animation save/reload lost its axis: " + DataToString.toString(saved));
        require(reopened.rx.get(0).lx == 3F && reopened.rx.get(0).ry == 2F, "Legacy animation save/reload lost B?zier handles");
        require(reopened.rx.get(0).getDuration() == 4F && reopened.rx.get(0).getInterpolation().getInterp() == Interpolations.STEP,
            "Legacy animation save/reload lost timing or interpolation");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
