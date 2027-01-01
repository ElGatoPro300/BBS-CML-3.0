package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.entity.ActorEntityRenderer;
import mchorse.bbs_mod.client.renderer.item.CastRod;
import mchorse.bbs_mod.client.renderer.item.HeldItemTint;
import mchorse.bbs_mod.client.rendering.armor.ArmorBends;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.IAnimator;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.cubic.animation.controller.ControllerView;
import mchorse.bbs_mod.cubic.bend.BendStrips;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vanilla.ElytraRenderer;
import mchorse.bbs_mod.cubic.render.vanilla.SoftArmorDebug;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintEquipmentPass;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Renders held items, worn armor/elytra, and head slot equipment anchored to a model's captured bone matrices.
 */
final class ModelFormEquipmentPass
{
    private final ModelForm form;
    private final MatrixCache bones;
    private final Supplier<IAnimator> animator;
    private final ModelFormSoftDraw softDraw;
    private final ElytraRenderer elytra = new ElytraRenderer();
    private final HeadSlotRenderer headSlot;
    private final ControllerItemRuntime controllerItems = new ControllerItemRuntime();
    private final ModelFormGeometry geometry;
    private PlayerAnimationEntity itemEntity;
    private boolean firstPerson;

    ModelFormEquipmentPass(ModelForm form, MatrixCache bones, ModelFormGeometry geometry, Supplier<IAnimator> animator, ModelFormSoftDraw softDraw)
    {
        this.form = form;
        this.bones = bones;
        this.geometry = geometry;
        this.animator = animator;
        this.softDraw = softDraw;
        this.headSlot = new HeadSlotRenderer(bones, geometry);
    }

    /** What is held in a hand: how, and where on the model. */
    private record Hold(EquipmentSlot slot, ModelTransformationMode mode, List<ArmorSlot> places)
    {
        static List<Hold> of(IEntity target, ModelInstance model)
        {
            boolean left = target.getPlayerAnimationState().has(PlayerAnimationState.LEFT_HANDED);
            ModelTransformationMode main = left ? ModelTransformationMode.THIRD_PERSON_LEFT_HAND : ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
            ModelTransformationMode off = left ? ModelTransformationMode.THIRD_PERSON_RIGHT_HAND : ModelTransformationMode.THIRD_PERSON_LEFT_HAND;

            return List.of(
                new Hold(EquipmentSlot.MAINHAND, main, left ? model.itemsOff : model.itemsMain),
                new Hold(EquipmentSlot.OFFHAND, off, left ? model.itemsMain : model.itemsOff)
            );
        }
    }

    /** Adds what is worn and held at a limb of a cubic model, where it is going to be drawn, for the geometry modifiers. */
    void measure(IEntity target, ModelInstance model, String limb, boolean ui, float transition, List<GeometryPiece.Part> out)
    {
        if (target == null)
        {
            return;
        }

        for (Hold hold : Hold.of(target, model))
        {
            ItemStack item = target.getEquipmentStack(hold.slot());

            if (item == null || item.isEmpty() || this.headSlot.showsSpyglass(target, model, hold.slot(), item))
            {
                continue;
            }

            for (ArmorSlot place : hold.places())
            {
                Matrix4f matrix = this.bones.get(place.group).attachment();

                if (matrix != null && LimbGeometrySource.limbOf(model, place.group).equals(limb))
                {
                    this.measureItem(target, model, place, hold.slot(), hold.mode(), item, matrix, ui, transition, out);
                }
            }
        }

        for (Map.Entry<ArmorType, ArmorSlot> entry : model.armorSlots.entrySet())
        {
            MatrixCacheEntry bone = this.bones.get(entry.getValue().group);

            if (bone.matrix() == null || !LimbGeometrySource.limbOf(model, entry.getValue().group).equals(limb))
            {
                continue;
            }

            boolean elytra = this.wearsElytra(target, entry.getKey(), ui);
            MatrixStack stack = new MatrixStack();

            MatrixStackUtils.multiply(stack, elytra ? bone.attachment() : bone.matrix());
            this.applyArmorTransform(stack, entry.getValue());

            if (elytra)
            {
                this.elytra.measure(stack, target, limb, out);
            }
            else
            {
                ActorEntityRenderer.armorRenderer.measure(stack, target, entry.getKey(), limb, out);
            }
        }

        this.headSlot.measure(target, model, limb, out);
    }

    private void measureItem(
        IEntity target, ModelInstance model, ArmorSlot place, EquipmentSlot slot, ModelTransformationMode mode, ItemStack item, Matrix4f matrix, boolean ui, float transition,
        List<GeometryPiece.Part> out
    )
    {
        MatrixStack stack = new MatrixStack();

        this.prepareItemEntity(target, model, item);
        this.placeItem(stack, matrix, target, model, place, slot, item, ui, transition);
        DrawnParts.item(
            out, LimbGeometrySource.limbOf(model, place.group), item, target.getWorld(), this.itemEntity, mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, stack
        );
    }

    /** @param bones the ones whose armor and items are drawn. The armor of a skinned model fades with its own bones */
    void render(IEntity target, Supplier<ShaderProgram> program, MatrixStack stack, ModelInstance model, Color color, int light, boolean ui, float transition, GlintTable glintTable, Predicate<String> bones)
    {
        Runnable held = () ->
        {
            for (Hold hold : Hold.of(target, model))
            {
                /* A spyglass in use is at the eye, and not in the hand */
                if (bones.test(model.getHeadBone()) || !this.headSlot.showsSpyglass(target, model, hold.slot(), target.getEquipmentStack(hold.slot())))
                {
                    List<ArmorSlot> places = hold.places().stream().filter((place) -> bones.test(place.group)).toList();

                    this.renderItems(target, model, stack, hold.slot(), hold.mode(), places, color, ui, OverlayTexture.DEFAULT_UV, light, transition);
                }
            }
        };
        Runnable worn = () ->
        {
            if (model.model instanceof BOBJModel bobj && bobj.getArmor() != null)
            {
                bobj.getArmor().render(target, stack, program, color, this.form.armorOpacity.get(), ui, light, OverlayTexture.DEFAULT_UV);
            }
            else
            {
                for (Map.Entry<ArmorType, ArmorSlot> entry : model.armorSlots.entrySet())
                {
                    if (bones.test(entry.getValue().group))
                    {
                        this.renderArmor(target, model, stack, entry.getKey(), entry.getValue(), color, OverlayTexture.DEFAULT_UV, light, transition, ui);
                    }
                }
            }
        };
        Runnable head = () ->
        {
            if (bones.test(model.getHeadBone()) && GlintContext.acceptsHost(model.getHeadBone()))
            {
                this.headSlot.render(target, model, stack, color, ui, OverlayTexture.DEFAULT_UV, light);
            }
        };

        held.run();

        if (SoftArmorDebug.ON)
        {
            this.logAnchors(model);
        }

        worn.run();
        head.run();

        /* The glint over what the limbs without geometry carry, when a Glint modifier asks for it */
        GlintEquipmentPass.render(GlintElementViews.baseOf(glintTable), color.a, (bone) -> !this.hasGeometry(model, bone), held, worn, head);
    }

    /** What is held, as it is seen from the eyes: in the hands of the model and nothing else. */
    void renderFirstPerson(IEntity target, MatrixStack stack, ModelInstance model, Color color, int light, float transition)
    {
        this.firstPerson = true;

        try
        {
            for (Hold hold : Hold.of(target, model))
            {
                this.renderItems(target, model, stack, hold.slot(), hold.mode(), hold.places(), color, false, OverlayTexture.DEFAULT_UV, light, transition);
            }
        }
        finally
        {
            this.firstPerson = false;
        }
    }

    /** The bone each armor slot is attached to, its ancestors and the nearest one with geometry: the limb the armor dresses. */
    private void logAnchors(ModelInstance model)
    {
        if (!(model.model instanceof Model cubic))
        {
            return;
        }

        for (Map.Entry<ArmorType, ArmorSlot> entry : model.armorSlots.entrySet())
        {
            ModelGroup anchor = null;

            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(entry.getValue().group))
                {
                    anchor = group;
                }
            }

            StringBuilder chain = new StringBuilder();
            String limb = "none";

            for (ModelGroup group = anchor; group != null; group = group.parent)
            {
                boolean geometry = !group.cubes.isEmpty() || !group.meshes.isEmpty();

                chain.append(group.id).append(geometry ? "(geometry)" : "").append(" < ");

                if (geometry && limb.equals("none"))
                {
                    limb = group.id;
                }
            }

            SoftArmorDebug.log("anchor type={} group={} found={} chain={} nearest limb with geometry={}", entry.getKey(), entry.getValue().group, anchor != null, chain, limb);
        }
    }

    /**
     * The opacity of the armor of a slot: it follows the opacity of the form only when the form, the anchor of the slot or
     * a group between it and the limb it is anchored to (its nearest ancestor with geometry, the limb included) asks for it,
     * and it takes the color alpha of that limb.
     */
    private float armorAlpha(ModelInstance model, ArmorSlot slot, float formAlpha)
    {
        boolean limbApplies = false;
        float limbAlpha = 1F;

        if (model.model instanceof Model cubic)
        {
            ModelGroup limb = null;

            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(slot.group))
                {
                    limb = group;
                }
            }

            /* The flag counts on the anchor of the slot itself and on every group up to the limb with geometry, so two
             * slots that hang from the same limb (the chest and the leggings) can also be told apart by their anchors. */
            ModelGroup geometry = null;

            for (ModelGroup group = limb; group != null && geometry == null; group = group.parent)
            {
                limbApplies |= group.armorOpacity;

                if (!group.cubes.isEmpty() || !group.meshes.isEmpty())
                {
                    geometry = group;
                }
            }

            if (geometry != null)
            {
                limb = geometry;
            }

            if (limb != null)
            {
                limbAlpha = limb.color.a;
            }
        }
        else if (model.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getAllBOBJBones())
            {
                if (bone.name.equals(slot.group))
                {
                    BOBJBone geometry = null;

                    for (BOBJBone parent = bone; parent != null; parent = parent.parentBone)
                    {
                        limbApplies |= parent.armorOpacity;

                        if (geometry == null && bobj.boneDeformsMesh(parent.index))
                        {
                            geometry = parent;
                        }
                    }

                    /* The limb is the nearest bone that deforms the mesh, as the nearest group with geometry is for a cubic model. */
                    if (geometry != null)
                    {
                        limbAlpha = geometry.alpha;
                    }
                }
            }
        }

        return SoftArmorPolicy.armorAlpha(this.form.armorOpacity.get(), limbApplies, formAlpha, limbAlpha);
    }

    /** Whether a bone of the model has geometry of its own: cubes or meshes, or for a BOBJ model, weights on the mesh. */
    private boolean hasGeometry(ModelInstance model, String bone)
    {
        if (model.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                if (group.id.equals(bone))
                {
                    return !group.cubes.isEmpty() || !group.meshes.isEmpty();
                }
            }
        }
        else if (model.model instanceof BOBJModel bobj)
        {
            for (BOBJBone candidate : bobj.getAllBOBJBones())
            {
                if (candidate.name.equals(bone))
                {
                    return bobj.boneDeformsMesh(candidate.index);
                }
            }
        }

        return false;
    }

    private void renderArmor(IEntity target, ModelInstance model, MatrixStack stack, ArmorType type, ArmorSlot armorSlot, Color color, int overlay, int light, float transition, boolean ui)
    {
        /* A glint redraw for some bones only: the armor anchored elsewhere is not part of it */
        if (!GlintContext.acceptsHost(armorSlot.group))
        {
            return;
        }

        List<SoftArmorPolicy.LimbPoint> limbs = this.softDraw.limbsOf(armorSlot.group);
        float armorAlpha = this.armorAlpha(model, armorSlot, color.a);

        /* A soft armor is drawn by the soft queues, which a glint-only redraw does not reach */
        if (GlintContext.isActive() && SoftArmorPolicy.isSoft(armorAlpha))
        {
            return;
        }

        boolean elytra = this.wearsElytra(target, type, ui);
        MatrixCacheEntry bone = this.bones.get(armorSlot.group);
        /* The wings hang whole from the half of the body that moves; the rest of the armor bends with its limb */
        Matrix4f matrix = elytra ? bone.attachment() : bone.matrix();

        if (matrix != null)
        {
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

            stack.push();

            GeometryStream stream = this.geometry.shape(stack, armorSlot.group, matrix, null);

            MatrixStackUtils.multiply(stack, matrix);
            this.applyArmorTransform(stack, armorSlot);

            CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

            try (IrisArmorHooks.Scope ignored = IrisArmorHooks.beginEquippedItem(target, target.getEquipmentStack(type.slot)))
            {
                consumers.deforming(stream, () ->
                {
                    if (elytra)
                    {
                        this.elytra.render(stack, consumers, target, light, transition, armorAlpha, ui, limbs);
                    }
                    else
                    {
                        MatrixStack armor = new MatrixStack();

                        this.applyArmorTransform(armor, armorSlot);

                        BendStrips bend = ArmorBends.of(model.model, this.bones, armorSlot.group, armor.peek().getPositionMatrix());

                        ActorEntityRenderer.armorRenderer.renderArmorSlot(stack, consumers, target, type.slot, type, light, armorAlpha, ui, limbs, bend);
                    }

                    consumers.draw();
                });
            }
            finally
            {
                /* The armor tints its vertices with a RecolorVertexConsumer, which leaves its color as the active one. */
                RecolorVertexConsumer.clearActiveColor();
                CustomVertexConsumerProvider.clearRunnables();
            }

            stack.pop();

            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    private boolean wearsElytra(IEntity target, ArmorType type, boolean ui)
    {
        return !ui && type == ArmorType.CHEST && target.getEquipmentStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
    }

    private void applyArmorTransform(MatrixStack stack, ArmorSlot slot)
    {
        MatrixStackUtils.applyTransform(stack, slot.transform);
        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180F));
    }

    /**
     * The game turns a thrown trident and a raised shield around to suit the arm poses of its own player. An animation
     * controller poses the arm for the item as it is at rest.
     */
    private static boolean keepsItemAtRest(ModelInstance model, ItemStack item)
    {
        return model.getAnimationController() != null && (item.isOf(Items.TRIDENT) || item.isOf(Items.SHIELD));
    }

    private void prepareItemEntity(IEntity target, ModelInstance model, ItemStack item)
    {
        if (target.getWorld() == null)
        {
            return;
        }

        if (this.itemEntity == null || this.itemEntity.getWorld() != target.getWorld())
        {
            this.itemEntity = new PlayerAnimationEntity(target);
        }

        this.itemEntity.prepare(target);
        this.itemEntity.setItemAtRest(keepsItemAtRest(model, item));
    }

    private ControllerView viewOf(IEntity target, boolean ui)
    {
        return this.firstPerson ? ControllerView.FIRST_PERSON : ControllerView.of(ui || target.isRenderingInUI());
    }

    /** @param matrix the one of the bone that holds the item */
    private void placeItem(MatrixStack stack, Matrix4f matrix, IEntity target, ModelInstance model, ArmorSlot place, EquipmentSlot slot, ItemStack item, boolean ui, float partial)
    {
        ControllerView view = this.viewOf(target, ui);
        Matrix4f hanging = ControllerItemRuntime.hang(model, item, matrix);

        if (hanging != null)
        {
            MatrixStackUtils.multiply(stack, hanging);

            return;
        }

        MatrixStackUtils.multiply(stack, matrix);
        this.controllerItems.place(stack, model, this.animator.get(), slot, item, view, partial);

        if (ControllerItemRuntime.standsInHand(model, item, view))
        {
            return;
        }

        stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90F));
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        stack.translate(0F, 0.125F, 0F);
        this.controllerItems.apply(stack, model, this.animator.get(), target, slot, item, view, partial);
        MatrixStackUtils.applyTransform(stack, place.transform);
    }

    private void renderItems(IEntity target, ModelInstance model, MatrixStack stack, EquipmentSlot slot, ModelTransformationMode mode, List<ArmorSlot> items, Color color, boolean ui, int overlay, int light, float partial)
    {
        ItemStack itemStack = target.getEquipmentStack(slot);

        if (itemStack != null && itemStack.isEmpty())
        {
            return;
        }

        if (GlintContext.acceptsHost(model.getHeadBone()) && this.headSlot.renderSpyglass(target, model, stack, slot, itemStack, color, ui, overlay, light))
        {
            return;
        }

        this.prepareItemEntity(target, model, itemStack);

        boolean left = mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND;
        ModelTransformationMode display = ControllerItemRuntime.standsInHand(model, itemStack, this.viewOf(target, ui)) ? ModelTransformationMode.NONE : mode;

        for (ArmorSlot armorSlot : items)
        {
            if (!GlintContext.acceptsHost(armorSlot.group))
            {
                continue;
            }

            Matrix4f matrix = this.bones.get(armorSlot.group).attachment();

            if (matrix != null)
            {
                CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

                stack.push();

                GeometryStream stream = this.geometry.shape(
                    stack, armorSlot.group, matrix, (out) -> this.measureItem(target, model, armorSlot, slot, mode, itemStack, matrix, ui, partial, out)
                );

                this.placeItem(stack, matrix, target, model, armorSlot, slot, itemStack, ui, partial);

                consumers.deforming(stream, () -> SoftItemDraw.run(target, itemStack, color.a, ui, stack, (placed) -> GlintLayers.fadedBy(color.a, () ->
                {
                    CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

                    long heldTint = HeldItemTint.begin(color);

                    try
                    {
                        consumers.setSubstitute(BBSRendering.getColorConsumer(color));

                        /* Sodium + color consumer quirk: some items need a zero-size oak button first. */
                        if (model.model instanceof BOBJModel)
                        {
                            placed.push();
                            placed.scale(0F, 0F, 0F);
                            MinecraftClient.getInstance().getItemRenderer().renderItem(null, new ItemStack(Items.OAK_BUTTON), mode, mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND, placed, consumers, target.getWorld(), light, overlay, 0);
                            consumers.draw();
                            placed.pop();
                        }

                        CastRod.during(CastRod.of(this.form, itemStack, slot == EquipmentSlot.OFFHAND ? RopeHand.OFF : RopeHand.MAIN), () ->
                            MinecraftClient.getInstance().getItemRenderer().renderItem(this.itemEntity, itemStack, display, left, placed, consumers, target.getWorld(), light, overlay, 0));
                        consumers.draw();
                        consumers.setSubstitute(null);
                    }
                    finally
                    {
                        HeldItemTint.end(heldTint);
                        CustomVertexConsumerProvider.clearRunnables();
                    }
                })));

                stack.pop();

                RenderSystem.enableDepthTest();
            }
        }
    }
}
