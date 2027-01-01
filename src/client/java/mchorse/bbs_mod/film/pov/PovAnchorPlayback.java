package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmEntities;
import mchorse.bbs_mod.film.FilmReplayPlaces;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.GroupApplication;
import mchorse.bbs_mod.film.pov.compat.PovIrisHandPass;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.constraint.ConstraintReadings;
import mchorse.bbs_mod.forms.renderers.model.ArmBoneVisibilityScope;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Resolves and renders replays anchored to the active first-person POV actor's arms
 * directly in the hand pass so attachments follow first-person arm pose, bobbing,
 * swing, and camera offsets without detaching into third-person world space.
 */
public final class PovAnchorPlayback
{
    private static Capture activeCapture;

    public static Capture beginCapture(PovPlaybackFrame frame)
    {
        Capture previous = activeCapture;
        Capture next = new Capture(frame, previous);

        activeCapture = next;

        return next;
    }

    public static void captureArm(PovPlaybackFrame frame, boolean right, Matrix4f base)
    {
        Capture capture = activeCapture;

        if (capture != null && frame != null
            && capture.frame.film() == frame.film() && capture.frame.replay() == frame.replay()
            && base != null)
        {
            capture.setArm(right, base);
        }
    }

    /**
     * Returns whether {@code replay} is anchored (directly or through a chain) to a bone
     * on the active POV actor's first-person arms and should therefore be drawn in the
     * hand pass instead of the third-person world pass.
     */
    public static boolean shouldRenderInHandPass(PovPlaybackFrame pov, IntObjectMap<IEntity> entities, Replay replay)
    {
        if (pov == null || !pov.hands() || entities == null || replay == null
            || BBSRendering.isIrisShadowPass() || SecondarySceneRenderer.get().isRendering()
            || !pov.replay().pov.hand.visible.interpolate(pov.tick(), true))
        {
            return false;
        }

        List<Replay> replays = pov.film().replays.getList();
        int povIndex = replays.indexOf(pov.replay());
        int replayIndex = replays.indexOf(replay);

        if (povIndex < 0 || replayIndex < 0 || replayIndex == povIndex)
        {
            return false;
        }

        return isAnchoredToPovArm(pov, entities, povIndex, replayIndex);
    }

    public static void render(PovPlaybackFrame frame, Capture capture, int light)
    {
        if (frame == null || capture == null || (BBSRendering.isIrisShadersEnabled() && !PovIrisHandPass.accepts(ItemStack.EMPTY)))
        {
            return;
        }

        BaseFilmController controller = findController(frame.film());

        if (controller == null)
        {
            return;
        }

        IntObjectMap<IEntity> entities = controller.getEntities();
        List<Replay> replays = frame.film().replays.getList();
        int povIndex = replays.indexOf(frame.replay());

        if (povIndex < 0)
        {
            return;
        }

        boolean needRight = false;
        boolean needLeft = false;

        for (int i = 0; i < replays.size(); i++)
        {
            if (i == povIndex)
            {
                continue;
            }

            Replay replay = replays.get(i);
            IEntity entity = entities.get(i);

            if (entity == null || replay.actor.get() || !controller.canUpdate(i, replay, entity, BaseFilmController.UpdateMode.RENDER))
            {
                continue;
            }

            ArmSide side = findTargetArm(frame, entities, povIndex, i);

            if (side == ArmSide.RIGHT || side == ArmSide.BOTH)
            {
                needRight = true;
            }

            if (side == ArmSide.LEFT || side == ArmSide.BOTH)
            {
                needLeft = true;
            }
        }

        if (!needRight && !needLeft)
        {
            return;
        }

        MatrixCache animated = capture.animated;
        MatrixCache rightCache = animated != null ? animated : needRight ? collectArmMatrices(frame, capture.arm(true), true) : null;
        MatrixCache leftCache = animated != null ? animated : needLeft ? collectArmMatrices(frame, capture.arm(false), false) : null;
        Matrix4f rightFallback = needRight ? posedArmBase(frame, capture.arm(true), true) : null;
        Matrix4f leftFallback = needLeft ? posedArmBase(frame, capture.arm(false), false) : null;

        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        double camX = camera.getPos().x;
        double camY = camera.getPos().y;
        double camZ = camera.getPos().z;
        Matrix4f viewRotation = new Matrix4f().rotation(camera.getRotation()).invert();
        float tickDelta = frame.tick() - (float) Math.floor(frame.tick());
        FilmReplayPlaces places = new FilmReplayPlaces(replays, entities, tickDelta);

        try (RenderPassState state = new RenderPassState())
        {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);

            for (int i = 0; i < replays.size(); i++)
            {
                if (i == povIndex)
                {
                    continue;
                }

                Replay replay = replays.get(i);
                IEntity entity = entities.get(i);

                if (entity == null || replay.actor.get() || !controller.canUpdate(i, replay, entity, BaseFilmController.UpdateMode.RENDER))
                {
                    continue;
                }

                Form form = entity.getForm();

                if (form == null || findTargetArm(frame, entities, povIndex, i) == ArmSide.NONE)
                {
                    continue;
                }

                float transition = controller.getTransition(entity, tickDelta);
                float animTick = replay.getTick(controller.getTick());
                float groupTick = animTick + transition;

                if (!GroupApplication.isVisible(replay, groupTick))
                {
                    continue;
                }

                PovAnchorSource source = new PovAnchorSource(entities, povIndex, rightCache, leftCache,
                    rightFallback, leftFallback, viewRotation, camX, camY, camZ, transition);
                Matrix4f fallback = new Matrix4f(viewRotation).mul(BaseFilmController.getMatrixForRenderWithRotation(entity, camX, camY, camZ, transition));
                AnchorResolver.Result result = AnchorResolver.resolve(source, form.getHold(), fallback, i);

                if (!result.valid())
                {
                    continue;
                }

                MatrixStack stack = new MatrixStack();
                MatrixStackUtils.multiply(stack, result.matrix());
                GroupApplication.applyTransforms(stack, replay, groupTick);

                int overlay = OverlayTexture.packUv(OverlayTexture.getU(0F), OverlayTexture.getV(entity.getHurtTimer() > 0));
                FormRenderingContext formContext = new FormRenderingContext()
                    .set(FormRenderType.ITEM_FP, entity, stack, light, overlay, transition)
                    .camera(camera)
                    .animationTick(animTick);
                formContext.cameraRelative = true;

                ColorReplayView.during(places, () -> FormUtilsClient.render(form, formContext));
            }
        }
    }

    private static boolean isAnchoredToPovArm(PovPlaybackFrame pov, IntObjectMap<IEntity> entities, int povIndex, int replayIndex)
    {
        return findTargetArm(pov, entities, povIndex, replayIndex) != ArmSide.NONE;
    }

    private static ArmSide findTargetArm(PovPlaybackFrame pov, IntObjectMap<IEntity> entities, int povIndex, int replayIndex)
    {
        IEntity entity = entities.get(replayIndex);
        Form form = entity == null ? null : entity.getForm();

        if (form == null)
        {
            return ArmSide.NONE;
        }

        Anchor anchor = form.anchor.get();

        if (!AnchorResolver.isActive(anchor))
        {
            return ArmSide.NONE;
        }

        Set<Integer> visited = new HashSet<>();
        visited.add(replayIndex);

        return resolveAnchorArmSide(pov, entities, povIndex, anchor, visited);
    }

    private static ArmSide resolveAnchorArmSide(PovPlaybackFrame pov, IntObjectMap<IEntity> entities, int povIndex, Anchor anchor, Set<Integer> visited)
    {
        if (anchor == null)
        {
            return ArmSide.NONE;
        }

        Anchor settled = AnchorResolver.settled(anchor);

        if (settled != null)
        {
            return resolveEndpointArmSide(pov, entities, povIndex, settled, visited);
        }

        ArmSide from = resolveEndpointArmSide(pov, entities, povIndex, anchor.previous, visited);
        ArmSide to = resolveEndpointArmSide(pov, entities, povIndex, anchor, visited);

        return from.combine(to);
    }

    private static ArmSide resolveEndpointArmSide(PovPlaybackFrame pov, IntObjectMap<IEntity> entities, int povIndex, Anchor anchor, Set<Integer> visited)
    {
        if (anchor == null || anchor.world || anchor.replay == Anchor.NO_ATTACHMENT)
        {
            return ArmSide.NONE;
        }

        if (anchor.replay == povIndex)
        {
            return classifyAttachment(PovArmRenderer.form(pov), anchor.attachment);
        }

        if (!visited.add(anchor.replay))
        {
            return ArmSide.NONE;
        }

        try
        {
            IEntity parentEntity = entities.get(anchor.replay);
            Form parentForm = parentEntity == null ? null : parentEntity.getForm();

            return parentForm == null ? ArmSide.NONE
                : resolveAnchorArmSide(pov, entities, povIndex, parentForm.anchor.get(), visited);
        }
        finally
        {
            visited.remove(anchor.replay);
        }
    }

    private static ArmSide classifyAttachment(Form povForm, String path)
    {
        if (path == null || path.isEmpty())
        {
            return ArmSide.NONE;
        }

        String rootBone = resolveRootBone(povForm, path);

        if (rootBone.isEmpty())
        {
            return ArmSide.NONE;
        }

        if (povForm != null && FormUtilsClient.getRenderer(povForm) instanceof ModelFormRenderer renderer)
        {
            renderer.ensureAnimator(0F);
            ModelInstance model = renderer.getModel();

            if (model != null && model.getModel() != null)
            {
                ArmorSlot main = model.fpMain;
                ArmorSlot off = model.fpOffhand;
                boolean right = main != null && ArmBoneVisibilityScope.belongs(model.getModel().getBone(rootBone), main.group);
                boolean left = off != null && ArmBoneVisibilityScope.belongs(model.getModel().getBone(rootBone), off.group);

                if (right && left)
                {
                    return ArmSide.BOTH;
                }

                if (right)
                {
                    return ArmSide.RIGHT;
                }

                if (left)
                {
                    return ArmSide.LEFT;
                }

                if (main != null || off != null)
                {
                    return ArmSide.NONE;
                }
            }
        }

        return classifyFallbackBoneName(rootBone);
    }

    private static String resolveRootBone(Form form, String path)
    {
        int slash = path.indexOf('/');
        String first = slash < 0 ? path : path.substring(0, slash);

        if (form != null && isNonNegativeInt(first))
        {
            int index = Integer.parseInt(first);
            List<BodyPart> parts = form.parts.getAllTyped();

            if (index >= 0 && index < parts.size())
            {
                return parts.get(index).bone.get();
            }
        }

        return first;
    }

    private static boolean isNonNegativeInt(String text)
    {
        if (text.isEmpty())
        {
            return false;
        }

        for (int i = 0; i < text.length(); i++)
        {
            if (!Character.isDigit(text.charAt(i)))
            {
                return false;
            }
        }

        return true;
    }

    private static ArmSide classifyFallbackBoneName(String bone)
    {
        String lower = bone.toLowerCase(Locale.ROOT);

        if (lower.equals("right_arm") || lower.equals("arm_right") || lower.equals("rightarm"))
        {
            return ArmSide.RIGHT;
        }

        if (lower.equals("left_arm") || lower.equals("arm_left") || lower.equals("leftarm"))
        {
            return ArmSide.LEFT;
        }

        return ArmSide.NONE;
    }

    private static MatrixCache collectArmMatrices(PovPlaybackFrame frame, Matrix4f base, boolean right)
    {
        if (base == null)
        {
            return null;
        }

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, base);
        PovArmRenderer.applyArmPose(frame, stack, right);

        MatrixCache cache = new MatrixCache();
        PovArmRenderer.collectMatrices(frame, stack, right, cache, null, null, null);

        return cache;
    }

    private static Matrix4f posedArmBase(PovPlaybackFrame frame, Matrix4f base, boolean right)
    {
        if (base == null)
        {
            return null;
        }

        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, base);
        PovArmRenderer.applyArmPose(frame, stack, right);

        return new Matrix4f(stack.peek().getPositionMatrix());
    }

    private static BaseFilmController findController(Film film)
    {
        BaseFilmController editor = Films.getActiveEditor();

        if (editor != null && editor.film == film)
        {
            return editor;
        }

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.film == film)
            {
                return controller;
            }
        }

        return null;
    }

    /** Computes the vanilla HeldItemRenderer arm matrix when an item draw skips PlayerEntityRenderer. */
    private static Matrix4f computeFallbackArmBase(Matrix4f parent, float equip, float swing, boolean right)
    {
        MatrixStack stack = new MatrixStack();
        MatrixStackUtils.multiply(stack, parent);

        float side = right ? 1F : -1F;
        float sqrtSwing = MathHelper.sqrt(swing);
        float offsetX = -0.3F * MathHelper.sin(sqrtSwing * (float) Math.PI);
        float offsetY = 0.4F * MathHelper.sin(sqrtSwing * (float) (Math.PI * 2D));
        float offsetZ = -0.4F * MathHelper.sin(swing * (float) Math.PI);

        stack.translate(side * (offsetX + 0.64000005F), offsetY - 0.6F + equip * -0.6F, offsetZ - 0.71999997F);
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45F));

        float swingSq = MathHelper.sin(swing * swing * (float) Math.PI);
        float swingSqrt = MathHelper.sin(sqrtSwing * (float) Math.PI);

        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * swingSqrt * 70F));
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * swingSq * -20F));
        stack.translate(side * -1F, 3.6F, 3.5F);
        stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 120F));
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(200F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -135F));
        stack.translate(side * 5.6F, 0F, 0F);

        return new Matrix4f(stack.peek().getPositionMatrix());
    }

    private PovAnchorPlayback()
    {}

    private enum ArmSide
    {
        NONE, RIGHT, LEFT, BOTH;

        ArmSide combine(ArmSide other)
        {
            if (this == NONE)
            {
                return other;
            }

            if (other == NONE || this == other)
            {
                return this;
            }

            return BOTH;
        }
    }

    /** Scoped arm-base capture for one PovHandPlayback pass; restores previous scope on close. */
    public static final class Capture implements AutoCloseable
    {
        private final PovPlaybackFrame frame;
        private final Capture previous;
        private Matrix4f rightArm;
        private Matrix4f leftArm;
        private MatrixCache animated;

        private Capture(PovPlaybackFrame frame, Capture previous)
        {
            this.frame = frame;
            this.previous = previous;
        }

        /** Where the bones were drawn by a model that animates its own hands. */
        void animated(MatrixCache bones)
        {
            this.animated = bones;
        }

        public boolean hasArm(boolean right)
        {
            return (right ? this.rightArm : this.leftArm) != null;
        }

        public void captureFallbackIfMissing(Matrix4f parent, float equip, float swing, boolean right)
        {
            if (!this.hasArm(right))
            {
                this.setArm(right, computeFallbackArmBase(parent, equip, swing, right));
            }
        }

        private void setArm(boolean right, Matrix4f matrix)
        {
            Matrix4f copy = new Matrix4f(matrix);

            if (right)
            {
                this.rightArm = copy;
            }
            else
            {
                this.leftArm = copy;
            }
        }

        private Matrix4f arm(boolean right)
        {
            return right ? this.rightArm : this.leftArm;
        }

        @Override
        public void close()
        {
            if (activeCapture == this)
            {
                activeCapture = this.previous;
            }
        }
    }

    /** AnchorResolver.Source operating in first-person hand-pass view space. */
    private static final class PovAnchorSource implements AnchorResolver.Source
    {
        private final IntObjectMap<IEntity> entities;
        private final int povIndex;
        private final MatrixCache rightArm;
        private final MatrixCache leftArm;
        private final Matrix4f rightFallback;
        private final Matrix4f leftFallback;
        private final Matrix4f viewRotation;
        private final double cameraX;
        private final double cameraY;
        private final double cameraZ;
        private final float transition;
        private final Map<Integer, AnchorResolver.Node> nodes = new HashMap<>();
        private final Map<Integer, MatrixCache> attachments = new HashMap<>();

        private PovAnchorSource(IntObjectMap<IEntity> entities, int povIndex, MatrixCache rightArm, MatrixCache leftArm,
            Matrix4f rightFallback, Matrix4f leftFallback, Matrix4f viewRotation,
            double cameraX, double cameraY, double cameraZ, float transition)
        {
            this.entities = entities;
            this.povIndex = povIndex;
            this.rightArm = rightArm;
            this.leftArm = leftArm;
            this.rightFallback = rightFallback;
            this.leftFallback = leftFallback;
            this.viewRotation = viewRotation;
            this.cameraX = cameraX;
            this.cameraY = cameraY;
            this.cameraZ = cameraZ;
            this.transition = transition;
        }

        @Override
        public Vector3d origin()
        {
            return new Vector3d(this.cameraX, this.cameraY, this.cameraZ);
        }

        @Override
        public Matrix4f worldToRender(Matrix4f basis, Vector3d position)
        {
            return new Matrix4f(this.viewRotation).mul(AnchorResolver.Source.super.worldToRender(basis, position));
        }

        @Override
        public AnchorResolver.Node node(int replay)
        {
            if (replay == this.povIndex)
            {
                return new AnchorResolver.Node(new Matrix4f(), new ActorHold(new Anchor()));
            }

            IEntity entity = this.entities.get(replay);

            if (entity == null)
            {
                return null;
            }

            return this.nodes.computeIfAbsent(replay, key ->
            {
                Form form = entity.getForm();
                Matrix4f matrix = new Matrix4f(this.viewRotation).mul(BaseFilmController.getMatrixForRenderWithRotation(
                    entity, this.cameraX, this.cameraY, this.cameraZ, this.transition));

                return new AnchorResolver.Node(matrix, form == null ? new ActorHold(new Anchor()) : form.getHold());
            });
        }

        @Override
        public PathForm path(int replay, String attachment)
        {
            IEntity entity = replay == this.povIndex ? null : this.entities.get(replay);

            return entity == null ? null : PathForm.find(entity.getForm(), attachment);
        }

        /** The arms of the point of view are not moved by the groups of its replay. */
        @Override
        public Matrix4f groupTransform(int replay)
        {
            return replay == this.povIndex ? null : FilmEntities.groupTransform(this.entities, replay);
        }

        @Override
        public Matrix4f attachment(int replay, String path)
        {
            if (replay == this.povIndex)
            {
                if (this.rightArm != null && this.rightArm.has(path))
                {
                    return this.rightArm.get(path).attachment();
                }

                if (this.leftArm != null && this.leftArm.has(path))
                {
                    return this.leftArm.get(path).attachment();
                }

                ArmSide fallbackSide = classifyFallbackBoneName(path == null ? "" : path);

                if (fallbackSide == ArmSide.RIGHT && this.rightFallback != null)
                {
                    return this.rightFallback;
                }

                if (fallbackSide == ArmSide.LEFT && this.leftFallback != null)
                {
                    return this.leftFallback;
                }

                return null;
            }

            IEntity entity = this.entities.get(replay);
            Form form = entity == null ? null : entity.getForm();

            if (form == null)
            {
                return null;
            }

            return this.getMatrices(replay, entity).get(path).attachment();
        }

        private MatrixCache getMatrices(int replay, IEntity entity)
        {
            return this.attachments.computeIfAbsent(replay, key -> FormUtilsClient.collectMatrices(entity.getForm(), entity, this.transition));
        }

        @Override
        public Vector3f tail(int replay, String path)
        {
            IEntity entity = replay == this.povIndex ? null : this.entities.get(replay);

            return entity == null ? null : ConstraintReadings.getTail(entity.getForm(), path);
        }

        @Override
        public ConstraintReading reading(int replay, String path)
        {
            IEntity entity = replay == this.povIndex ? null : this.entities.get(replay);

            return entity == null || entity.getForm() == null ? ConstraintReading.plain() : ConstraintReadings.read(entity.getForm(), this.getMatrices(replay, entity), path);
        }
    }
}
