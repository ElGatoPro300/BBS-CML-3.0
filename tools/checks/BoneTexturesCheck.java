import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.PoseKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.PoseTransformKeyframeFactory;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;
import mchorse.bbs_mod.utils.pose.BoneTextures;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.resources.MultiLink;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Domain regressions for native/imported materials and Pose/Limbs persistence. */
public final class BoneTexturesCheck
{
    public static void main(String[] args) throws Exception
    {
        persistence();
        inheritance();
        triangles();
        imported();
        if (args.length > 0) real(Path.of(args[0]));
        System.out.println("PASS: texture persistence, copy isolation, discrete interpolation, inheritance, dominant triangles, imported UV dimensions and alpha extrusion");
    }

    private static void persistence()
    {
        PoseTransform first = new PoseTransform();
        require(first.isDefault(), "Legacy default");
        first.texture = Link.bbs("textures/a.png");
        first.textureChildren = true;
        require(!first.isDefault(), "Texture-only bone survives sparse poses");
        PoseTransform copy = (PoseTransform) first.copy();
        require(copy.equals(first) && copy.texture != first.texture, "Deep link copy");
        PoseTransformKeyframeFactory limbs = new PoseTransformKeyframeFactory();
        require(limbs.fromData(limbs.toData(first)).equals(first), "Limbs round trip");
        Pose pose = new Pose();
        pose.get("head").copy(first);
        PoseKeyframeFactory poses = new PoseKeyframeFactory();
        require(poses.fromData(poses.toData(pose)).get("head").equals(first), "Pose round trip");
        PoseTransform second = new PoseTransform();
        second.texture = Link.bbs("textures/b.png");
        require(limbs.interpolate(first, first, second, second, Interpolations.LINEAR, 0.99F).texture.equals(first.texture), "No texture blending");
        require(limbs.interpolate(first, first, second, second, Interpolations.LINEAR, 1F).texture.equals(second.texture), "Switch on keyframe");
        Keyframe<PoseTransform> a = new Keyframe<>("a", limbs, 0F, first);
        Keyframe<PoseTransform> b = new Keyframe<>("b", limbs, 10F, second);
        a.curves.getOrCreateTiming().preset(0.1F, 3F, 0.9F, 3F);
        require(limbs.interpolate(a, a, b, b, Interpolations.LINEAR, 0.5F).texture.equals(first.texture), "Timing overshoot cannot switch a texture early");
        Pose another = new Pose();
        another.get("head").copy(second);
        Keyframe<Pose> pa = new Keyframe<>("pa", poses, 0F, pose);
        Keyframe<Pose> pb = new Keyframe<>("pb", poses, 10F, another);
        pa.curves.getOrCreateTiming().preset(0.1F, 3F, 0.9F, 3F);
        require(poses.interpolate(pa, pa, pb, pb, Interpolations.LINEAR, 0.5F).get("head").texture.equals(first.texture), "Pose timing remains discrete");
        copy.fromData(new MapType());
        require(copy.isDefault(), "Old data clears stale override");
        MultiLink multi = new MultiLink(first.texture.toString());
        first.texture = multi;
        copy.copy(first);
        require(copy.texture instanceof MultiLink && copy.texture != multi, "Multiskin deep copy");
        require(limbs.fromData(limbs.toData(first)).equals(first), "Multiskin persistence");
    }

    private static void inheritance()
    {
        Model model = new Model(new MolangParser());
        ModelGroup parent = new ModelGroup("parent");
        ModelGroup child = new ModelGroup("child");
        ModelGroup shape = new ModelGroup("child/shape_0");
        model.topGroups.add(parent);
        parent.children.add(child);
        child.children.add(shape);
        model.initialize();
        Pose pose = new Pose();
        pose.get("parent").texture = Link.bbs("parent.png");
        require(BoneTextures.resolve(model, pose, Map.of()).size() == 1, "Own bone only");
        pose.get("parent").textureChildren = true;
        require(BoneTextures.resolve(model, pose, Map.of()).size() == 3, "Recursive inheritance");
        pose.get("child").texture = Link.bbs("child.png");
        Map<String, Link> resolved = BoneTextures.resolve(model, pose, Map.of(shape.id, child.id));
        require(resolved.get(shape.id).equals(pose.get("child").texture), "Imported shape uses owner override");
        pose.get(shape.id).texture = Link.bbs("shape.png");
        require(BoneTextures.resolve(model, pose, Map.of(shape.id, child.id)).get(shape.id).equals(pose.get(shape.id).texture), "Explicit shape takes priority");
        require(BoneTextures.resolve(model, new Pose(), Map.of()).isEmpty(), "No shared actor state");
    }

    private static void triangles()
    {
        int[] bones = new int[36];
        float[] weights = new float[36];
        for (int v = 0; v < 9; v++)
        {
            bones[v * 4] = v < 6 ? 1 : 2;
            weights[v * 4] = 0.6F;
            bones[v * 4 + 1] = 3;
            weights[v * 4 + 1] = 0.4F;
        }
        require(BoneTextureRanges.compile(bones, weights).equals(List.of(new BoneTextureRanges.Range(0, 6, 1), new BoneTextureRanges.Range(6, 3, 2))), "Contiguous triangle ranges");
        require(weights[0] == 0.6F && bones[0] == 1, "Skin data unchanged");
    }

    private static void imported()
    {
        String source = """
            {"texture":"root.png","texture_size":[16,16],"parts":[{"name":"part","texture":"part.png","texture_size":[32,64],
            "shapes":[{"type":"block","from":[0,0,0],"to":[4,4,4],"uv":[4,4]},
            {"type":"plane","texture":"shape.png","texture_size":[2,2],"from":[0,0,0],"to":[2,2,0],"uv":[0,0],"3d":true}]}]}
            """;
        BufferedImage transparent = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        MineimatorModelReader.Result result = MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8), new MolangParser(), null, Map.of(), name -> transparent);
        require(result.textures().get("part").equals("part.png"), "Part texture");
        require(result.textures().get("part/shape_1").equals("shape.png"), "Shape texture");
        require(result.textureOwners().get("part/shape_1").equals("part"), "Shape owner");
        float uv = result.model().getGroup("part").cubes.getFirst().quads.getFirst().vertices.getFirst().uv.x;
        require(uv >= 12F / 32F && uv <= 16F / 32F, "Part UV uses 32-pixel width");
        require(result.model().getGroup("part/shape_1").cubes.getFirst().quads.size() == 2, "Transparent material generates no extruded contour");
    }

    private static void real(Path path) throws Exception
    {
        MineimatorModelReader.Result result = MineimatorModelReader.read(Files.readAllBytes(path), new MolangParser(), ImageIO.read(path.getParent().resolve("default.png").toFile()), Map.of(), name ->
        {
            try { return ImageIO.read(path.getParent().resolve(name).toFile()); }
            catch (Exception exception) { throw new IllegalStateException(exception); }
        });
        require(new HashSet<>(result.textures().values()).size() == 5, "Mithai retains all five textures");
        System.out.println("PASS: Mithai imports " + result.textures().size() + " groups with five materials");
    }

    private static void require(boolean value, String message)
    {
        if (!value) throw new AssertionError(message);
    }
}
