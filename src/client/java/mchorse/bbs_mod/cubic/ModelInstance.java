package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelOuterLayers;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.View;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.cubic.render.BentLimb;
import mchorse.bbs_mod.cubic.render.BentLimbCache;
import mchorse.bbs_mod.cubic.render.CubicCubeRenderer;
import mchorse.bbs_mod.cubic.render.CubicGroupDrawRenderer;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.CubicTextureRenderer;
import mchorse.bbs_mod.cubic.render.CubicVAOBuilderRenderer;
import mchorse.bbs_mod.cubic.render.CubicVAORenderer;
import mchorse.bbs_mod.cubic.render.OuterLayerPasses;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBobjHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMeshHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineShellSet;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class ModelInstance implements IModelInstance
{
    public final String id;
    public IModel model;
    public Animations animations;
    public ControllerProfile animationController;
    public Link texture;
    /** The Blockbench project this model was read from, or null. */
    public Link blockbenchProject;
    public Map<String, Link> materialTextures = Map.of();
    public Map<String, Link> materialDefaults = Map.of();
    public Map<String, String> materialNames = Map.of();
    public Map<String, String> materialOwners = Map.of();

    /* Model's additional properties */
    public String poseGroup;
    public boolean procedural;
    /** Whether the procedural animation keeps the tiny yaw and roll that vanilla gives the legs of a standing player (the legs a little apart). */
    public boolean proceduralLegNudge;
    public final ActionsConfig actions = new ActionsConfig();
    public boolean culling = true;
    public boolean onCpu;
    public String anchorGroup = "";

    public View view;

    public Vector3f scale = new Vector3f(1F);
    public float uiScale = 1F;
    public Pose sneakingPose = new Pose();

    public List<ArmorSlot> itemsMain = new ArrayList<>();
    public List<ArmorSlot> itemsOff = new ArrayList<>();
    public List<String> disabledBones = new ArrayList<>();
    public Map<String, String> pickingOverrides = new HashMap<>();
    public Map<String, String> flippedParts = new HashMap<>();
    public Map<ArmorType, ArmorSlot> armorSlots = new HashMap<>();

    public ArmorSlot fpMain;
    public ArmorSlot fpOffhand;

    private Map<ModelGroup, ModelVAO> vaos = new HashMap<>();
    /** The outer layers of a cubic model, looked for on the first draw. */
    private ModelOuterLayers outerLayers;
    private BoneBends bends = new BoneBends();
    private BentLimbCache bentLimbs = new BentLimbCache();
    /** The shells of the Outline (Geometry): made when a form of this model is drawn with one, deleted with the model. */
    private final OutlineShellSet outlineShells = new OutlineShellSet();
    private OutlineBobjHull bobjHull;
    /** The hulls of the meshes of the groups (the OBJ parts), made on the first request; a group with no mesh keeps {@code null} (see OutlineMeshHull). */
    private final Map<ModelGroup, OutlineMeshHull> meshHulls = new HashMap<>();
    /** The shape keys of the form drawn last, which the hulls of the meshes are posed by (a hull made later in the frame takes them too). */
    private ShapeKeys meshHullKeys;

    public ModelInstance(String id, IModel model, Animations animations, Link texture)
    {
        this.id = id;
        this.model = model;
        this.animations = animations;
        this.texture = texture;

        this.poseGroup = id;
    }

    @Override
    public boolean keepsProceduralLegNudge()
    {
        return this.proceduralLegNudge;
    }

    @Override
    public HeadLook getHeadLook()
    {
        return this.view == null ? IModelInstance.super.getHeadLook() : new HeadLook(this.view.headBone, this.view.constraint, this.view.pitch);
    }

    public List<String> getMaterialNames()
    {
        return this.model instanceof SceneModel scene ? scene.getMaterialNames() : this.materialDefaults.keySet().stream().sorted().toList();
    }

    public Link getMaterialTexture(String name)
    {
        return this.model instanceof SceneModel scene ? scene.getMaterialTexture(name) : this.materialDefaults.get(name);
    }

    @Override
    public IModel getModel()
    {
        return this.model;
    }

    @Override
    public Pose getSneakingPose()
    {
        return this.sneakingPose;
    }

    @Override
    public Animations getAnimations()
    {
        return this.animations;
    }

    @Override
    public ControllerProfile getAnimationController()
    {
        return this.animationController;
    }

    /** @return the hull of the outline (Geometry) of a BOBJ model, made on the first request; render thread only */
    public OutlineBobjHull getBobjHull(BOBJModel bobj)
    {
        if (this.bobjHull == null)
        {
            this.bobjHull = new OutlineBobjHull(bobj);
        }

        return this.bobjHull;
    }

    public OutlineShellSet getOutlineShells()
    {
        return this.outlineShells;
    }

    /**
     * Poses the hulls of the meshes with the shape keys of the form about to be drawn (see OutlineMeshHull#pose), before the outline of its meshes is drawn. The instance is shared by the forms of
     * a model, so each form poses them for itself.
     */
    public void poseMeshHulls(ShapeKeys keys)
    {
        this.meshHullKeys = keys;

        for (OutlineMeshHull hull : this.meshHulls.values())
        {
            if (hull != null)
            {
                hull.pose(keys);
            }
        }
    }

    /** @return the hull of the meshes of a group of the cubic model (made on the first request), or {@code null} when the group has none; render thread only */
    public OutlineMeshHull getMeshHull(ModelGroup group)
    {
        if (!(this.model instanceof Model cubic))
        {
            return null;
        }

        if (!this.meshHulls.containsKey(group))
        {
            OutlineMeshHull hull = OutlineMeshHull.of(cubic, group);

            if (hull != null)
            {
                hull.pose(this.meshHullKeys);
            }

            this.meshHulls.put(group, hull);
        }

        return this.meshHulls.get(group);
    }

    public Map<ModelGroup, ModelVAO> getVaos()
    {
        return this.vaos;
    }

    /** The geometry of a limb as its joint bends it now, or {@code null} when it is straight. */
    public BentLimb getBentLimb(ModelGroup group)
    {
        return this.bentLimbs.get(group, null);
    }

    /** The buffer to draw a limb from: the bent one while its joint is at an angle. {@code null} for a group without geometry. */
    public ModelVAO getDrawVao(ModelGroup group)
    {
        ModelVAO vao = this.vaos.get(group);
        BentLimb limb = vao == null ? null : this.getBentLimb(group);

        return limb == null ? vao : limb.getVao();
    }

    /** Puts the bends of this config on the bones. The model can be shared with an instance that has another config. */
    public void applyBends()
    {
        if (this.model instanceof Model model)
        {
            this.bends.apply(model);
        }
    }

    /** Draws the bent limbs from the shapes of another instance of the same model, which stays the one that deletes them. */
    public void borrowBentLimbs(ModelInstance owner)
    {
        this.bentLimbs = owner.bentLimbs;
    }

    public String getAnchor()
    {
        String anchor = this.model.getAnchor();

        if (this.anchorGroup.isEmpty() && !anchor.isEmpty())
        {
            return anchor;
        }

        return this.anchorGroup;
    }

    /**
     * Bones hidden from pose trees / pickers when {@link BBSSettings#applyModelBoneFilters} is on.
     * Empty when the setting is off so every bone stays selectable.
     */
    public List<String> getEffectiveDisabledBones()
    {
        if (!this.appliesBoneFilters())
        {
            return Collections.emptyList();
        }

        return this.disabledBones;
    }

    public boolean appliesBoneFilters()
    {
        return BBSSettings.applyModelBoneFilters != null && BBSSettings.applyModelBoneFilters.get();
    }

    public void applyConfig(MapType config)
    {
        if (config == null)
        {
            return;
        }

        this.actions.fromData(config.getMap("actions"));
        this.procedural = config.getBool("procedural", this.procedural);
        this.proceduralLegNudge = config.getBool("procedural_leg_nudge", this.proceduralLegNudge);
        this.culling = config.getBool("culling", this.culling);
        this.onCpu = config.getBool("on_cpu", this.onCpu);
        this.poseGroup = config.getString("pose_group", this.poseGroup);

        if (config.has("texture"))
        {
            this.texture = LinkUtils.create(config.get("texture"));
        }
        if (config.has("items_main"))
        {
            ListType list = config.get("items_main").asList();

            for (BaseType type : list)
            {
                ArmorSlot slot = new ArmorSlot();

                slot.fromData(type);
                this.itemsMain.add(slot);
            }
        }
        if (config.has("items_off"))
        {
            ListType list = config.get("items_off").asList();

            for (BaseType type : list)
            {
                ArmorSlot slot = new ArmorSlot();

                slot.fromData(type);
                this.itemsOff.add(slot);
            }
        }
        if (config.has("ui_scale")) this.uiScale = config.getFloat("ui_scale");
        if (config.has("scale")) this.scale = DataStorageUtils.vector3fFromData(config.getList("scale"), new Vector3f(1F));
        if (config.has("sneaking_pose", BaseType.TYPE_MAP))
        {
            this.sneakingPose = new Pose();
            this.sneakingPose.fromData(config.getMap("sneaking_pose"));
        }
        if (this.model instanceof Model model)
        {
            this.bends = new BoneBends(model, config);
            this.applyBends();
        }
        if (config.has("anchor")) this.anchorGroup = config.getString("anchor");
        if (config.has("disabledBones"))
        {
            ListType list = config.getList("disabledBones");

            for (BaseType type : list)
            {
                this.disabledBones.add(type.asString());
            }
        }
        if (config.has("picking_overrides"))
        {
            MapType map = config.getMap("picking_overrides");

            for (String key : map.keys())
            {
                String string = map.getString(key);

                if (!string.trim().isEmpty())
                {
                    this.pickingOverrides.put(key, string);
                }
            }
        }
        if (config.has("flipped_parts"))
        {
            MapType map = config.getMap("flipped_parts");

            for (String key : map.keys())
            {
                String string = map.getString(key);

                if (!string.trim().isEmpty())
                {
                    this.flippedParts.put(key, string);
                }
            }
        }
        if (config.has("armor_slots"))
        {
            MapType map = config.getMap("armor_slots");

            for (String key : map.keys())
            {
                try
                {
                    ArmorType type = ArmorType.valueOf(key.toUpperCase());
                    ArmorSlot slot = new ArmorSlot();

                    slot.fromData(map.getMap(key));
                    this.armorSlots.put(type, slot);
                }
                catch (Exception e)
                {}
            }
        }
        if (config.has("fp_main"))
        {
            this.fpMain = new ArmorSlot();
            this.fpMain.fromData(config.get("fp_main"));
        }
        if (config.has("fp_offhand"))
        {
            this.fpOffhand = new ArmorSlot();
            this.fpOffhand.fromData(config.get("fp_offhand"));
        }

        /* Optional look-at configuration */
        if (config.has("look_at", BaseType.TYPE_MAP))
        {
            this.view = new View();

            this.view.fromData(config.getMap("look_at"));
        }
    }

    public void setup()
    {
        if (this.model instanceof BOBJModel model)
        {
            MinecraftClient.getInstance().execute(model::setup);
        }

        /* VAOs should be only generated if there are no shape keys */
        if (!this.model.getShapeKeys().isEmpty())
        {
            return;
        }

        if (this.model instanceof Model model && !this.onCpu)
        {
            MinecraftClient.getInstance().execute(() ->
            {
                CubicRenderer.processRenderModel(new CubicVAOBuilderRenderer(this.vaos), null, new MatrixStack(), model);
            });
        }
    }

    public boolean isVAORendered()
    {
        return !this.vaos.isEmpty() || this.model instanceof BOBJModel;
    }

    public void delete()
    {
        if (this.model instanceof BOBJModel model)
        {
            model.delete();
        }

        for (ModelVAO value : this.vaos.values())
        {
            value.delete();
        }

        this.vaos.clear();
        this.outerLayers = null;
        this.bentLimbs.delete();
        this.outlineShells.delete();

        if (this.bobjHull != null)
        {
            this.bobjHull.delete();
            this.bobjHull = null;
        }

        for (OutlineMeshHull hull : this.meshHulls.values())
        {
            if (hull != null)
            {
                hull.delete();
            }
        }

        this.meshHulls.clear();
    }

    /* Rendering */

    public void fillStencilMap(StencilMap stencilMap, ModelForm form)
    {
        if (this.model instanceof Model model)
        {
            for (ModelGroup group : model.getOrderedGroups())
            {
                stencilMap.addPicking(form, this.getPickingBone(group.id));
            }
        }
        else if (this.model instanceof BOBJModel model)
        {
            for (BOBJBone orderedBone : model.getArmature().orderedBones)
            {
                stencilMap.addPicking(form, this.getPickingBone(orderedBone.name));
            }
        }
    }

    /**
     * Resolve a bone name for stencil picking, redirecting when {@code picking_overrides}
     * maps a mesh bone (e.g. {@code torso}) to an editable bone (e.g. {@code low_body}).
     * Skipped when {@link BBSSettings#applyModelBoneFilters} is off.
     */
    private String getPickingBone(String bone)
    {
        bone = this.materialOwners.getOrDefault(bone, bone);
        if (!this.appliesBoneFilters())
        {
            return bone;
        }

        return this.pickingOverrides.getOrDefault(bone, bone);
    }

    /** The bone that carries what the model wears on its head. */
    public String getHeadBone()
    {
        return this.view == null ? new View().headBone : this.view.headBone;
    }

    public void captureMatrices(MatrixCache bones)
    {
        if (this.model instanceof Model model)
        {
            MatrixStack stack = new MatrixStack();
            CubicMatrixRenderer renderer = new CubicMatrixRenderer(model);

            CubicRenderer.processRenderModel(renderer, null, stack, model);

            for (ModelGroup group : model.getAllGroups())
            {
                Matrix4f matrix = new Matrix4f(renderer.matrices.get(group.index));
                Matrix4f origin = new Matrix4f(renderer.origins.get(group.index));
                Matrix4f bend = group.createBendMatrix();
                Matrix4f attachment = bend == null ? null : new Matrix4f(matrix).mul(bend)
                    .translate(group.current.pivot.x / 16, group.current.pivot.y / 16, group.current.pivot.z / 16)
                    .rotateY(MathUtils.PI);

                matrix.translate(
                    group.current.pivot.x / 16,
                    group.current.pivot.y / 16,
                    group.current.pivot.z / 16
                );
                matrix.rotateY(MathUtils.PI);
                origin.translate(
                    group.current.pivot.x / 16,
                    group.current.pivot.y / 16,
                    group.current.pivot.z / 16
                );
                origin.rotateY(MathUtils.PI);
                bones.put(group.id, new MatrixCacheEntry(matrix, origin, null, attachment));
            }
        }
        else if (this.model instanceof BOBJModel model)
        {
            model.getArmature().setupMatrices();

            for (BOBJBone orderedBone : model.getArmature().orderedBones)
            {
                Matrix4f matrix = new Matrix4f();
                Matrix4f origin = new Matrix4f();

                matrix.rotateY(MathUtils.PI).mul(orderedBone.mat);
                origin.rotateY(MathUtils.PI).mul(orderedBone.originMat);
                bones.put(orderedBone.name, matrix, origin);
            }
        }
    }

    /**
     * The format the mesh is built in for a program: the one of the entity programs, or position and texture only for a
     * program that takes nothing else (the glint of vanilla). The renderers write every element of the entity format; a
     * builder ignores the ones its format does not have.
     */
    private static VertexFormat formatOf(Supplier<ShaderProgram> program)
    {
        ShaderProgram shader = program.get();

        if (shader != null && shader.getFormat() == VertexFormats.POSITION_TEXTURE)
        {
            return VertexFormats.POSITION_TEXTURE;
        }

        return VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys)
    {
        this.render(stack, program, color, light, overlay, stencilMap, keys, Map.of(), true);
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.render(stack, program, color, light, overlay, stencilMap, keys, textures, originalMaterials, MaterialDrawSettings.defaults());
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> program, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        if (this.model instanceof SceneModel scene)
        {
            scene.render(stack, program, color, light, overlay, stencilMap, keys, textures, originalMaterials, materials);
        }
        else if (this.model instanceof Model model)
        {
            boolean isVao = this.isVAORendered();
            CubicCubeRenderer renderProcessor = isVao
                ? new CubicVAORenderer(program.get(), this, light, overlay, stencilMap, keys)
                : new CubicCubeRenderer(light, overlay, stencilMap, keys).withBends(this.bentLimbs);

            renderProcessor.setColor(color.r, color.g, color.b, color.a);

            /* The marks of a pick or of an outline and the glint do not blend a layer over its base */
            boolean layered = isVao && stencilMap == null && !GlintModelPass.isDrawingLayer() && !OutlineCubeMarking.active();

            Map<String, Link> resolvedTextures = new HashMap<>(textures);
            for (Map.Entry<String, String> entry : this.materialNames.entrySet())
            {
                Link texture = materials.get(entry.getValue()).texture();
                if (texture != null) resolvedTextures.putIfAbsent(entry.getKey(), texture);
            }
            boolean perGroupMaterial = materials.table() != null && materials.table().needsPerGroup() || this.culling && model.hasDoubleSidedGroups();
            if (!resolvedTextures.isEmpty() || !this.materialNames.isEmpty() || originalMaterials && !this.materialTextures.isEmpty() || perGroupMaterial)
            {
                RenderSystem.setShader(program);
                CubicTextureRenderer textured = new CubicTextureRenderer(renderProcessor, resolvedTextures, originalMaterials ? this.materialTextures : Map.of(), isVao, program, materials, this.materialNames);

                this.renderLimbs(model, renderProcessor, textured, stack, layered && OuterLayerPasses.needed(materials, true));
            }
            else if (isVao)
            {
                this.renderLimbs(model, renderProcessor, renderProcessor, stack, layered && OuterLayerPasses.needed(materials, color.a < 1F));
            }
            else
            {
                RenderSystem.setShader(program);

                /* The glint takes its strength from one uniform and has no color slot: each group is drawn with the strength faded by its own alpha. An outline around every cube takes the mark of the group from one too */
                if (GlintModelPass.isDrawingLayer() || OutlineCubeMarking.active())
                {
                    CubicRenderer.processRenderModel(new CubicGroupDrawRenderer(renderProcessor, program, formatOf(program)), null, stack, model);

                    return;
                }

                BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, formatOf(program));
                CubicRenderer.processRenderModel(renderProcessor, builder, stack, model);
                BuiltBuffer built = builder.endNullable();

                if (built != null)
                {
                    /* With the hooks of a framebuffer form being filled, so the model writes its PBR there as the VAOs do */
                    FramebufferEmission.drawCpuMesh(built);
                }
            }
        }
        else if (this.model instanceof BOBJModel model)
        {
            BOBJModelVAO vao = model.getVao();

            if (vao != null)
            {
                stack.push();
                stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));

                vao.armature.setupMatrices();
                vao.updateMesh(stencilMap);
                vao.render(program.get(), stack, color.r, color.g, color.b, color.a, stencilMap, light, overlay, textures, materials);

                stack.pop();
            }
        }
    }

    /** Draws the limbs, with the outer layers of a skin after the rest when they can be translucent (see {@link OuterLayerPasses}). */
    private void renderLimbs(Model model, CubicCubeRenderer limbs, CubicCubeRenderer renderer, MatrixStack stack, boolean layered)
    {
        Runnable draw = () -> CubicRenderer.processRenderModel(renderer, null, stack, model);

        /* A model with an order of its own keeps it, and a group with both sides of its faces would undo the culling of the passes */
        if (!layered || !(limbs instanceof CubicVAORenderer buffers) || model instanceof ModelRenderOrder || model.hasDoubleSidedGroups())
        {
            draw.run();

            return;
        }

        if (this.outerLayers == null)
        {
            this.outerLayers = new ModelOuterLayers(model);
        }

        if (this.outerLayers.isEmpty())
        {
            draw.run();

            return;
        }

        buffers.setPass(this.outerLayers, false);
        OuterLayerPasses.run(stack, () ->
        {
            draw.run();
            buffers.setPass(this.outerLayers, true);
        }, draw);
    }
}
