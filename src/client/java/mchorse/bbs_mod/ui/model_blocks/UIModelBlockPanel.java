package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.locks.UIModelBlockLockSection;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.ReadOnlyOverlay;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.platform.Cameras;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.IFlightSupported;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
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
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragEndEvent;
import mchorse.bbs_mod.ui.framework.elements.events.UITrackpadDragStartEvent;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformOp;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.framework.elements.utils.UIUndoKeys;
import mchorse.bbs_mod.ui.model_blocks.camera.ImmersiveModelBlockCameraController;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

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
    public UIToggle chromaSky;
    public UIToggle hitbox;
    public UIToggle localLighting;
    public UITrackpad lightLevel;
    public UITrackpad hardness;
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
    private Set<ModelBlockEntity> toSave = new HashSet<>();

    private ImmersiveModelBlockCameraController cameraController;
    private UIElement keyDude;

    private final ModelBlockWorldOverlay worldOverlay;
    private final ModelBlockUndoHandler undoHandler;

    public UIModelBlockPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.worldOverlay = new ModelBlockWorldOverlay(this);
        this.undoHandler = new ModelBlockUndoHandler(ModelBlockSidebarChrome.createUndoHost(this));

        this.keyDude = new UIElement().noCulling();
        this.keyDude.keys().register(Keys.MODEL_BLOCKS_MOVE_TO, () ->
        {
            Minecraft mc = Minecraft.getInstance();
            Camera camera = mc.gameRenderer.getMainCamera();
            BlockHitResult blockHitResult = RayTracing.rayTrace(mc.level, Cameras.position(camera), RayTracing.fromVector3f(this.worldOverlay.getMouseDirection()), 512F);

            if (blockHitResult.getType() != HitResult.Type.MISS)
            {
                Vec3 hit = blockHitResult.getLocation();
                BlockPos pos = this.modelBlock.getBlockPos();

                this.undoHandler.capture(() ->
                {
                    this.modelBlock.getProperties().getTransform().translate.set(
                        hit.x - pos.getX() - 0.5F, hit.y - pos.getY(), hit.z - pos.getZ() - 0.5F);
                    this.fillData();
                });
            }
        }).active(() -> this.modelBlock != null);

        /* Right sidebar (Container for Outliner and Inspector) */
        this.loadLayout();

        this.rightSidebar = new UIElement();
        this.rightSidebar.relative(this).x(1F).w(treeWidth).minW(200).h(1F).anchorX(1F);

        /* Outliner zone (Top) */
        this.outliner = new UIElement();
        this.outliner.relative(this.rightSidebar).w(1F).h(this.outlinerSplitRatio);

        this.teleport = new UIIcon(Icons.MOVE_TO, (b) -> this.teleport());
        this.teleport.tooltip(UIKeys.MODEL_BLOCKS_KEYS_TELEPORT, Direction.BOTTOM);
        this.teleport.setEnabled(false);

        this.outlinerHeader = ModelBlockSidebarChrome.createOutlinerHeader();
        this.outlinerHeader.relative(this.outliner).w(1F).h(20);

        UILabel title = UI.label(UIKeys.MODEL_BLOCKS_TITLE).color(Colors.GRAY);

        title.relative(this.outlinerHeader).x(6).y(6).w(1F, -32);
        this.teleport.relative(this.outlinerHeader).x(1F).y(0).w(20).h(20).anchorX(1F);
        this.outlinerHeader.add(title, this.teleport);

        this.modelBlocks = new UIModelBlockEntityList((l) -> this.fill(l.get(0), false));
        this.modelBlocks.context((menu) ->
        {
            if (this.modelBlock != null)
            {
                menu.action(UIKeys.MODEL_BLOCKS_KEYS_TELEPORT, this::teleport);
            }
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
        this.outlinerSplitter.dragEnd(this::saveLayout);
        this.outlinerSplitter.hoverOnly().relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(6).anchor(0F, 0.5F);

        /* Inspector zone (Bottom) */
        this.pickEdit = new UINestedEdit((editing) -> this.openFormPalette(dashboard, editing));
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
                Minecraft.getInstance().levelRenderer.allChanged();
            });
        });
        this.lookAt = new UIToggle(UIKeys.CAMERA_PANELS_LOOK_AT, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setLookAt(b.getValue()));
        });
        this.chromaSky = new UIToggle(UIKeys.MODEL_BLOCKS_CHROMA_SKY, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setChromaSky(b.getValue()));
        });
        this.chromaSky.tooltip(UIKeys.MODEL_BLOCKS_CHROMA_SKY_TOOLTIP);
        this.hitbox = new UIToggle(UIKeys.MODEL_BLOCKS_HITBOX, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setHitbox(b.getValue()));
        });
        this.localLighting = new UIToggle(UIKeys.MODEL_BLOCKS_LOCAL_LIGHTING, (b) ->
        {
            if (this.modelBlock == null) return;
            this.undoHandler.capture(() -> this.modelBlock.getProperties().setLocalLighting(b.getValue()));
        });
        this.localLighting.tooltip(UIKeys.MODEL_BLOCKS_LOCAL_LIGHTING_TOOLTIP);
        this.lightLevel = this.createPropertyTrackpad((v) -> this.modelBlock.getProperties().setLightLevel(v.intValue()));
        this.lightLevel.integer().limit(0, 15);
        this.lightLevel.tooltip(UIKeys.MODEL_BLOCKS_LIGHT_LEVEL, Direction.BOTTOM);
        this.hardness = this.createPropertyTrackpad((v) -> this.modelBlock.getProperties().setHardness(v.floatValue()));
        this.hardness.limit(0, 50);
        this.hardness.tooltip(UIKeys.MODEL_BLOCKS_HARDNESS, Direction.BOTTOM);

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
            this.chromaSky,
            this.hitbox,
            this.localLighting,
            UI.label(UIKeys.MODEL_BLOCKS_LIGHT_LEVEL).marginTop(UIConstants.SECTION_GAP),
            this.lightLevel,
            UI.label(UIKeys.MODEL_BLOCKS_HARDNESS),
            this.hardness,
            this.lockSection,
            UI.label(UIKeys.MODEL_BLOCKS_EQUIPMENT).background().marginTop(UIConstants.SECTION_GAP),
            UI.row(UIConstants.MARGIN, this.equipmentColumn(EquipmentSlot.MAINHAND, UIKeys.MODELS_ITEMS_MAIN), this.equipmentColumn(EquipmentSlot.OFFHAND, UIKeys.MODELS_ITEMS_OFF), this.equipmentColumn(EquipmentSlot.HEAD, UIKeys.MODEL_BLOCKS_ARMOR_HEAD)),
            UI.row(UIConstants.MARGIN, this.equipmentColumn(EquipmentSlot.CHEST, UIKeys.MODEL_BLOCKS_ARMOR_CHEST), this.equipmentColumn(EquipmentSlot.LEGS, UIKeys.MODEL_BLOCKS_ARMOR_LEGS), this.equipmentColumn(EquipmentSlot.FEET, UIKeys.MODEL_BLOCKS_ARMOR_FEET)),
            UI.label(UIKeys.FORMS_EDITORS_TRANSFORMS).background().marginTop(UIConstants.SECTION_GAP),
            this.transform
        );
        this.scrollView.scroll.cancelScrolling();
        this.scrollView.relative(this.rightSidebar).y(this.outlinerSplitRatio).w(1F).h(1F - this.outlinerSplitRatio);

        UIRenderable background = ModelBlockSidebarChrome.createSidebarBackground(this.rightSidebar, this.outliner);

        UIDraggable draggable = new UIDraggable((context) ->
        {
            int diff = this.area.ex() - context.mouseX;
            float f = diff / (float) this.area.w;

            treeWidth = MathUtils.clamp(f, 0.15F, 0.55F);

            this.rightSidebar.w(treeWidth).resize();
            this.resize();
        });
        draggable.hoverOnly().rendering((context) -> {});
        draggable.dragEnd(this::saveLayout);
        draggable.relative(this.rightSidebar).x(0F).y(0F).w(6).h(1F).anchor(0.5F, 0F);

        this.toggleSidebar = new UIIcon(() -> (this.rightSidebar != null && this.rightSidebar.isVisible()) ? Icons.RIGHTLOAD : Icons.LEFTLOAD, (b) ->
        {
            this.rightSidebar.toggleVisible();
            this.resize();
        });
        this.toggleSidebar.tooltip(UIKeys.FORMS_EDITOR_TOGGLE_TREE, Direction.RIGHT);

        this.icons = ModelBlockSidebarChrome.createIconsBar();
        this.icons.column(0).vertical().stretch().height(20);
        this.icons.add(this.toggleSidebar);
        this.icons.relative(this).x(8).y(1F, -8).w(20).h(20).anchorY(1F);

        this.rightSidebar.add(background, this.outliner, this.outlinerSplitter, this.scrollView, draggable);
        this.add(this.rightSidebar, this.icons);
        this.add(new UIUndoKeys(this::undo, this::redo).full(this));

        this.fill(null, false);

        this.keys().register(Keys.MODEL_BLOCKS_TELEPORT, this::teleport);
    }

    private void openFormPalette(UIDashboard dashboard, boolean editing)
    {
        UIFormPalette palette = UIFormPalette.open(this, editing, this.modelBlock.getProperties().getForm(), (f) ->
        {
            this.undoHandler.beginCapture();
            this.pickEdit.setForm(f);
            this.modelBlock.getProperties().setForm(f);

            if (this.isEditing(this.modelBlock))
            {
                this.toSave.add(this.modelBlock);
            }

            this.undoHandler.endCapture();
        });

        palette.immersive();
        palette.editor.keys().register(Keys.MODEL_BLOCKS_TOGGLE_RENDERING, () -> toggleRendering = !toggleRendering);
        palette.editor.renderer.full(dashboard.getRoot());
        palette.editor.renderer.setTarget(this.modelBlock.getEntity());

        ModelBlockEntity previewBlock = this.modelBlock;

        palette.editor.renderer.setPreviewLight(() -> BBSRendering.resolveModelBlockLight(previewBlock));
        palette.editor.renderer.setRenderForm(() -> !toggleRendering || BBSSettings.gizmosWorldRendering.get());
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
        palette.getEvents().register(UIRemovedEvent.class, (e) -> this.rightSidebar.setVisible(true));
        palette.resize();

        if (editing)
        {
            this.addCameraController(palette);
        }

        this.rightSidebar.setVisible(false);
    }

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

    /** A trackpad that edits a property of the selected block; a whole drag is one undo step. */
    private UITrackpad createPropertyTrackpad(Consumer<Double> setter)
    {
        boolean[] dragging = new boolean[1];
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            if (this.modelBlock == null) return;

            this.undoHandler.beginCapture();
            setter.accept(v);

            if (!dragging[0])
            {
                this.undoHandler.endCapture();
            }
        });

        trackpad.getEvents().register(UITrackpadDragStartEvent.class, (e) -> dragging[0] = true);
        trackpad.getEvents().register(UITrackpadDragEndEvent.class, (e) ->
        {
            dragging[0] = false;
            this.undoHandler.endCapture();
        });

        return trackpad;
    }

    /** Stores the width of the sidebar and the split of its two zones, so the editor opens the way it was left. */
    private void saveLayout()
    {
        BBSSettings.modelBlockPanelLayout.set(treeWidth + ";" + this.outlinerSplitRatio);
    }

    private void loadLayout()
    {
        String[] parts = BBSSettings.modelBlockPanelLayout.get().split(";");

        if (parts.length != 2)
        {
            return;
        }

        try
        {
            treeWidth = MathUtils.clamp(Float.parseFloat(parts[0]), 0.15F, 0.55F);
            this.outlinerSplitRatio = MathUtils.clamp(Float.parseFloat(parts[1]), 0.15F, 0.85F);
        }
        catch (NumberFormatException e)
        {
            /* A malformed value keeps the defaults */
        }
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
            BlockPos pos = this.modelBlock.getBlockPos();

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

    /** Picks the block and gives it these properties, as one step of the history */
    public void edit(ModelBlockEntity modelBlock, MapType data)
    {
        this.fill(modelBlock, true);
        this.undoHandler.capture(() ->
        {
            modelBlock.getProperties().fromData(data);
            this.fillData();
        });
    }

    void selectModelBlockWithoutUndoReset(ModelBlockEntity entity)
    {
        this.modelBlock = entity;
        this.scrollView.setVisible(entity != null);

        if (this.teleport != null)
        {
            this.teleport.setEnabled(entity != null);
        }

        if (entity != null)
        {
            this.fillData();
            this.modelBlocks.setCurrentScroll(entity);
        }
    }

    void markDirty(ModelBlockEntity entity)
    {
        this.toSave.add(entity);
    }

    void fillData()
    {
        ModelProperties properties = this.modelBlock.getProperties();

        this.pickEdit.setForm(properties.getForm());
        this.transform.setTransform(properties.getTransform());
        this.enabled.setValue(properties.isEnabled());
        this.shadow.setValue(properties.isShadow());
        this.global.setValue(properties.isGlobal());
        this.lookAt.setValue(properties.isLookAt());
        this.chromaSky.setValue(properties.isChromaSky());
        this.hitbox.setValue(properties.isHitbox());
        this.localLighting.setValue(properties.isLocalLighting());
        this.lightLevel.setValue(properties.getLightLevel());
        this.hardness.setValue(properties.getHardness());

        for (EquipmentSlot slot : EQUIPMENT_SLOTS)
        {
            this.equipment.get(slot).setStack(properties.getEquipment(slot));
        }
    }

    private boolean isModelBlockLocked(ModelBlockEntity entity)
    {
        return entity != null
            && !AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, AssetLockManager.modelBlockId(entity.getLevel(), entity.getBlockPos()));
    }

    private void save(ModelBlockEntity modelBlock)
    {
        if (modelBlock != null && BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS) && !this.isModelBlockLocked(modelBlock))
        {
            ClientNetwork.sendModelBlockForm(modelBlock.getBlockPos(), modelBlock);
        }
    }

    void saveIfNotEditing(ModelBlockEntity modelBlock)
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
        return this.worldOverlay.getStencil();
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.worldOverlay.getLastProjection();
    }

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
        return this.worldOverlay.startGizmo(context, stencilIndex);
    }

    public Matrix4f getLastProjection()
    {
        return this.worldOverlay.getLastProjection();
    }

    public Matrix4f getLastView()
    {
        return this.worldOverlay.getLastView();
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (super.subMouseClicked(context))
        {
            return true;
        }

        return this.worldOverlay.mouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.worldOverlay.mouseReleased(context);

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

        this.worldOverlay.renderPickingPreview(context);

        this.lockSection.refresh();

        super.render(context);

        ReadOnlyOverlay.ensureAttached(
            this.scrollView,
            !BbsOpClientState.canEdit(BbsOpDomain.MODEL_BLOCKS) || this.isModelBlockLocked(this.modelBlock)
        );
    }

    @Override
    public void renderInWorld(SceneContext context)
    {
        super.renderInWorld(context);

        this.worldOverlay.renderInWorld(context);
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
}
