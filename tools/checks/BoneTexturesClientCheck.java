import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;
import mchorse.bbs_mod.models.scene.ModelScene;
import mchorse.bbs_mod.models.scene.SceneMeshCompiler;
import mchorse.bbs_mod.models.scene.SceneRig;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseTransformKeyframeFactory;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.util.math.MatrixStack;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.stb.STBImageWrite;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Unsaved client fixtures exercise actual CPU, VAO and weighted mesh draws. */
public final class BoneTexturesClientCheck implements BBSAddonMod
{
    private boolean tested;
    private static final Link RED = Link.bbs("__bone_check/red.png");
    private static final Link GREEN = Link.bbs("__bone_check/green.png");
    private static final Link BLUE = Link.bbs("__bone_check/blue.png");

    private static Texture texture(Link link, int color)
    {
        Pixels pixels = Pixels.fromSize(16, 16);
        try
        {
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) pixels.setColor(x, y, new Color().set(color));
            pixels.rewindBuffer();
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            Texture texture = new Texture();
            GlStateManager._bindTexture(texture.id);
            texture.setFilter(GL11.GL_NEAREST);
            texture.uploadTexture(pixels);
            GlStateManager._bindTexture(0);
            BBSModClient.getTextures().textures.put(link, texture);
            return texture;
        }
        finally { pixels.delete(); }
    }

    private static ModelInstance cubic()
    {
        String source = """
            {"texture_size":[16,16],"parts":[
            {"name":"left","shapes":[{"type":"plane","from":[-14,-8,0],"to":[-2,8,0]}]},
            {"name":"right","shapes":[{"type":"plane","from":[2,-8,0],"to":[14,8,0]}]}]}
            """;
        MolangParser parser = new MolangParser();
        ModelInstance instance = new ModelInstance("fixture", MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8), parser, null).model(), new Animations(parser), BLUE);
        instance.model.resetPose();
        instance.materialTextures = Map.of("left", RED, "right", GREEN);
        return instance;
    }

    private static ModelScene scene()
    {
        float[] positions = {-0.9F,-0.5F,0F, -0.1F,-0.5F,0F, -0.5F,0.5F,0F, 0.1F,-0.5F,0F, 0.9F,-0.5F,0F, 0.5F,0.5F,0F};
        int[] joints = new int[24];
        float[] weights = new float[24];
        for (int v = 0; v < 6; v++)
        {
            joints[v * 4] = v < 3 ? 0 : 1;
            weights[v * 4] = 1F;
        }
        ModelScene.Primitive mesh = new ModelScene.Primitive(0, 0, 0, positions, new float[0], new float[12], new int[] {0,1,2,3,4,5}, joints, weights, Map.of());
        ModelScene.Material material = new ModelScene.Material("native", null, null, null, new float[] {1F,1F,1F,1F}, true, "OPAQUE", 0.5F, 0F, 1F);
        return new ModelScene(List.of(new ModelScene.Node("mesh", -1, new Matrix4f(), new float[0]),
            new ModelScene.Node("left", -1, new Matrix4f(), new float[0]), new ModelScene.Node("right", -1, new Matrix4f(), new float[0])),
            List.of(mesh), List.of(new ModelScene.Skin(new int[] {1,2}, new Matrix4f[] {new Matrix4f(), new Matrix4f()})), List.of(material), List.of());
    }

    private static int[] draw(ModelInstance instance, Map<String, Link> overrides, boolean materials, String capture) throws Exception
    {
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(128, 128, true, false);
        try
        {
            framebuffer.setClearColor(0F,0F,0F,0F);
            framebuffer.clear(false);
            framebuffer.beginWrite(true);
            RenderSystem.disableScissor();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1F,1F,1F,1F);
            RenderSystem.setShaderFogStart(1000F);
            RenderSystem.setShaderFogEnd(2000F);
            RenderSystem.setShaderLights(new Vector3f(0F,0F,1F), new Vector3f(0F,0F,1F));
            BBSModClient.getTextures().bindTexture(BLUE);
            int original = RenderSystem.getShaderTexture(0);
            instance.render(new MatrixStack(), () -> BBSShaders.getSurfaceEmission(false), new Color().set(0xffffffff), 0xf000f0, 0, null, null, overrides, materials);
            require(RenderSystem.getShaderTexture(0) == original, "Texture state leaked");
            ByteBuffer pixels = BufferUtils.createByteBuffer(128 * 128 * 4);
            GL11.glReadPixels(0,0,128,128,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixels);
            int[] colors = new int[3];
            for (int index = 0; index < 128 * 128; index++)
            {
                int r = Byte.toUnsignedInt(pixels.get(index * 4));
                int g = Byte.toUnsignedInt(pixels.get(index * 4 + 1));
                int b = Byte.toUnsignedInt(pixels.get(index * 4 + 2));
                if (r > 20 && r > g * 2 && r > b * 2) colors[0]++;
                if (g > 20 && g > r * 2 && g > b * 2) colors[1]++;
                if (b > 20 && b > r * 2 && b > g * 2) colors[2]++;
            }
            if (capture != null)
            {
                Path path = Path.of("../build/multitextures-check/" + capture + ".png");
                Files.createDirectories(path.getParent());
                STBImageWrite.stbi_write_png(path.toString(),128,128,4,pixels,128 * 4);
            }
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
            return colors;
        }
        finally
        {
            framebuffer.delete();
            MinecraftClient.getInstance().getFramebuffer().beginWrite(true);
        }
    }

    private static void check(String suffix) throws Exception
    {
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorter.BY_Z);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();
        Texture white = texture(Link.bbs("__bone_check/white.png"), 0xffffffff);
        Texture clear = texture(Link.bbs("__bone_check/clear.png"), 0x00000000);
        RenderSystem.setShaderTexture(1, clear.id);
        RenderSystem.setShaderTexture(2, white.id);
        ModelInstance cubic = cubic();
        try
        {
            for (int mode = 0; mode < 2; mode++)
            {
                if (mode == 1) cubic.setup();
                int[] original = draw(cubic, Map.of(), true, "cubic-" + mode + suffix);
                require(original[0] > 100 && original[1] > 100, "Native cubic materials: " + List.of(original[0],original[1],original[2]));
                int[] changed = draw(cubic, Map.of("left", BLUE), true, null);
                require(changed[0] == 0 && changed[1] > 100 && changed[2] > 100, "Cubic override");
                require(draw(cubic, Map.of(), true, null)[0] > 100, "Shared asset leaked actor override");
                int[] global = draw(cubic, Map.of(), false, null);
                require(global[0] == 0 && global[1] == 0 && global[2] > 100, "Global texture replacement");
            }
            ModelScene scene = scene();
            SceneModel imported = new SceneModel(scene, List.of(GREEN));
            imported.setup();
            ModelInstance sceneInstance = new ModelInstance("scene", imported, null, BLUE);
            try
            {
                int[] colors = draw(sceneInstance, Map.of("left", RED), true, "scene" + suffix);
                require(colors[0] > 100 && colors[1] > 100, "Scene joint override and native material fallback");
            }
            finally { imported.delete(); }
            SceneRig rig = new SceneRig(scene);
            SceneMeshCompiler.Mesh mesh = SceneMeshCompiler.compile(scene.primitives().getFirst(), scene, rig);
            mesh.data().mesh.armature = rig.armature();
            BOBJModel bobj = new BOBJModel(rig.armature(), mesh.data(), false);
            bobj.setup();
            try
            {
                ModelInstance instance = new ModelInstance("bobj", bobj, null, BLUE);
                int[] colors = draw(instance, Map.of("left", RED, "right", GREEN), true, "bobj" + suffix);
                require(colors[0] > 100 && colors[1] > 100, "BOBJ joint materials");
            }
            finally { bobj.delete(); }
            UIPoseEditor editor = new UIPoseEditor();
            Pose pose = new Pose();
            editor.setPose(pose, "fixture");
            editor.fillGroups(cubic.model, Map.of(), true);
            editor.selectBone("left");
            editor.texture.choose(RED);
            require(RED.equals(pose.get("left").texture), "Pose UI texture callback");
            editor.texture.children.setValue(true);
            editor.texture.children.callback.accept(editor.texture.children);
            require(pose.get("left").textureChildren, "Pose UI child toggle");
            editor.texture.reset.callback.accept(editor.texture.reset);
            require(pose.get("left").texture == null, "Pose UI resets to asset material");
            keyframeControls();
            System.out.println("PASS: client CPU/VAO, native materials, per-bone overrides, actor isolation, weighted BOBJ/scene meshes and Pose controls " + suffix);
        }
        finally
        {
            cubic.delete();
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorter);
        }
    }

    private static void keyframeControls()
    {
        UIKeyframes editor = new UIKeyframes(null);
        KeyframeChannel<PoseTransform> channel = new KeyframeChannel<>("limb", KeyframeFactories.POSE_TRANSFORM);
        channel.insert(0F, new PoseTransform());
        channel.insert(10F, new PoseTransform());
        UIKeyframeSheet sheet = new UIKeyframeSheet("limb", IKey.EMPTY, 0, false, channel, null);
        editor.addSheet(sheet);
        sheet.selection.addAll(List.of(0, 1));
        UIPoseTransformKeyframeFactory controls = new UIPoseTransformKeyframeFactory(channel.get(0), editor);
        controls.texture.choose(RED);
        require(channel.get(0).getValue().texture.equals(RED) && channel.get(1).getValue().texture.equals(RED), "Limbs multi-keyframe edit");
        require(channel.get(0).getValue().texture != channel.get(1).getValue().texture, "Limbs link ownership");
        UIPoseTransformKeyframeFactory reopened = new UIPoseTransformKeyframeFactory(channel.get(0), editor);
        require(reopened.texture.pick.label.get().equals(RED.toString()), "Limbs inspector reopens with saved texture");
        editor.removeAllSheets();
        KeyframeChannel<Pose> poses = new KeyframeChannel<>("pose", KeyframeFactories.POSE);
        poses.insert(0F, new Pose());
        poses.insert(10F, new Pose());
        UIKeyframeSheet poseSheet = new UIKeyframeSheet("pose", IKey.EMPTY, 0, false, poses, null);
        editor.addSheet(poseSheet);
        poseSheet.selection.addAll(List.of(0, 1));
        UIPoseKeyframeFactory.UIPoseFactoryEditor poseEditor = new UIPoseKeyframeFactory.UIPoseFactoryEditor(editor, poses.get(0));
        poseEditor.setPose(poses.get(0).getValue(), "fixture");
        poseEditor.fillGroups(List.of("left", "right"), true);
        poseEditor.selectBone("left");
        poseEditor.texture.choose(GREEN);
        require(poses.get(0).getValue().get("left").texture.equals(GREEN) && poses.get(1).getValue().get("left").texture.equals(GREEN), "Pose multi-keyframe edit");
        ModelForm form = new ModelForm();
        FormProperties tracks = new FormProperties("tracks");
        KeyframeChannel<PoseTransform> track = tracks.registerChannel("pose.bones.left", KeyframeFactories.POSE_TRANSFORM);
        PoseTransform textured = new PoseTransform();
        textured.texture = RED;
        track.insert(0F, textured);
        track.insert(10F, new PoseTransform());
        FormProperties reopenedTracks = new FormProperties("tracks");
        reopenedTracks.fromData(tracks.toData());
        reopenedTracks.applyProperties(form, 0F);
        require(RED.equals(form.pose.get().get("left").texture), "Saved Limbs track applies texture to form");
        reopenedTracks.applyProperties(form, 10F);
        require(form.pose.get().get("left").texture == null, "Neutral frame restores form texture");
        System.out.println("PASS: Pose and Limbs keyframe controls, multi-selection and inspector rebuild");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null) return;
            this.tested = true;
            boolean shaders = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            try
            {
                BBSModClient.getTextures().getError();
                texture(RED, 0xffff0000);
                texture(GREEN, 0xff00ff00);
                texture(BLUE, 0xff0000ff);
                check("-plain");
                Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getPipelineManager().destroyPipeline();
                Iris.loadShaderpack();
                Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline unavailable");
                check("-shaders");
                ModelManager models = new ModelManager(BBSModClient.getModels().provider);
                ModelInstance real = models.loadModel("emoticons/mineimator/By ZeroPixel");
                require(real != null && new HashSet<>(real.materialTextures.values()).size() == 5, "Mithai loader retains five material assets");
                System.out.println("PASS: actual Mithai loader resolves all five texture assets");
                real.delete();
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: bone textures client regression");
                error.printStackTrace();
            }
            finally
            {
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(shaders);
                client.scheduleStop();
            }
        }));
    }

    private static void require(boolean value, String message)
    {
        if (!value) throw new AssertionError(message);
    }
}
