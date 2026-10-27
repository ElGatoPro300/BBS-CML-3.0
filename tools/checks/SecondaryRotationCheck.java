import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UITransformKeyframeFactory;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.lang.reflect.Method;

/** Domain composition checks and isolated UI/render integration; no user documents are written. */
public final class SecondaryRotationCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static void rotation(Quaternionf actual, Quaternionf expected, String message)
    {
        require(Math.abs(Math.abs(actual.dot(expected)) - 1F) < 0.0001F, message);
    }

    public static void main(String[] args)
    {
        Transform a = new Transform();
        a.rotate.set(0.3F, -0.5F, 0.7F);
        a.rotate2.set(-0.9F, 0.4F, 1.1F);
        a.translate.set(2F, -3F, 4F);
        a.scale.set(2F, 3F, 0.5F);
        a.pivot.set(1F, 2F, 3F);
        Matrix4f expected = new Matrix4f().translate(a.translate).translate(a.pivot)
            .rotateZYX(a.rotate.z, a.rotate.y, a.rotate.x).rotateZYX(a.rotate2.z, a.rotate2.y, a.rotate2.x)
            .scale(a.scale).translate(-a.pivot.x, -a.pivot.y, -a.pivot.z);
        require(a.createMatrix().equals(expected, 0.00001F), "Second rotation composition or pivot order changed");
        Transform restored = new Transform();
        restored.fromData(a.toData());
        require(restored.equals(a) && restored.contentHash() == a.contentHash(), "Second rotation did not serialize");
        Transform b = a.copy();
        require(b.equals(a), "Copy lost second rotation");
        b.rotate2.x += 1F;
        require(!b.equals(a) && b.contentHash() != a.contentHash(), "Cache identity ignored second rotation");
        Quaternionf combined = a.createRotation();
        a.setModeQuaternion();
        rotation(a.createRotation(), combined, "Quaternion mode doubled or lost second rotation");
        a.setModeEuler();
        rotation(a.createRotation(), combined, "Euler mode lost second rotation");
        MapType legacy = DataParser.parse("{\"r\":[0.3,-0.5,0.7],\"r2\":[-0.9,0.4,1.1]}").asMap();
        restored.fromData(legacy);
        rotation(restored.createRotation(), combined, "Legacy second rotation changed orientation");
        require(restored.rotate2.x == -0.9F && restored.rotate.x == 0.3F, "Legacy rows were folded together");
        Transform start = new Transform();
        Transform end = new Transform();
        end.rotate.set(0.6F, 0.2F, -0.8F);
        end.rotate2.set(0F, 0F, (float) (Math.PI * 4D));
        restored.copy(start);
        restored.lerp(end, 0.5F);
        require(Math.abs(restored.rotate2.z - (float) (Math.PI * 2D)) < 0.0001F, "Secondary winding was collapsed");
        end.setModeQuaternion();
        restored.lerp(start, start, end, end, Interpolations.LINEAR, 1F);
        rotation(restored.createRotation(), end.createRotation(), "Mixed-mode interpolation applied second rotation twice");
        restored.autoLerp(start, start, end, end, 0F, 1F, 2F, 3F, true, 1F);
        rotation(restored.createRotation(), end.createRotation(), "Auto Bezier endpoint lost second rotation");
        restored.identity();
        require(restored.isDefault() && restored.rotate2.lengthSquared() == 0F, "Identity retained second rotation");
        restored.rotate2.set(0.1F, 0.2F, 0.3F);
        restored.mirrorX();
        require(restored.rotate2.equals(0.1F, -0.2F, -0.3F), "Mirror ignored second rotation");
        PoseTransform pose = new PoseTransform();
        pose.rotate2.set(0.2F, -0.4F, 0.8F);
        PoseTransform poseCopy = new PoseTransform();
        poseCopy.fromData(pose.toData());
        require(poseCopy.equals(pose), "Pose persistence lost second rotation");
        Transform decomposition = new Transform();
        decomposition.rotate2.set(pose.rotate2);
        Transform matrixSource = new Transform();
        matrixSource.rotate.set(0.3F, 0.4F, 0.5F);
        matrixSource.rotate2.set(pose.rotate2);
        decomposition.fromMatrix(matrixSource.createMatrix());
        rotation(decomposition.createRotation(), matrixSource.createRotation(), "Matrix decomposition doubled secondary rotation");
        System.out.println("PASS: rotation order, legacy rows, persistence, copy/hash, modes, interpolation, mirror and matrix decomposition");
    }

    private static void client(DrawContext draw) throws Exception
    {
        boolean setting = BBSSettings.editorRotation2.get();
        String language = BBSSettings.language.get();
        try
        {
            BBSSettings.editorRotation2.set(false);
            UIBaseMenu menu = new UIBaseMenu() {};
            menu.context.setup(new UIRenderingContext(draw));
            menu.resize(900, 600);
            UIPropTransform editor = new UIPropTransform();
            int[] notifications = new int[2];
            editor.callbacks(() -> notifications[0]++, () -> notifications[1]++);
            Transform value = new Transform();
            value.rotate.set(0.2F, 0.3F, -0.4F);
            value.rotate2.set(0.6F, -0.7F, 0.8F);
            editor.setTransform(value);
            menu.getRoot().add(editor);
            menu.getRoot().resize();
            require(!editor.secondaryRotation.isVisible(), "Secondary controls are visible by default");
            require(!editor.getChildren().contains(editor.secondaryRotation), "Hidden secondary row occupies layout space");
            int compactHeight = editor.area.h;
            Matrix4f hidden = value.createMatrix();
            BBSSettings.editorRotation2.set(true);
            editor.setTransform(value);
            require(editor.secondaryRotation.isVisible() && value.createMatrix().equals(hidden), "Visibility modified stored orientation");
            menu.getRoot().resize();
            require(editor.getChildren().contains(editor.secondaryRotation) && editor.area.h > compactHeight,
                "Enabled secondary row was not restored to the layout");
            editor.secondaryRotation.x.callback.accept(45D);
            require(Math.abs(value.rotate2.x - (float) Math.PI / 4F) < 0.0001F
                && notifications[0] == 1 && notifications[1] == 1, "Secondary edit bypassed undo notifications");
            ListType clipboard = new ListType();
            for (int i = 0; i < 12; i++) clipboard.addDouble(i >= 3 && i < 6 ? 1D : 0D);
            Method append = UIPropTransform.class.getDeclaredMethod("appendClipboard", ListType.class);
            append.setAccessible(true);
            append.invoke(editor, clipboard);
            editor.setR2(null, 0D, 0D, 0D);
            editor.pasteAll(clipboard);
            require(Math.abs(value.rotate2.x - (float) Math.PI / 4F) < 0.0001F, "Clipboard lost secondary rotation");
            BBSSettings.editorRotation2.set(false);
            editor.setTransform(value);
            require(!editor.secondaryRotation.isVisible() && value.rotate2.lengthSquared() > 0F, "Hiding secondary controls erased data");
            menu.getRoot().resize();
            require(!editor.getChildren().contains(editor.secondaryRotation) && editor.area.h == compactHeight,
                "Disabling secondary rotation left an empty row");
            MatrixStack stack = new MatrixStack();
            MatrixStackUtils.applyTransform(stack, value);
            require(stack.peek().getPositionMatrix().equals(value.createMatrix(), 0.00001F), "Rendering adapter omitted secondary rotation");
            ModelGroup group = new ModelGroup("fixture");
            group.current.rotate.set(20F, 30F, 40F);
            group.current.rotate2.set(50F, 60F, 70F);
            MatrixStack cubic = new MatrixStack();
            ICubicRenderer.rotateGroup(cubic, group);
            require(cubic.peek().getPositionMatrix().equals(new Matrix4f().rotation(group.current.createRotationDegrees()), 0.00001F), "Cubic renderer uses wrong units");
            selectedKeyframes();
            BBSModClient.getL10n().reload("es_es", BBSMod.getProvider());
            require(UIKeys.TRANSFORMS_ROTATE2.get().equals("Rotación 2"), "Secondary label did not switch language");
            menu.context.pushViewport(menu.viewport);
            editor.render(menu.context);
            menu.context.popViewport();
            System.out.println("PASS: setting visibility, hidden data, edits/notifications, clipboard, selected keyframes, render adapters and Spanish label");
        }
        finally
        {
            BBSSettings.editorRotation2.set(setting);
            BBSModClient.getL10n().reload(language, BBSMod.getProvider());
        }
    }

    private static void selectedKeyframes()
    {
        UIKeyframes graph = new UIKeyframes(null);
        KeyframeChannel<Transform> channel = new KeyframeChannel<>("fixture", KeyframeFactories.TRANSFORM);
        Transform first = new Transform();
        Transform second = new Transform();
        second.rotate2.x = 0.5F;
        Keyframe<Transform> a = new Keyframe<>("0", KeyframeFactories.TRANSFORM, 0F, first);
        Keyframe<Transform> b = new Keyframe<>("1", KeyframeFactories.TRANSFORM, 10F, second);
        channel.add(a);
        channel.add(b);
        UIKeyframeSheet sheet = new UIKeyframeSheet(0, false, channel, null);
        graph.addSheet(sheet);
        sheet.selection.all();
        UITransformKeyframeFactory factory = new UITransformKeyframeFactory(a, graph);
        factory.transform.setR2(Axis.X, 90D, 0D, 0D);
        require(Math.abs(first.rotate2.x - (float) Math.PI / 2F) < 0.0001F
            && Math.abs(second.rotate2.x - first.rotate2.x - 0.5F) < 0.0001F,
            "Secondary delta was not applied to all selected keyframes");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || mc.getOverlay() != null) return;
            this.tested = true;
            boolean enabled = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            try
            {
                main(new String[0]);
                client(draw);
                if (Boolean.getBoolean("bbs.rotation2.shaders"))
                {
                    Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                    Iris.getIrisConfig().setShadersEnabled(true);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                    require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline failed");
                    client(draw);
                    System.out.println("PASS: secondary rotation with shader pipeline loaded");
                }
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: secondary rotation check");
                error.printStackTrace();
            }
            finally
            {
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(enabled);
                mc.scheduleStop();
            }
        }));
    }
}
