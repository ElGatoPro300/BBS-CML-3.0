package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.CameraUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.locks.UIModelBlockLockSection;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.ReadOnlyOverlay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.IFlightSupported;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.forms.UIToggleEditorEvent;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.events.UIRemovedEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.model_blocks.camera.ImmersiveModelBlockCameraController;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UIModelBlockPanel extends UIDashboardPanel implements IFlightSupported, GizmoViewport
{
    public static boolean toggleRendering;
    private static float treeWidth = 0.22F;
    private static final EquipmentSlot[] EQUIPMENT_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /* Right sidebar (Container for Outliner and Inspector) */
    public UIElement rightSidebar;
    public UIElement outliner;
    public UIElement outlinerHeader;
    public UIDraggable outlinerSplitter;
    public float outlinerSplitRatio = 0.35F;

    public UIModelBlockEntityList modelBlocks;
    public UIScrollView scrollView;
    public UINestedEdit pickEdit;
    public UIToggle enabled;
    public UIToggle shadow;
    public UIToggle global;
    public UIToggle lookAt;
    public final UIModelBlockLockSection lockSection = new UIModelBlockLockSection(
        () -> this.modelBlock,
        () -> this.scrollView.resize()
    );
    public final Map<EquipmentSlot, UIItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
    public UIPropTransform transform;

    public UIIcon teleport;
    public UIIcon toggleSidebar;
    public UIElement icons;

    private ModelBlockEntity modelBlock;
    private ModelBlockEntity hovered;
    private Vector3f mouseDirection = new Vector3f();

    private Set<ModelBlockEntity> toSave = new HashSet<>();

    private ImmersiveModelBlockCameraController cameraController;
    private UIElement keyDude;

    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final StencilMap stencilMap = new StencilMap();
    private final GizmoInteraction gizmo = new GizmoInteraction(this);
    private final Matrix4f lastProjection = new Matrix4f();
    private final Matrix4f lastView = new Matrix4f();
    /** Camera-relative block placement (no unreliable world stack); composed at UI draw. */
    private final Matrix4f gizmoPlacement = new Matrix4f();
    private final Matrix4f gizmoComposed = new Matrix4f();
    private boolean hasGizmoPlacement;
    private final ModelBlockUndoHandler undoHandler = new ModelBlockUndoHandler(new ModelBlockUndoHost());
    private WorldRenderContext worldRenderContext;

    public UIModelBlockPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.keyDude = new UIElement().noCulling();
        this.keyDude.keys().register(Keys.MODEL_BLOCKS_MOVE_TO, () ->
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            Camera camera = mc.gameRenderer.getCamera();
            BlockHitResult blockHitResult = RayTracing.rayTrace(mc.world, camera.getCameraPos(), RayTracing.fromVector3f(this.mouseDirection), 512F);

            if (blockHitResult.getType() != HitResult.Type.MISS)
            {
                Vec3d hit = blockHitResult.getPos();
                BlockPos pos = this.modelBlock.getPos();

                this.undoHandler.capture(() ->
                {
                    this.modelBlock.getProperties().getTransform().translate.set(
                        hit.x - pos.getX() - 0.5F, hit.y - pos.getY(), hit.z - pos.getZ() - 0.5F);
                    this.fillData();
                });
            }
        }).active(() -> this.modelBlock != null);

        /* Right sidebar (Container for Outliner and Inspector) */
        this.rightSidebar = new UIElement();
        this.rightSidebar.relative(this).x(1F).w(treeWidth).minW(200).h(1F).anchorX(1F);

        /* Outliner zone (Top) */
        this.outliner = new UIElement();
        this.outliner.relative(this.rightSidebar).w(1F).h(this.outlinerSplitRatio);

        this.teleport = new UIIcon(Icons.MOVE_TO, (b) -> this.teleport());
        this.teleport.tooltip(UIKeys.MODEL_BLOCKS_KEYS_TELEPORT, Direction.BOTTOM);
        this.teleport.setEnabled(false);

        this.outlinerHeader = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 1, outline);
                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
        this.outlinerHeader.relative(this.outliner).w(1F).h(20);

        UILabel title = UI.label(UIKeys.MODEL_BLOCKS_TITLE).color(Colors.GRAY);
        title.relative(this.outlinerHeader).x(6).y(6);
        this.teleport.relative(this.outlinerHeader).x(1F).y(0).w(20).h(20).anchorX(1F);
        this.outlinerHeader.add(title, this.teleport);

        this.modelBlocks = new UIModelBlockEntityList((l) -> this.fill(l.get(0), false));
        this.modelBlocks.context((menu) ->
        {
            if (this.modelBlock != null) menu.action(UIKeys.MODEL_BLOCKS_KEYS_TELEPORT, this::teleport);
        });
        this.modelBlocks.relative(this.outliner).y(20).w(1F).h(1F, -20);
        this.outliner.add(this.outlinerHeader, this.modelBlocks);

        /* Outliner horizontal splitter */
        this.outlinerSplitter = new UIDraggable((context) ->
        {
            int diff = context.mouseY - this.rightSidebar.area.y;
            float f = diff / (float) this.rightSidebar.area.h;

            this.outlinerSplitRatio = MathUtils.clamp(f, 0.15F, 0.85F);
            this.updateSidebarSplit();
        });
        this.outlinerSplitter.rendering((context) ->
        {
            int mx = this.outlinerSplitter.area.mx();
            int my = this.outlinerSplitter.area.my();

            context.batcher.box(mx - 15, my, mx + 15, my + 1, Colors.A50 | Colors.WHITE);
        });
        this.outlinerSplitter.hoverOnly().relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(6).anchor(0F, 0.5F);

        /* Inspector zone (Bottom) */
        this.pickEdit = new UINestedEdit((editing) ->
        {
            UIFormPalette palette = UIFormPalette.open(this, editing, this.modelBlock.getProperties().getForm(), (f) ->
            {
                this.undoHandler.beginCapture();
                this.pickEdit.setForm(f);
                this.modelBlock.getProperties().setForm(f);

                /* While the nested form editor is open, keep the live form and defer network
                 * sync (round-trip fromData would replace the instance the editor mutates). */
                if (this.isEditing(this.modelBlock))
                {
                    this.toSave.add(this.modelBlock);
                }

                /* Always finish so a later gizmo drag cannot keep the pre-form snapshot and
                 * merge form+transform into one undo step (2.2). */
                this.undoHandler.endCapture();
            });

            palette.immersive();
            palette.editor.keys().register(Keys.MODEL_BLOCKS_TOGGLE_RENDERING, () -> toggleRendering = !toggleRendering);
            palette.editor.renderer.full(dashboard.getRoot());
            palette.editor.renderer.setTarget(this.modelBlock.getEntity());
            ModelBlockEntity previewBlock = this.modelBlock;
            palette.editor.renderer.setPreviewLight(() -> BBSRendering.resolveModelBlockLight(previewBlock));
            /* 2.2: F7 shows the world mesh via the entity renderer; keep gizmos/picking when
             * gizmos_world_rendering is on, but hide the preview form mesh so it does not cover the world. */
            palette.editor.renderer.setRenderForm(() ->
                !toggleRendering || BBSSettings.gizmosWorldRendering.get());
            palette.editor.renderer.setRenderFormMesh(() -> !toggleRendering);
            palette.getEvents().register(UIToggleEditorEvent.class, (e) ->
            {
                if (e.editing)
                {
                    this.addCameraController(palette);
                }
                else
                {
                    this.removeCameraController();
                }
            });
            palette.getEvents().register(UIRemovedEvent.class, (e) ->
            {
                this.rightSidebar.setVisible(true);
            });

            palette.resize();

            if (editing)
            {
                this.addCameraController(palette);
            }

            this.rightSidebar.setVisible(false);
        });
        this.pickEdit.keybinds();

        this.enabled = new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setEnabled(b.getValue()));
        });
        this.shadow = new UIToggle(UIKeys.MODEL_BLOCKS_SHADOW, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setShadow(b.getValue()));
        });
        this.global = new UIToggle(UIKeys.MODEL_BLOCKS_GLOBAL, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() ->
            {
                this.modelBlock.getProperties().setGlobal(b.getValue());
                MinecraftClient.getInstance().worldRenderer.reload();
            });
        });
        this.lookAt = new UIToggle(UIKeys.CAMERA_PANELS_LOOK_AT, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setLookAt(b.getValue()));
        });

        for (EquipmentSlot slot : EQUIPMENT_SLOTS)
        {
            this.equipment.put(slot, new UIItemStack((stack) ->
            {
                if (this.modelBlock == null) return;
                this.undoHandler.capture(() -> this.modelBlock.getProperties().setEquipment(slot, stack));
            }));
        }

        this.transform = new UIPropTransform();
        this.transform.callbacks(this.undoHandler::beginCapture, this.undoHandler::endCapture);
        this.transform.hotkeyDrag(() -> new ModelBlockGizmoDrag(this).build(this.transform));
        this.transform.enableHotkeys();
        this.registerViewportGizmoHotkeys();

        this.scrollView = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING,
            this.pickEdit,
            UI.label(UIKeys.FORMS_EDITOR_FORM).background().marginTop(UIConstants.SECTION_GAP),
            this.enabled,
            this.shadow,
            this.global,
            this.lookAt,
            this.lockSection,
            UI.label(UIKeys.MODEL_BLOCKS_EQUIPMENT).background().marginTop(UIConstants.SECTION_GAP),
            UI.row(UIConstants.MARGIN, this.equipmentColumn(EquipmentSlot.MAINHAND, UIKeys.MODELS_ITEMS_MAIN), this.equipmentColumn(EquipmentSlot.OFFHAND, UIKeys.MODELS_ITEMS_OFF), this.equipmentColumn(EquipmentSlot.HEAD, UIKeys.MODEL_BLOCKS_ARMOR_HEAD)),
            UI.row(UIConstants.MARGIN, this.equipmentColumn(EquipmentSlot.CHEST, UIKeys.MODEL_BLOCKS_ARMOR_CHEST), this.equipmentColumn(EquipmentSlot.LEGS, UIKeys.MODEL_BLOCKS_ARMOR_LEGS), this.equipmentColumn(EquipmentSlot.FEET, UIKeys.MODEL_BLOCKS_ARMOR_FEET)),
            UI.label(UIKeys.FORMS_EDITORS_TRANSFORMS).background().marginTop(UIConstants.SECTION_GAP),
            this.transform
        );
        this.scrollView.scroll.opposite().cancelScrolling();
        this.scrollView.relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);

        UIRenderable background = new UIRenderable((context) ->
        {
            if (this.rightSidebar.isVisible())
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.rightSidebar.area);
                }
                else
                {
                    this.rightSidebar.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.ex(), this.rightSidebar.area.y + 1, outline);
                context.batcher.box(this.rightSidebar.area.x, this.rightSidebar.area.y, this.rightSidebar.area.x + 1, this.rightSidebar.area.ey(), outline);
                int sy = this.outliner.area.ey();
                context.batcher.box(this.rightSidebar.area.x, sy, this.rightSidebar.area.ex(), sy + 1, outline);
            }
        });

        UIDraggable draggable = new UIDraggable((context) ->
        {
            int diff = this.area.ex() - context.mouseX;
            float f = diff / (float) this.area.w;

            treeWidth = MathUtils.clamp(f, 0.15F, 0.55F);

            this.rightSidebar.w(treeWidth).resize();
            this.resize();
        });
        draggable.hoverOnly().rendering((context) -> {});
        draggable.relative(this.rightSidebar).x(0F).y(0F).w(6).h(1F).anchor(0.5F, 0F);

        this.toggleSidebar = new UIIcon(() -> (this.rightSidebar != null && this.rightSidebar.isVisible()) ? Icons.RIGHTLOAD : Icons.LEFTLOAD, (b) ->
        {
            this.rightSidebar.toggleVisible();
            this.resize();
        });
        this.toggleSidebar.tooltip(UIKeys.FORMS_EDITOR_TOGGLE_TREE, Direction.RIGHT);

        this.icons = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
        this.icons.column(0).vertical().stretch().height(20);
        this.icons.add(this.toggleSidebar);
        this.icons.relative(this).x(8).y(1F, -8).w(20).h(20).anchorY(1F);

        this.rightSidebar.add(background, this.outliner, this.outlinerSplitter, this.scrollView, draggable);
        this.add(this.rightSidebar, this.icons);
        this.add(new UIUndoKeys(this::undo, this::redo).full(this));

        this.fill(null, false);

        this.keys().register(Keys.MODEL_BLOCKS_TELEPORT, this::teleport);
    }

    /** A labelled slot of the equipment grid, a third of the row wide. */
    private UIElement equipmentColumn(EquipmentSlot slot, IKey label)
    {
        UIElement column = UI.column(2, UI.label(label), this.equipment.get(slot));

        column.w(1F / 3F, -3);

        return column;
    }

    public void undo()
    {
        if (this.undoHandler.undo())
        {
            UIUtils.playClick();
        }
    }

    public void redo()
    {
        if (this.undoHandler.redo())
        {
            UIUtils.playClick();
        }
    }

    /**
     * Transform keys on {@link #transform} only register while the pointer is over the
     * sidebar; these mirror G/S/R for 3D viewport gizmo edits ({@link #canUseGizmo()}).
     */
    private void registerViewportGizmoHotkeys()
    {
        IKey category = UIKeys.TRANSFORMS_KEYS_CATEGORY;

        this.keys().register(Keys.TRANSFORMATIONS_TRANSLATE, () -> this.transform.getGesture().enableMode(TransformOp.TRANSLATE))
            .active(this::canUseGizmo).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_SCALE, () -> this.transform.getGesture().enableMode(TransformOp.SCALE))
            .active(this::canUseGizmo).category(category);
        this.keys().register(Keys.TRANSFORMATIONS_ROTATE, () -> this.transform.getGesture().enableMode(TransformOp.ROTATE))
            .active(this::canUseGizmo).category(category);
    }

    private void updateSidebarSplit()
    {
        this.outliner.h(this.outlinerSplitRatio);
        this.outlinerSplitter.y(this.outlinerSplitRatio);
        this.scrollView.y(this.outlinerSplitRatio).h(1F - this.outlinerSplitRatio);
        this.rightSidebar.resize();
    }

    private void teleport()
    {
        if (this.modelBlock != null)
        {
            BlockPos pos = this.modelBlock.getPos();

            PlayerUtils.teleport(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            UIUtils.playClick();
        }
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();
        this.rightSidebar.minW(200);
    }

    @Override
    public boolean supportsRollFOVControl()
    {
        return false;
    }

    @Override
    public void appear()
    {
        super.appear();

        this.getContext().menu.main.add(this.keyDude);
        this.dashboard.orbitKeysUI.setEnabled(() -> this.getChildren(UIFormPalette.class).isEmpty());

        if (this.cameraController != null)
        {
            BBSModClient.getCameraController().add(this.cameraController);
        }
    }

    @Override
    public void disappear()
    {
        super.disappear();

        this.keyDude.removeFromParent();
        this.dashboard.orbitKeysUI.setEnabled(null);

        if (this.cameraController != null)
        {
            BBSModClient.getCameraController().remove(this.cameraController);
        }
    }

    public ModelBlockEntity getModelBlock()
    {
        return this.modelBlock;
    }

    private void addCameraController(UIFormPalette palette)
    {
        if (this.cameraController == null)
        {
            this.cameraController = new ImmersiveModelBlockCameraController(palette.editor.renderer, this.modelBlock);

            BBSModClient.getCameraController().add(this.cameraController);

            Transform transform = this.modelBlock.getProperties().getTransform().copy();

            transform.translate.set(0F, 0F, 0F);
            palette.editor.renderer.setTransform(new Matrix4f(transform.createMatrix()));
        }
    }

    private void removeCameraController()
    {
        if (this.cameraController != null)
        {
            BBSModClient.getCameraController().remove(this.cameraController);

            this.cameraController = null;
        }
    }

    @Override
    public boolean needsBackground()
    {
        return false;
    }

    @Override
    public boolean canPause()
    {
        return false;
    }

    @Override
    public void open()
    {
        super.open();

        this.updateList();

        if (this.modelBlock != null && this.modelBlock.isRemoved())
        {
            this.fill(null, true);
        }
    }

    @Override
    public void close()
    {
        super.close();

        this.removeCameraController();

        for (ModelBlockEntity entity : this.toSave)
        {
            this.save(entity);
        }

        this.toSave.clear();
    }

    private void updateList()
    {
        this.modelBlocks.clear();

        for (ModelBlockEntity modelBlock : BBSRendering.capturedModelBlocks)
        {
            this.modelBlocks.add(modelBlock);
        }

        this.fill(this.modelBlock, true);
    }

    public void fill(ModelBlockEntity modelBlock, boolean select)
    {
        if (this.isModelBlockLocked(modelBlock))
        {
            AssetLockUi.notifyModelBlockLocked(this.getContext());
            modelBlock = null;
        }

        if (modelBlock != null)
        {
            this.toSave.add(modelBlock);
        }

        if (this.modelBlock != modelBlock)
        {
            this.undoHandler.reset();
        }

        this.modelBlock = modelBlock;

        if (modelBlock != null)
        {
            this.fillData();
        }

        this.lockSection.refresh();
        this.scrollView.setVisible(modelBlock != null);
        if (this.teleport != null)
        {
            this.teleport.setEnabled(modelBlock != null);
        }

        if (select)
        {
            this.modelBlocks.setCurrentScroll(modelBlock);
        }
    }

    private void fillData()
    {
        ModelProperties properties = this.modelBlock.getProperties();

        this.pickEdit.setForm(properties.getForm());
        this.transform.setTransform(properties.getTransform());
        this.enabled.setValue(properties.isEnabled());
        this.shadow.setValue(properties.isShadow());
        this.global.setValue(properties.isGlobal());
        this.lookAt.setValue(properties.isLookAt());

        for (EquipmentSlot slot : EQUIPMENT_SLOTS)
        {
            this.equipment.get(slot).setStack(properties.getEquipment(slot));
        }
    }

    private boolean isModelBlockLocked(ModelBlockEntity entity)
    {
        return entity != null
            && !AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, AssetLockManager.modelBlockId(entity.getWorld(), entity.getPos()));
    }

    private void save(ModelBlockEntity modelBlock)
    {
        if (modelBlock != null && BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS) && !this.isModelBlockLocked(modelBlock))
        {
            ClientNetwork.sendModelBlockForm(modelBlock.getPos(), modelBlock);
        }
    }

    private void saveIfNotEditing(ModelBlockEntity modelBlock)
    {
        if (modelBlock != null && !this.isEditing(modelBlock)
            && BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS)
            && !this.isModelBlockLocked(modelBlock))
        {
            this.save(modelBlock);
        }
    }

    public boolean canUseGizmo()
    {
        return this.modelBlock != null && UIBaseMenu.shouldRenderAxes() && !Window.isAltPressed()
            && !this.isEditing(this.modelBlock)
            && BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS)
            && !this.isModelBlockLocked(this.modelBlock);
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.lastProjection;
    }

    /**
     * Full menu viewport â€” the block gizmo is drawn on the full-screen world view.
     * Using {@link #area} (panel under the dashboard menu bar) desyncs capture vs draw
     * and makes the gizmo jump when the cursor enters the top chrome (2.2 contract).
     */
    @Override
    public Area getGizmoArea()
    {
        UIContext context = this.getContext();

        return context != null ? context.menu.viewport : this.area;
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {}

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (this.modelBlock == null || !this.canUseGizmo())
        {
            return false;
        }

        GizmoDrag drag = new ModelBlockGizmoDrag(this).build(this.transform);

        return drag != null && Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.transform, drag);
    }

    public Matrix4f getLastProjection()
    {
        return this.lastProjection;
    }

    public Matrix4f getLastView()
    {
        return this.lastView;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (super.subMouseClicked(context))
        {
            return true;
        }

        if (this.canUseGizmo() && (this.gizmo.mouseClickedHandle(context)
            || (!Window.isCtrlPressed() && !Window.isShiftPressed() && this.gizmo.mouseClickedSphere(context))))
        {
            return true;
        }

        if (this.hovered != null && context.mouseButton == 0 && BBSSettings.clickModelBlocks.get())
        {
            this.fill(this.hovered, true);
        }

        return false;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (context.mouseButton == 0)
        {
            this.gizmo.mouseReleased(context);
            this.gizmo.stop();
        }

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        String label = UIKeys.FILM_CONTROLLER_SPEED.format(this.dashboard.orbit.speed.getValue()).get();
        FontRenderer font = context.batcher.getFont();
        int w = font.getWidth(label);
        int x = (this.rightSidebar.isVisible() ? this.rightSidebar.area.x : this.area.w) - w - 5;
        int y = this.area.ey() - font.getHeight() - 5;

        context.batcher.textCard(label, x, y, Colors.WHITE, Colors.A50);

        this.renderPickingPreview(context);

        this.lockSection.refresh();

        super.render(context);

        ReadOnlyOverlay.ensureAttached(
            this.scrollView,
            !BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS) || this.isModelBlockLocked(this.modelBlock)
        );
    }

    private void renderPickingPreview(UIContext context)
    {
        if (this.worldRenderContext == null)
        {
            this.stencil.clearPicking();
            this.gizmo.stop();

            return;
        }

        if (this.canUseGizmo() && this.hasGizmoPlacement)
        {
            /* Drawing and picking use the same main-pass view and camera-relative placement. */
            this.applyGizmoPlacementToSingleton();

            this.renderStencil(context);

            this.gizmo.renderGizmo(context);
            this.gizmo.update(context);
            this.gizmo.renderSphereHighlight(context);

            if (this.stencil.hasPicked())
            {
                this.stencil.renderPreview(context, this.getGizmoArea());
            }

            this.gizmo.renderReadout(context);
        }
        else
        {
            this.stencil.clearPicking();
            this.gizmo.stop();
            Gizmo.INSTANCE.setSphereHovered(false);
        }
    }

    private void renderStencil(UIContext context)
    {
        Area viewport = this.getGizmoArea();

        if (!viewport.isInside(context) || this.modelBlock == null || !this.hasGizmoPlacement)
        {
            this.stencil.clearPicking();

            return;
        }

        this.ensureStencilFramebuffer();

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();

        this.stencilMap.setup();
        this.stencilMap.setIncrement(false);
        this.stencil.apply();

        MatrixStackUtils.cacheMatrices();
        BBSRendering.setProjectionMatrix(this.lastProjection, ProjectionType.PERSPECTIVE);

        MatrixStack stack = new MatrixStack();

        Gizmo.INSTANCE.setViewportHeight(viewport.h);
        MatrixStackUtils.multiply(stack, this.gizmoComposed);
        Gizmo.INSTANCE.reorientForSpace(stack, this.transform.getSpace(), this.lastView, new Matrix3f());
        Gizmo.INSTANCE.renderStencil(stack);

        MatrixStackUtils.restoreMatrices();

        int x = (int) ((context.mouseX - viewport.x) / (float) viewport.w * mainTexture.width);
        int y = (int) ((1F - (context.mouseY - viewport.y) / (float) viewport.h) * mainTexture.height);
        int radius = Math.round(BBSSettings.gizmoHoverTolerance.get() * mainTexture.width / (float) viewport.w);

        this.stencil.pick(x, y, radius, Gizmo.STENCIL_MAX);
        this.stencil.unbind(this.stencilMap);
    }

    private void ensureStencilFramebuffer()
    {
        this.stencil.setup(Link.bbs("stencil_model_block"));

        Texture mainTexture = this.stencil.getFramebuffer().getMainTexture();
        int w = BBSRendering.getVideoWidth();
        int h = BBSRendering.getVideoHeight();

        if (mainTexture.width != w || mainTexture.height != h)
        {
            this.stencil.resize(w, h);
        }
    }

    @Override
    public void renderInWorld(WorldRenderContext context)
    {
        super.renderInWorld(context);

        /* Shadow / secondary passes must not clear the main-view placement (Iris). */
        if (BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.worldRenderContext = context;
        this.lastProjection.set(BBSRendering.getProjectionMatrix());
        this.lastView.set(BBSRendering.getModelViewMatrix());
        if (context.matrices() != null)
        {
            this.lastView.mul(context.matrices().peek().getPositionMatrix());
        }

        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Vec3d pos = camera.getCameraPos();

        MinecraftClient mc = MinecraftClient.getInstance();
        double x = mc.mouse.getX();
        double y = mc.mouse.getY();

        this.mouseDirection.set(CameraUtils.getMouseDirection(
            this.lastProjection,
            this.lastView,
            (int) x, (int) y, 0, 0, mc.getWindow().getWidth(), mc.getWindow().getHeight()
        ));
        this.hovered = this.getClosestObject(new Vector3d(pos.x, pos.y, pos.z), this.mouseDirection);

        GlStateManager._enableDepthTest();

        for (ModelBlockEntity entity : this.modelBlocks.getList())
        {
            BlockPos blockPos = entity.getPos();

            if (!this.isEditing(entity))
            {
                context.matrices().push();
                context.matrices().translate(blockPos.getX() - pos.x, blockPos.getY() - pos.y, blockPos.getZ() - pos.z);

                if (this.hovered == entity || entity == this.modelBlock)
                {
                    Draw.renderBox(context.matrices(), 0D, 0D, 0D, 1D, 1D, 1D, 0, 0.5F, 1F);
                }
                else
                {
                    Draw.renderBox(context.matrices(), 0D, 0D, 0D, 1D, 1D, 1D);
                }

                context.matrices().pop();
            }
        }

        if (this.canUseGizmo())
        {
            this.captureGizmoPlacement(pos);
            this.applyGizmoPlacementToSingleton();
        }
        else
        {
            this.hasGizmoPlacement = false;
            Gizmo.INSTANCE.forgetPlacement();
        }

        GlStateManager._disableDepthTest();
    }

    /**
     * Store a camera-relative placement independently of renderer-owned view stacks.
     */
    private void captureGizmoPlacement(Vec3d cameraPos)
    {
        BlockPos blockPos = this.modelBlock.getPos();
        Transform transform = this.modelBlock.getProperties().getTransform();
        double px = blockPos.getX() + 0.5D + transform.translate.x;
        double py = blockPos.getY() + transform.translate.y;
        double pz = blockPos.getZ() + 0.5D + transform.translate.z;

        MatrixStack gizmoStack = new MatrixStack();

        gizmoStack.translate(px - cameraPos.x, py - cameraPos.y, pz - cameraPos.z);
        gizmoStack.multiply(transform.createRotation());
        this.gizmoPlacement.set(gizmoStack.peek().getPositionMatrix());

        this.hasGizmoPlacement = true;
    }

    private void applyGizmoPlacementToSingleton()
    {
        if (!this.hasGizmoPlacement)
        {
            Gizmo.INSTANCE.forgetPlacement();

            return;
        }

        this.gizmoComposed.set(this.lastView).mul(this.gizmoPlacement);

        MatrixStack stack = new MatrixStack();

        MatrixStackUtils.multiply(stack, this.gizmoComposed);
        Gizmo.INSTANCE.setViewportHeight(this.getGizmoArea().h);
        Gizmo.INSTANCE.reorientForSpace(stack, this.transform.getSpace(), this.lastView, new Matrix3f());
        Gizmo.INSTANCE.captureVisual(stack);
    }

    private ModelBlockEntity getClosestObject(Vector3d finalPosition, Vector3f mouseDirection)
    {
        ModelBlockEntity closest = null;

        for (ModelBlockEntity object : this.modelBlocks.getList())
        {
            AABB aabb = this.getHitbox(object);

            if (aabb.intersectsRay(finalPosition, mouseDirection))
            {
                if (closest == null)
                {
                    closest = object;
                }
                else
                {
                    AABB aabb2 = this.getHitbox(closest);

                    if (finalPosition.distanceSquared(aabb.x, aabb.y, aabb.z) < finalPosition.distanceSquared(aabb2.x, aabb2.y, aabb2.z))
                    {
                        closest = object;
                    }
                }
            }
        }
        return closest;
    }

    private AABB getHitbox(ModelBlockEntity closest)
    {
        BlockPos pos = closest.getPos();

        return new AABB(pos.getX(), pos.getY(), pos.getZ(), 1D, 1D, 1D);
    }

    public boolean isEditing(ModelBlockEntity entity)
    {
        if (this.modelBlock == entity)
        {
            List<UIFormPalette> children = this.getChildren(UIFormPalette.class);

            if (!children.isEmpty())
            {
                return children.get(0).editor.isEditing();
            }
        }

        return false;
    }

    private class ModelBlockUndoHost implements ModelBlockUndoHandler.Host
    {
        @Override
        public ModelBlockEntity getModelBlock()
        {
            return UIModelBlockPanel.this.modelBlock;
        }

        @Override
        public Iterable<ModelBlockEntity> listModelBlocks()
        {
            return UIModelBlockPanel.this.modelBlocks.getList();
        }

        @Override
        public void selectModelBlock(ModelBlockEntity entity)
        {
            /* Do not go through fill() â€” that resets the undo stack. */
            UIModelBlockPanel.this.modelBlock = entity;
            UIModelBlockPanel.this.scrollView.setVisible(entity != null);

            if (UIModelBlockPanel.this.teleport != null)
            {
                UIModelBlockPanel.this.teleport.setEnabled(entity != null);
            }

            if (entity != null)
            {
                UIModelBlockPanel.this.fillData();
                UIModelBlockPanel.this.modelBlocks.setCurrentScroll(entity);
            }
        }

        @Override
        public void refillInspector()
        {
            if (UIModelBlockPanel.this.modelBlock != null)
            {
                UIModelBlockPanel.this.fillData();
            }
        }

        @Override
        public void markDirty(ModelBlockEntity entity)
        {
            UIModelBlockPanel.this.toSave.add(entity);
        }

        @Override
        public void saveIfNotEditing(ModelBlockEntity entity)
        {
            UIModelBlockPanel.this.saveIfNotEditing(entity);
        }
    }
}
