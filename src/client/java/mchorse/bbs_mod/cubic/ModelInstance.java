package mchorse.bbs_mod.cubic;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.cubic.animation.ActionsConfig;
import mchorse.bbs_mod.cubic.animation.controller.ControllerProfile;
import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.LimbSkin;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelOuterLayers;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.cubic.ik.IKBones;
import mchorse.bbs_mod.cubic.ik.RigBones;
import mchorse.bbs_mod.cubic.model.ArmorSlot;
import mchorse.bbs_mod.cubic.model.ArmorType;
import mchorse.bbs_mod.cubic.model.View;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.cubic.render.CubicCubeRenderer;
import mchorse.bbs_mod.cubic.render.CubicGroupDrawRenderer;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.CubicTextureRenderer;
import mchorse.bbs_mod.cubic.render.CubicVAOBuilderRenderer;
import mchorse.bbs_mod.cubic.render.CubicVAORenderer;
import mchorse.bbs_mod.cubic.render.LimbBoxes;
import mchorse.bbs_mod.cubic.render.LimbMesh;
import mchorse.bbs_mod.cubic.render.LimbMeshes;
import mchorse.bbs_mod.cubic.render.LimbTriangles;
import mchorse.bbs_mod.cubic.render.OuterLayerPasses;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.outline.OutlineCubeMarking;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBobjHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMeshHull;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineShellSet;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.tween.PaintedFaces;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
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
    /** The limbs that get the bones an IK chain needs ({@link IKBones}). */
    public List<String> ikBones = new ArrayList<>();
    /** The eyes that get controls and the points of the curve of each chain ({@link RigBones}). */
    public List<String> ikLooks = new ArrayList<>();
    public Map<String, Integer> ikCurves = new LinkedHashMap<>();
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
    private LimbMeshes limbMeshes = new LimbMeshes(this::limbOf);
    /** The shells of the Outline (Geometry): made when a form of this model is drawn with one, deleted with the model. */
    private final OutlineShellSet outlineShells = new OutlineShellSet();
    private final LimbBoxes limbBoxes = new LimbBoxes();
    private final Map<ModelGroup, PaintedFaces> paintedFaces = new HashMap<>();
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
            this.bobjHull.shape(this.meshHullKeys);
        }

        return this.bobjHull;
    }

    public OutlineShellSet getOutlineShells()
    {
        return this.outlineShells;
    }

    /**
     * Poses the hulls of the meshes with the shape keys of the form about to be drawn (see OutlineMeshHull#pose and OutlineBobjHull#shape), before the outline of its meshes is drawn. The instance is shared by the forms of
     * a model, so each form poses them for itself.
     */
    public void poseMeshHulls(ShapeKeys keys)
    {
        this.meshHullKeys = keys;

        if (this.bobjHull != null)
        {
            this.bobjHull.shape(keys);
        }

        for (OutlineMeshHull hull : this.meshHulls.values())
        {
            if (hull != null)
            {
                hull.pose(keys);
            }
        }
    }

    /** @return what runs a draw that is made later with the shape keys the hulls have now: other forms of the model are drawn before it */
    public Consumer<Runnable> captureHullKeys()
    {
        ShapeKeys keys = this.meshHullKeys == null ? null : this.meshHullKeys.copy();

        return (draw) ->
        {
            this.poseMeshHulls(keys);
            draw.run();
        };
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

    /** @return the limb a bone is (the groups an importer made of the materials of a limb are that limb), or an empty text when the model does not have it */
    public String limbOf(String bone)
    {
        String owner = this.materialOwners.get(bone);

        if (owner != null && this.model.getBone(owner) != null)
        {
            return owner;
        }

        return this.model.getBone(bone) == null ? "" : bone;
    }

    /** The faces of a group at rest with where they are on their image, always the same ones. */
    public PaintedFaces getPaintedFaces(ModelGroup group)
    {
        return this.paintedFaces.computeIfAbsent(group, (key) ->
        {
            LimbTriangles faces = LimbTriangles.of(key, key.owner, null);

            return new PaintedFaces(faces.positions(), faces.uvs());
        });
    }

    /** The geometry of a limb as its joint and the geometry modifiers leave it now, {@code null} when it is as at rest. What it loses is there: who draws it leaves it out. */
    public LimbMesh getLimbMesh(ModelGroup group)
    {
        return this.limbMeshes.get(group, null);
    }

    /**
     * @param skins what each limb is drawn with
     * @return how small something stuck to the surface of the model can be, in blocks, or 0 for any size
     */
    public float getGrain(Function<ModelGroup, LimbSkin> skins)
    {
        return this.model instanceof Model cubic ? this.limbMeshes.getGrain(cubic, skins) : 0F;
    }

    /** The box around the faces of a limb as its joint leaves it, whatever the geometry modifiers do, in the space they are drawn in; {@code null} for one without faces. */
    public AABB getLimbBox(ModelGroup group)
    {
        LimbMesh limb = this.limbMeshes.getBent(group);

        if (limb == null)
        {
            return this.limbBoxes.get(group);
        }

        float[] box = limb.getBox();

        return box == null ? null : AABB.fromTwoPoints(box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    /** The buffer to draw a limb from, as it is now ({@link #getLimbMesh}). {@code null} for a group without geometry, or with none of it left. */
    public ModelVAO getDrawVao(ModelGroup group)
    {
        ModelVAO vao = this.vaos.get(group);
        LimbMesh limb = vao == null ? null : this.getLimbMesh(group);

        return limb == null ? vao : limb.getVertexCount() == 0 ? null : limb.getVao();
    }

    /** Puts the bends of this config on the bones. The model can be shared with an instance that has another config. */
    public void applyBends()
    {
        if (this.model instanceof Model model)
        {
            this.bends.apply(model);
        }
    }

    /** Adds the bones for the IK the config asks for. Only right after loading, before the model is shared or drawn. */
    public void createIKBones()
    {
        if (!this.ikBones.isEmpty() && this.model instanceof Model model)
        {
            IKBones.create(model, this.ikBones);
            this.applyBends();
        }

        if ((!this.ikLooks.isEmpty() || !this.ikCurves.isEmpty()) && this.model instanceof Model model)
        {
            RigBones.create(model, this.ikLooks, this.ikCurves);
            this.applyBends();
        }
    }

    /** Draws the limbs from the shapes of another instance of the same model, which stays the one that deletes them. */
    public void borrowLimbMeshes(ModelInstance owner)
    {
        this.limbMeshes = owner.limbMeshes;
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
        if (config.has(IKBones.KEY))
        {
            this.ikBones.clear();

            for (BaseType type : config.getList(IKBones.KEY))
            {
                this.ikBones.add(type.asString());
            }
        }
        if (config.has(RigBones.LOOKS_KEY))
        {
            this.ikLooks.clear();

            for (BaseType type : config.getList(RigBones.LOOKS_KEY))
            {
                this.ikLooks.add(type.asString());
            }
        }
        if (config.has(RigBones.CURVES_KEY))
        {
            MapType curves = config.getMap(RigBones.CURVES_KEY);

            this.ikCurves.clear();

            for (String tip : curves.keys())
            {
                this.ikCurves.put(tip, curves.getInt(tip));
            }
        }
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
        this.limbMeshes.delete();
        this.outlineShells.delete();
        this.limbBoxes.clear();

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
    private static VertexFormat formatOf(ShaderProgram shader)
    {
        if (BBSShaders.isPositionTextureProgram(shader))
        {
            return Holes.areSupportedBy(shader) ? PlacedFormats.of(VertexFormats.POSITION_TEXTURE) : VertexFormats.POSITION_TEXTURE;
        }

        return VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> programSupplier, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys)
    {
        this.render(stack, programSupplier, color, light, overlay, stencilMap, keys, Map.of(), true);
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> programSupplier, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.render(stack, programSupplier, color, light, overlay, stencilMap, keys, textures, originalMaterials, MaterialDrawSettings.defaults());
    }

    public void render(MatrixStack stack, Supplier<ShaderProgram> programSupplier, Color color, int light, int overlay, StencilMap stencilMap, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        ShaderProgram program = programSupplier != null ? programSupplier.get() : BBSShaders.getModel();

        if (program == null || program == ShaderProgram.INVALID)
        {
            return;
        }

        boolean surfacePass = program == BBSShaders.getGlowCapture()
            || program == BBSShaders.getSurfaceEmission(false) || program == BBSShaders.getSurfaceEmission(true);

        if (this.model instanceof SceneModel scene)
        {
            scene.render(stack, () -> program, color, light, overlay, stencilMap, keys, textures, originalMaterials, materials);
        }
        else if (this.model instanceof Model model)
        {
            boolean isVao = this.isVAORendered();
            CubicCubeRenderer renderProcessor = isVao
                ? new CubicVAORenderer(program, this, light, overlay, stencilMap, keys)
                : new CubicCubeRenderer(light, overlay, stencilMap, keys).withMeshes(this.limbMeshes, program);

            renderProcessor.setColor(color.r, color.g, color.b, color.a);

            /* The marks of a pick or of an outline and the glint do not blend a layer over its base */
            boolean layered = isVao && stencilMap == null && !GlintModelPass.isDrawingLayer() && !GlintModelPass.isDrawing(() -> program) && !OutlineCubeMarking.active();

            Map<String, Link> resolvedTextures = new HashMap<>(textures);
            for (Map.Entry<String, String> entry : this.materialNames.entrySet())
            {
                Link texture = materials.get(entry.getValue()).texture();
                if (texture != null) resolvedTextures.putIfAbsent(entry.getKey(), texture);
            }
            boolean perGroupMaterial = materials.table() != null && materials.table().needsPerGroup() || this.culling && model.hasDoubleSidedGroups();
            boolean textured = !resolvedTextures.isEmpty() || !this.materialNames.isEmpty() || originalMaterials && !this.materialTextures.isEmpty() || perGroupMaterial;
            CubicCubeRenderer selected = textured
                ? new CubicTextureRenderer(renderProcessor, resolvedTextures, originalMaterials ? this.materialTextures : Map.of(), isVao, program, surfacePass, materials, this.materialNames)
                : renderProcessor;
            if (isVao)
            {
                boolean passes = layered && OuterLayerPasses.needed(materials, textured || color.a < 1F);

                /* Share the retained draw scope across all materials and parts. */
                try (ShaderDrawScope scope = new ShaderDrawScope(program,
                    new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix())))
                {
                    ((CubicVAORenderer) renderProcessor).setDrawScope(scope);
                    this.renderLimbs(model, renderProcessor, selected, stack, passes);
                }
            }
            else if (textured)
            {
                this.renderLimbs(model, renderProcessor, selected, stack, false);
            }
            else
            {
                /* The glint takes its strength from one uniform and has no color slot: each group is drawn with the strength faded by its own alpha. An outline around every cube takes the mark of the group
                 * from one too, and so do the holes of a dissolve, which each limb has its own of */
                if (GlintModelPass.isDrawingLayer() || OutlineCubeMarking.active() || model.getAllGroups().stream().anyMatch((group) -> group.shape != null && group.shape.holed() != null && group.shape.holed().order() != null))
                {
                    CubicRenderer.processRenderModel(new CubicGroupDrawRenderer(renderProcessor, () -> program, BBSShaders.pipelineOf(program).getVertexFormat()), null, stack, model);

                    return;
                }

                BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, formatOf(program));
                CubicRenderer.processRenderModel(renderProcessor, builder, stack, model);
                BuiltBuffer built = builder.endNullable();
                if (built != null)
                {
                    /* Offscreen captures select their own shader; world draws retain Iris routing. */
                    if (BBSRendering.isRenderingOffscreen() || surfacePass || program != BBSShaders.getModel())
                    {
                        ImmediateDraw.draw(built, BBSShaders.pipelineOf(program), program, surfacePass);
                    }
                    else
                    {
                        ImmediateDraw.draw(built, BBSShaders.modelPipeline);
                    }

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
                vao.render(program, stack, color.r, color.g, color.b, color.a, stencilMap, light, overlay, textures, materials);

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
