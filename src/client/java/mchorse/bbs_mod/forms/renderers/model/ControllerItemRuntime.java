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
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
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

        Attachment(MapType data, boolean ui)
        {
            this.model = new ControllerAttachmentModel(data);
            this.pass = new ControllerPosePass(this.model.getAnimationController(), ui);
            this.mount = data.getString("mount", "item");
        }
    }

    private ControllerProfile profile;
    private final Map<String, Attachment> attachments = new HashMap<>();

    public void apply(PoseStack stack, ModelInstance model, IAnimator animator, IEntity entity,
        EquipmentSlot slot, ItemStack item, boolean ui, float partial)
    {
        ControllerProfile profile = model.getAnimationController();
        if (profile == null || !(animator instanceof Animator)) return;
        ControllerContext owner = ((Animator) animator).controllerContext(ui);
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
        String key = identifier + "/" + hand + "/" + ui;
        Attachment attachment = this.attachments.computeIfAbsent(key, value -> new Attachment(data, ui));
        if (attachment.age != Integer.MIN_VALUE && entity.getAge() > attachment.age + 1)
        {
            attachment = new Attachment(data, ui);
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
