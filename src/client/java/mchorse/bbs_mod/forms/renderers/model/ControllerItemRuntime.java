package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.animation.ControllerBoneTransforms;
import mchorse.bbs_mod.cubic.animation.ControllerPosePass;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.controller.ControllerAttachmentModel;
import mchorse.bbs_mod.cubic.animation.controller.ControllerContext;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.animation.controller.ControllerView;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.Map;

/** Per-form, per-hand attachment state. Java item meshes retain their grip calibration. */
public final class ControllerItemRuntime
{
    private static final class Attachment
    {
        final ControllerAttachmentModel model;
        final ControllerPosePass pass;
        final String mount;
        Matrix4f reference;
        int age = Integer.MIN_VALUE;

        Attachment(MapType data, ControllerView view)
        {
            this.model = new ControllerAttachmentModel(data);
            this.pass = new ControllerPosePass(this.model.getAnimationController(), view);
            this.mount = data.getString("mount", "item");
        }
    }

    /** From the hand to the middle of the block that hangs from it, by a handle ten pixels high and a little under the hand. */
    private static final float HANGING = 0.5F - 12.3F / 16F;

    private ControllerProfile profile;
    private final Map<String, Attachment> attachments = new HashMap<>();

    /** Whether the pack puts an item in its place from the bone, and not from the display of its model. */
    public static boolean standsInHand(ModelInstance model, ItemStack item, ControllerView view)
    {
        ControllerProfile profile = model.getAnimationController();

        if (profile == null || !(item.getItem() instanceof BlockItem))
        {
            return false;
        }

        String identifier = BuiltInRegistries.ITEM.getKey(item.getItem()).toString();

        return profile.heldItems.hangs(identifier) || view == ControllerView.FIRST_PERSON && profile.heldItems.stands(identifier);
    }

    /** Puts an item without a controller of its own in its place, from the bone that holds it. */
    public void place(PoseStack stack, ModelInstance model, IAnimator animator, EquipmentSlot slot, ItemStack item, ControllerView view, float partial)
    {
        ControllerProfile profile = model.getAnimationController();
        if (profile == null || !(animator instanceof Animator)) return;
        ControllerContext owner = ((Animator) animator).controllerContext(view);
        String identifier = BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
        if (owner == null || profile.attachments.containsKey(identifier)) return;
        boolean block = item.getItem() instanceof BlockItem;
        Matrix4f place = profile.heldItems.place(owner, identifier, block, slot == EquipmentSlot.MAINHAND ? "main_hand" : "off_hand", view == ControllerView.FIRST_PERSON, partial);

        /* The place where a bone holds something looks to its back, and the pack counts from its front */
        place.rotateLocalY(MathUtils.PI);
        if (!standsInHand(model, item, view)) place.rotateY(-MathUtils.PI);
        MatrixStackUtils.multiply(stack, place);
    }

    /** Where a block hangs under the hand: upright, whatever the arm does. */
    public static Matrix4f hang(ModelInstance model, ItemStack item, Matrix4f hand)
    {
        ControllerProfile profile = model.getAnimationController();

        if (profile == null || !(item.getItem() instanceof BlockItem) || !profile.heldItems.hangs(BuiltInRegistries.ITEM.getKey(item.getItem()).toString()))
        {
            return null;
        }

        return new Matrix4f().translation(hand.getTranslation(new Vector3f())).translate(0F, HANGING, 0F);
    }

    public void apply(PoseStack stack, ModelInstance model, IAnimator animator, IEntity entity,
        EquipmentSlot slot, ItemStack item, ControllerView view, float partial)
    {
        ControllerProfile profile = model.getAnimationController();
        if (profile == null || !(animator instanceof Animator)) return;
        ControllerContext owner = ((Animator) animator).controllerContext(view);
        if (owner == null) return;
        if (this.profile != profile)
        {
            this.profile = profile;
            this.attachments.clear();
        }
        String identifier = BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
        MapType data = profile.attachments.get(identifier);
        if (data == null) return;
        String hand = slot == EquipmentSlot.MAINHAND ? "main_hand" : "off_hand";
        String key = identifier + "/" + hand + "/" + view;
        Attachment attachment = this.attachments.computeIfAbsent(key, value -> new Attachment(data, view));
        if (attachment.age != Integer.MIN_VALUE && entity.getAge() > attachment.age + 1)
        {
            attachment = new Attachment(data, view);
            this.attachments.put(key, attachment);
        }
        attachment.pass.owner(owner, hand);
        if (attachment.age != entity.getAge())
        {
            attachment.pass.tick(entity, attachment.model.getModel());
            attachment.age = entity.getAge();
        }
        attachment.model.getModel().resetPose();
        attachment.pass.apply(entity, attachment.model, partial);
        RigBone mount = attachment.model.getModel().getBone(attachment.mount);
        if (mount == null) return;
        Matrix4f animated = ControllerBoneTransforms.currentMatrix(mount);
        if (attachment.reference == null)
        {
            /* The imported neutral grip maps the Bedrock attachment onto the Java item mesh. */
            attachment.reference = this.reference(data, mount, hand);
        }
        Matrix4f delta = new Matrix4f().scaling(1F / 16F).mul(animated).mul(attachment.reference).scale(16F);
        if (delta.isFinite()) MatrixStackUtils.multiply(stack, delta);
    }

    private Matrix4f reference(MapType data, RigBone mount, String hand)
    {
        MapType grips = data.getMap("grip_reference");
        MapType grip = grips.getMap(hand);
        Vector3f origin = ControllerBoneTransforms.origin(mount);
        float radians = (float) (Math.PI / 180D);
        return new Matrix4f().translate(origin)
            .translate(grip.getList("position").getFloat(0), grip.getList("position").getFloat(1), grip.getList("position").getFloat(2))
            .rotateZYX(grip.getList("rotation").getFloat(2) * radians, -grip.getList("rotation").getFloat(1) * radians, -grip.getList("rotation").getFloat(0) * radians)
            .scale(grip.getFloat("scale", 1F)).invert();
    }
}
