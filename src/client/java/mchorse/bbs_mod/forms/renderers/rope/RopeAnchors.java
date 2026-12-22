package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.client.renderer.item.FishingRods;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobAnimationRenderScope;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.mixin.client.ItemRenderStateAccessor;
import mchorse.bbs_mod.mixin.client.LayerRenderStateAccessor;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.rope.RopeAnchor;
import mchorse.bbs_mod.modifiers.rope.RopeGrip;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeTable;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.Leashable;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the ends of a rope are on a form, in the space of the entity that shows it: the position
 * of its feet, turned with its body, and the transform of the form on top. The points of the game
 * are asked to the entity a mob form draws, in the posture it is drawn in, so modded mobs work; a
 * model has no such entity and takes the numbers the game uses for a player.
 */
final class RopeAnchors
{
    /** The display transformation of the third person of the handheld rods of the game, in blocks. */
    private static final float ROD_HELD_OFFSET_Y = 4F / 16F;
    private static final float ROD_HELD_OFFSET_Z = 0.5F / 16F;
    private static final float ROD_HELD_SCALE = 0.85F;

    /** Where the game puts the lead of a player: to the side of the main arm, from the feet. */
    private static final float PLAYER_SIDE = 0.22F;
    private static final float PLAYER_HEIGHT = 0.8F;
    private static final float PLAYER_SNEAKING_HEIGHT = 0.5F;
    private static final float PLAYER_FORWARD = 0.07F;
    private static final float PLAYER_SNEAKING_FORWARD = -0.2F;
    /** The game never leashes a player, so a rope tied to one goes to the base of the neck. */
    private static final float NECK_HEIGHT = 1.4F;
    private static final float SNEAKING_NECK_HEIGHT = 1.1F;
    /*
     * The tip of a fishing rod that a standing or sneaking player holds still: to the side of the main arm, ahead and
     * under the eyes. The game uses numbers close to these, which leave the line a little behind the drawn rod.
     */
    private static final float ROD_SIDE = 0.35F;
    private static final float ROD_FORWARD = 0.86F;
    private static final float ROD_SNEAKING_FORWARD = 0.75F;
    private static final float ROD_UNDER_EYES = 0.43F;
    private static final float ROD_SNEAKING_DROP = 0.27F;
    private static final float PLAYER_EYES = 1.62F;
    private static final float SNEAKING_PLAYER_EYES = 1.27F;
    /** The tip of the cast rod of the game on its picture, measured as the model of an item is: from its bottom left. */
    private static final float ROD_TIP = 14F / 16F;
    private static final float ROD_TIP_DEPTH = 0.5F;
    /** How far up the body of what it hooks a bobber sits. */
    private static final float HOOKED_HEIGHT = 0.8F;
    private static final float PLAYER_BODY = 1.8F;
    private static final float SNEAKING_PLAYER_BODY = 1.5F;

    /** The bones of a form, read once for the ropes that need them. */
    private static final class Bones
    {
        private final Form form;
        private final IEntity entity;
        private final float transition;
        private MatrixCache matrices;

        private Bones(Form form, IEntity entity, float transition)
        {
            this.form = form;
            this.entity = entity;
            this.transition = transition;
        }

        /** The matrix of a bone in the space of the entity (the transform of the form included), or {@code null}. */
        private Matrix4f get(String bone)
        {
            FormRenderer<?> renderer = FormUtilsClient.getRenderer(this.form);

            if (this.entity == null || renderer == null)
            {
                return null;
            }

            if (this.matrices == null)
            {
                this.matrices = renderer.collectMatrices(this.entity, this.transition);
            }

            return this.matrices.has(bone) ? this.matrices.get(bone).attachment() : null;
        }

        /** The matrix of a bone measured from the base of the form. */
        private Matrix4f fromBase(String bone)
        {
            Matrix4f matrix = this.get(bone);
            Matrix4f base = matrix == null ? null : this.get("");

            return base == null || Math.abs(base.determinant()) < 1.0E-12F ? null : new Matrix4f(base).invert().mul(matrix);
        }
    }

    private RopeAnchors()
    {}

    /** Where the ropes of an entry leave the holder, in the space of the form: one point, or one per selected bone. */
    static List<Vector3f> origins(Form form, IEntity entity, RopeTable.Entry entry, float transition)
    {
        RopeSettings settings = entry.settings();
        RopeAnchor anchor = settings.originAnchor();
        Bones bones = new Bones(form, entity, transition);
        List<Vector3f> points = new ArrayList<>();

        if (anchor == RopeAnchor.AUTO || anchor == RopeAnchor.BONES)
        {
            for (String id : entry.bones())
            {
                LimbTarget target = LimbTarget.parse(id);
                Matrix4f matrix = target == null ? null : bones.fromBase(target.getBone());

                if (matrix != null)
                {
                    points.add(matrix.getTranslation(new Vector3f()));
                }
            }
        }

        /* The item bone of a hand is where the rod is held, not its tip: by itself a fishing line takes the point of the game */
        boolean handByItself = anchor == RopeAnchor.AUTO && settings.grip() == RopeGrip.LEAD;

        if (points.isEmpty() && (handByItself || anchor == RopeAnchor.HAND))
        {
            /* Tied to the hand, a rod ends at its tip and follows the arm; the other anchors stay still, as in the game */
            Vector3f hand = settings.grip() == RopeGrip.ROD ? heldRodTip(bones, entity, settings.hand()) : null;

            if (hand == null)
            {
                hand = hand(bones, entity, settings.hand(), true);
            }

            if (hand != null)
            {
                points.add(hand);
            }
        }

        if (points.isEmpty())
        {
            points.add(anchor == RopeAnchor.BONES ? new Vector3f() : holderPoint(form, entity, settings, anchor == RopeAnchor.VANILLA, transition));
        }

        points.forEach((point) -> point.add(settings.originX(), settings.originY(), settings.originZ()));

        return points;
    }

    /** Where a rope is tied to the entity of a destination replay, in the space of that entity. */
    static Vector3f destination(IEntity entity, RopeSettings settings, float transition)
    {
        Form form = entity.getForm();
        Bones bones = new Bones(form, entity, transition);
        Vector3f point = null;

        if (form != null && !settings.member().isEmpty())
        {
            Matrix4f matrix = bones.get(settings.member());

            point = matrix == null ? null : matrix.getTranslation(new Vector3f());
        }

        if (point == null && form != null && settings.destinationAnchor() == RopeAnchor.HAND)
        {
            Vector3f hand = hand(bones, entity, settings.destinationHand(), false);

            point = hand;
        }

        if (point == null)
        {
            point = settings.grip() == RopeGrip.ROD ? hookedPoint(form, entity, transition) : tiedPoint(form, entity, transition);
        }

        return point.add(settings.offsetX(), settings.offsetY(), settings.offsetZ());
    }

    /** The place of the held item of a model that declares one, as the item is placed on it; {@code null} for the other forms. */
    private static Vector3f hand(Bones bones, IEntity entity, RopeHand hand, boolean fromBase)
    {
        MatrixStack stack = entity == null ? null : itemSlot(bones, entity, hand, fromBase);

        return stack == null ? null : stack.peek().getPositionMatrix().getTranslation(new Vector3f());
    }

    /** The stack a model places the item of a hand with, {@code null} for a form that has no such place. */
    private static MatrixStack itemSlot(Bones bones, IEntity entity, RopeHand hand, boolean fromBase)
    {
        if (!(bones.form instanceof ModelForm) || !(FormUtilsClient.getRenderer(bones.form) instanceof ModelFormRenderer renderer))
        {
            return null;
        }

        ModelInstance model = renderer.getModel();

        if (model == null)
        {
            return null;
        }

        boolean left = entity.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);
        List<ArmorSlot> slots = (hand == RopeHand.MAIN) != left ? model.itemsMain : model.itemsOff;
        Matrix4f matrix = slots.isEmpty() ? null : fromBase ? bones.fromBase(slots.get(0).group) : bones.get(slots.get(0).group);

        if (matrix == null)
        {
            return null;
        }

        /* The same steps the held item is placed with */
        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, matrix);
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        stack.translate(0F, 0.125F, 0F);
        MatrixStackUtils.applyTransform(stack, slots.get(0).transform);

        return stack;
    }

    /**
     * The tip of the rod the holder is drawn with, from the base of the form: on the place a model holds it, or on the
     * arm of a mob that holds as a player does. {@code null} when none is drawn, as it holds none or shows no hand.
     */
    private static Vector3f heldRodTip(Bones bones, IEntity entity, RopeHand hand)
    {
        if (entity == null)
        {
            return null;
        }

        ItemStack rod = entity.getEquipmentStack(hand == RopeHand.MAIN ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);

        if (!FishingRods.is(rod))
        {
            return null;
        }

        boolean left = entity.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED) != (hand == RopeHand.OFF);
        MatrixStack stack = bones.form instanceof MobForm ? mobArm(bones, left) : itemSlot(bones, entity, hand, true);

        if (stack == null)
        {
            return null;
        }

        /* And the one the game draws the item with, those of the resource packs included */
        applyHeld(rod, left, stack);
        stack.translate(-0.5F, -0.5F, -0.5F);

        return stack.peek().getPositionMatrix().transformPosition(new Vector3f(ROD_TIP, ROD_TIP, ROD_TIP_DEPTH));
    }

    /**
     * Places the rod in the hand as its model asks (the display transformation of the third person), read from what the
     * game made of the item; with no model to ask, as the handheld rods of the game are placed.
     */
    private static void applyHeld(ItemStack rod, boolean left, MatrixStack stack)
    {
        ItemDisplayContext mode = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        MinecraftClient mc = MinecraftClient.getInstance();

        try
        {
            ItemRenderState state = new ItemRenderState();

            mc.getItemModelManager().update(state, rod, mode, mc.world, null, 0);

            ItemRenderStateAccessor layers = (ItemRenderStateAccessor) state;
            Transformation transformation = layers.bbs$getLayerCount() > 0 ? ((LayerRenderStateAccessor) layers.bbs$getLayers()[0]).bbs$getTransform() : null;

            if (transformation != null)
            {
                transformation.apply(left, stack.peek());

                return;
            }
        }
        catch (RuntimeException e)
        {
            /* A model that needs a holder to answer: it is placed as the handheld rods are */
        }

        stack.translate(0F, ROD_HELD_OFFSET_Y, ROD_HELD_OFFSET_Z);
        stack.multiply(new Quaternionf().rotationXYZ(0F, (float) Math.toRadians(-90D), (float) Math.toRadians(55D)));
        stack.scale(ROD_HELD_SCALE, ROD_HELD_SCALE, ROD_HELD_SCALE);
    }

    /** The stack the game places the item of an arm of a mob with, {@code null} for a mob without those arms. */
    private static MatrixStack mobArm(Bones bones, boolean left)
    {
        Matrix4f arm = bones.fromBase(left ? "left_arm" : "right_arm");

        if (arm == null)
        {
            return null;
        }

        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, arm);
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        stack.translate((left ? -1F : 1F) / 16F, 0.125F, -0.625F);

        return stack;
    }

    /**
     * The point of the game for the one who holds a lead, from the base of the form. With the Vanilla anchor an anchor
     * form is a player too: it is what a recorded player without a form gets to hold its leads.
     */
    private static Vector3f holderPoint(Form form, IEntity entity, RopeSettings settings, boolean vanilla, float transition)
    {
        RopeHand hand = settings.hand();
        boolean rod = settings.grip() == RopeGrip.ROD;

        if (form instanceof MobForm mobForm && FormUtilsClient.getRenderer(mobForm) instanceof MobFormRenderer renderer)
        {
            Entity mob = renderer.getRenderEntity();

            if (mob != null)
            {
                try (MobAnimationRenderScope posture = new MobAnimationRenderScope(mob, mobForm, transition))
                {
                    if (rod)
                    {
                        return rodTip(hand == RopeHand.OFF, mob.getEyeHeight(mob.getPose()), mob.isInSneakingPose());
                    }

                    Vec3d offset = mob.getLeashPos(1F).subtract(mob.getLerpedPos(1F));
                    Vector3f point = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z);

                    /* Only a player has a side to hold with */
                    if (hand == RopeHand.OFF && mob instanceof PlayerEntity)
                    {
                        point.x = -point.x;
                    }

                    return point;
                }
            }
        }

        if (entity == null || !(form instanceof ModelForm || vanilla && form instanceof AnchorForm))
        {
            return new Vector3f();
        }

        boolean left = entity.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);
        float side = (left != (hand == RopeHand.OFF) ? Arm.LEFT : Arm.RIGHT) == Arm.RIGHT ? -PLAYER_SIDE : PLAYER_SIDE;
        boolean sneaking = entity.isSneaking();

        if (rod)
        {
            return rodTip(left != (hand == RopeHand.OFF), sneaking ? SNEAKING_PLAYER_EYES : PLAYER_EYES, sneaking);
        }

        return new Vector3f(side, sneaking ? PLAYER_SNEAKING_HEIGHT : PLAYER_HEIGHT, sneaking ? PLAYER_SNEAKING_FORWARD : PLAYER_FORWARD);
    }

    private static Vector3f rodTip(boolean left, float eyes, boolean sneaking)
    {
        float drop = ROD_UNDER_EYES + (sneaking ? ROD_SNEAKING_DROP : 0F);

        return new Vector3f(left ? ROD_SIDE : -ROD_SIDE, eyes - drop, sneaking ? ROD_SNEAKING_FORWARD : ROD_FORWARD);
    }

    /** The point of the game where a bobber sits on what it hooks: up its body, the base of what has none. */
    private static Vector3f hookedPoint(Form form, IEntity entity, float transition)
    {
        Vector3f point = new Vector3f();

        if (form == null)
        {
            return point;
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (form instanceof MobForm mobForm && renderer instanceof MobFormRenderer mobRenderer && mobRenderer.getRenderEntity() != null)
        {
            Entity mob = mobRenderer.getRenderEntity();

            try (MobAnimationRenderScope posture = new MobAnimationRenderScope(mob, mobForm, transition))
            {
                point.y = mob.getHeight() * HOOKED_HEIGHT;
            }
        }
        else if (form instanceof ModelForm)
        {
            point.y = (entity.isSneaking() ? SNEAKING_PLAYER_BODY : PLAYER_BODY) * HOOKED_HEIGHT;
        }

        return renderer == null ? point : renderer.formMatrix(transition).transformPosition(point);
    }

    /** The point of the game where a lead is tied to a mob; the neck of a player; the base of anything else. */
    private static Vector3f tiedPoint(Form form, IEntity entity, float transition)
    {
        Vector3f point = new Vector3f();

        if (form == null)
        {
            return point;
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (form instanceof MobForm mobForm && renderer instanceof MobFormRenderer mobRenderer && mobRenderer.getRenderEntity() instanceof LivingEntity mob && !(mob instanceof PlayerEntity))
        {
            try (MobAnimationRenderScope posture = new MobAnimationRenderScope(mob, mobForm, transition))
            {
                Vec3d offset = mob instanceof Leashable leashable ? leashable.getLeashOffset(transition) : Vec3d.ZERO;

                point.set((float) offset.x, (float) offset.y, (float) offset.z);
            }
        }
        else if (form instanceof ModelForm || form instanceof MobForm)
        {
            point.y = entity.isSneaking() ? SNEAKING_NECK_HEIGHT : NECK_HEIGHT;
        }

        return renderer == null ? point : renderer.formMatrix(transition).transformPosition(point);
    }
}
