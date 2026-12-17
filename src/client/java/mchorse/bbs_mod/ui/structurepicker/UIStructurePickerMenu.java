package mchorse.bbs_mod.ui.structurepicker;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.OrbitDistanceCamera;
import mchorse.bbs_mod.camera.controller.OrbitCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.client.structurepicker.StructurePickerActions;
import mchorse.bbs_mod.client.structurepicker.StructurePickerClient;
import mchorse.bbs_mod.client.structurepicker.StructurePickerHistory;
import mchorse.bbs_mod.client.structurepicker.StructurePickerSession;
import mchorse.bbs_mod.client.structurepicker.StructurePickerSession.Tool;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.WorldPreviewSession;
import mchorse.bbs_mod.ui.model_blocks.ItemEditorLayout;
import mchorse.bbs_mod.ui.structurepicker.StructurePickerWorldGizmo.Target;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Full-screen editor for the structure picker: 16:9 live world viewport with orbit camera and
 * shared BBS translation gizmo on the left, region list / point editors / tools on the right.
 */
public class UIStructurePickerMenu extends UIBaseMenu
{
    private static int lastSection;

    private final StructurePickerSession session = StructurePickerClient.get().getSession();
    private final StructurePickerActions actions = StructurePickerClient.get().getActions();
    private final StructurePickerHistory history = StructurePickerClient.get().getHistory();

    private final WorldPreviewSession previewSession = new WorldPreviewSession();
    private final UIHomeBackground background = new UIHomeBackground();
    private final UIOrbitCamera uiOrbitCamera = new UIOrbitCamera();
    private final OrbitCameraController orbitCameraController;
    private final UIStructurePickerPreview preview;
    private final UILabel sectionTitle = UI.label(UIKeys.STRUCTURE_PICKER_SECTION_SELECTION);

    private final Map<UIElement, UIIcon> sections = new HashMap<>();
    private UIElement iconBar;
    private UIElement currentSection;
    private UIElement sectionSelection;
    private UIElement sectionTools;
    private UIIcon tabSelection;
    private UIIcon tabTools;

    /* Selection section controls */
    private UIStructureRegionList regionList;
    private UIButton gizmoPos1;
    private UIButton gizmoPos2;
    private UIButton gizmoBox;
    private UITrackpad pos1X;
    private UITrackpad pos1Y;
    private UITrackpad pos1Z;
    private UITrackpad pos2X;
    private UITrackpad pos2Y;
    private UITrackpad pos2Z;

    /* Tools section controls */
    private UIButton boxTool;
    private UIButton blockTool;
    private UIButton modelBlock;
    private UIButton importFilm;
    private UIButton deleteRegions;
    private UIButton clearAll;
    private UIButton breakBlocks;
    private UIIcon undo;
    private UIIcon redo;

    public static boolean isOpened()
    {
        return UIScreen.getCurrentMenu() instanceof UIStructurePickerMenu;
    }

    public static void open()
    {
        if (!isOpened())
        {
            UIScreen.open(new UIStructurePickerMenu());
        }
    }

    public UIStructurePickerMenu()
    {
        this.preview = new UIStructurePickerPreview(this::syncFromSession);

        OrbitDistanceCamera orbit = new OrbitDistanceCamera();

        orbit.distance.setX(10);
        orbit.setFovRoll(false);
        this.uiOrbitCamera.setControl(true);
        this.uiOrbitCamera.orbit = orbit;
        this.uiOrbitCamera.setViewport(this.preview::getViewport);
        this.orbitCameraController = new OrbitCameraController(this.uiOrbitCamera.orbit);

        this.focusCamera();
        this.createUI();
    }

    private void createUI()
    {
        this.sections.clear();
        this.main.removeAll();

        this.createSelectionSection();
        this.createToolsSection();

        this.tabSelection = new UIIcon(Icons.ALL_DIRECTIONS, (b) -> this.setSection(this.sectionSelection));
        this.tabSelection.tooltip(UIKeys.STRUCTURE_PICKER_SECTION_SELECTION);
        this.tabTools = new UIIcon(Icons.GEAR, (b) -> this.setSection(this.sectionTools));
        this.tabTools.tooltip(UIKeys.STRUCTURE_PICKER_SECTION_TOOLS);

        this.sections.put(this.sectionSelection, this.tabSelection);
        this.sections.put(this.sectionTools, this.tabTools);

        this.iconBar = UI.row(0, this.tabSelection, this.tabTools);
        this.iconBar.row().resize();

        this.main.add(this.uiOrbitCamera);
        ItemEditorLayout.mount(this.main, this.preview, this.iconBar, this.sectionTitle, this.sections.keySet());

        int index = Math.max(0, Math.min(lastSection, this.iconBar.getChildren().size() - 1));

        this.setSection(CollectionUtils.getKey(this.sections, (UIIcon) this.iconBar.getChildren().get(index)));

        this.main.keys().register(Keys.UNDO, () ->
        {
            this.history.undo();
            this.syncFromSession();
        });
        this.main.keys().register(Keys.REDO, () ->
        {
            this.history.redo();
            this.syncFromSession();
        });
        this.main.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            List<UIIcon> children = this.iconBar.getChildren(UIIcon.class);
            int i = children.indexOf(this.sections.get(this.currentSection));
            int next = MathUtils.cycler(i + (Window.isShiftPressed() ? -1 : 1), children);

            this.setSection(CollectionUtils.getKey(this.sections, children.get(next)));
            UIUtils.playClick();
        });

        this.syncFromSession();
    }

    private void createSelectionSection()
    {
        this.regionList = new UIStructureRegionList((list) ->
        {
            int idx = this.regionList.getIndex();

            if (idx >= 0)
            {
                if (Window.isCtrlPressed() || Window.isShiftPressed())
                {
                    this.session.select(idx, true);
                }
                else
                {
                    this.session.selectOnly(idx);
                }
            }

            this.syncFromSession();
        });
        this.regionList.background().h(110);

        UIIcon addRegion = new UIIcon(Icons.ADD, (b) ->
        {
            LocalPlayer player = Minecraft.getInstance().player;

            if (player != null)
            {
                this.session.addNewBox(player.blockPosition());
                this.focusCamera();
                this.syncFromSession();
            }
        });
        addRegion.tooltip(UIKeys.STRUCTURE_PICKER_ADD_REGION, Direction.BOTTOM);

        UIIcon focusRegion = new UIIcon(Icons.CAMERA, (b) -> this.focusCamera());
        focusRegion.tooltip(UIKeys.STRUCTURE_PICKER_FOCUS_CAMERA, Direction.BOTTOM);

        UIIcon removeRegion = new UIIcon(Icons.TRASH, (b) ->
        {
            this.session.deleteSelected();
            this.syncFromSession();
        });
        removeRegion.tooltip(UIKeys.STRUCTURE_PICKER_DELETE_REGIONS, Direction.BOTTOM);

        this.gizmoPos1 = new UIButton(UIKeys.STRUCTURE_PICKER_POINT_1, (b) -> this.pickGizmoTarget(Target.POS1));
        this.gizmoPos2 = new UIButton(UIKeys.STRUCTURE_PICKER_POINT_2, (b) -> this.pickGizmoTarget(Target.POS2));
        this.gizmoBox = new UIButton(UIKeys.STRUCTURE_PICKER_TARGET_BOX, (b) -> this.pickGizmoTarget(Target.BOX));

        this.pos1X = this.createCoordTrackpad((v) -> this.applyPoint1());
        this.pos1Y = this.createCoordTrackpad((v) -> this.applyPoint1());
        this.pos1Z = this.createCoordTrackpad((v) -> this.applyPoint1());
        this.pos2X = this.createCoordTrackpad((v) -> this.applyPoint2());
        this.pos2Y = this.createCoordTrackpad((v) -> this.applyPoint2());
        this.pos2Z = this.createCoordTrackpad((v) -> this.applyPoint2());

        this.sectionSelection = UI.scrollView(5, 10,
            UI.row(UI.label(UIKeys.STRUCTURE_PICKER_REGIONS).background(), addRegion, focusRegion, removeRegion),
            this.regionList,
            UI.label(UIKeys.STRUCTURE_PICKER_GIZMO_TARGET).background().marginTop(UIConstants.SECTION_GAP),
            UI.row(this.gizmoPos1, this.gizmoPos2, this.gizmoBox),
            UI.label(UIKeys.STRUCTURE_PICKER_POINT_1).background().marginTop(UIConstants.SECTION_GAP),
            UI.row(this.pos1X, this.pos1Y, this.pos1Z),
            UI.label(UIKeys.STRUCTURE_PICKER_POINT_2).background().marginTop(UIConstants.SECTION_GAP),
            UI.row(this.pos2X, this.pos2Y, this.pos2Z)
        );
    }

    private void createToolsSection()
    {
        this.boxTool = new UIButton(UIKeys.STRUCTURE_PICKER_MODE_CUBE, (b) -> this.pickTool(Tool.BOX));
        this.blockTool = new UIButton(UIKeys.STRUCTURE_PICKER_MODE_BLOCK, (b) -> this.pickTool(Tool.BLOCK));

        this.undo = new UIIcon(Icons.UNDO, (b) ->
        {
            this.history.undo();
            this.syncFromSession();
        });
        this.undo.tooltip(UIKeys.MENU_UNDO, Direction.BOTTOM);

        this.redo = new UIIcon(Icons.REDO, (b) ->
        {
            this.history.redo();
            this.syncFromSession();
        });
        this.redo.tooltip(UIKeys.MENU_REDO, Direction.BOTTOM);

        UIToggle subtract = new UIToggle(UIKeys.STRUCTURE_PICKER_SUBTRACT_SELECTION, this.session.isSubtract(),
            (b) -> this.session.setSubtract(b.getValue()));

        UICirculate scope = new UICirculate((b) ->
        {
            this.session.setApplyToSelectedOnly(b.getValue() == 0);
            this.syncFromSession();
        });

        scope.addLabel(UIKeys.STRUCTURE_PICKER_APPLY_SELECTED);
        scope.addLabel(UIKeys.STRUCTURE_PICKER_APPLY_ALL);
        scope.setValue(this.session.isApplyToSelectedOnly() ? 0 : 1);

        this.modelBlock = new UIButton(UIKeys.STRUCTURE_PICKER_MAKE_MODEL_BLOCK, (b) -> this.run(this.actions::importToModelBlock));
        this.importFilm = new UIButton(UIKeys.STRUCTURE_PICKER_IMPORT_FILM, (b) -> this.run(this.actions::importToFilm));
        this.importFilm.tooltip(UIKeys.STRUCTURE_PICKER_IMPORT_FILM_DISABLED);
        this.deleteRegions = new UIButton(UIKeys.STRUCTURE_PICKER_DELETE_REGIONS, (b) ->
        {
            this.session.deleteSelected();
            this.syncFromSession();
        });
        this.clearAll = new UIButton(UIKeys.STRUCTURE_PICKER_REMOVE_SELECTION,
            (b) -> this.confirm(UIKeys.STRUCTURE_PICKER_REMOVE_SELECTION, UIKeys.STRUCTURE_PICKER_REMOVE_CONFIRM, false, this.session::removeTargets));
        this.breakBlocks = new UIButton(UIKeys.STRUCTURE_PICKER_BREAK_SELECTION,
            (b) -> this.confirm(UIKeys.STRUCTURE_PICKER_BREAK_SELECTION, UIKeys.STRUCTURE_PICKER_BREAK_CONFIRM, true, this.actions::breakSelection));

        UITrackpad reach = new UITrackpad((v) -> BBSSettings.structurePickerReach.set(v.intValue()));
        UITrackpad reachExtended = new UITrackpad((v) -> BBSSettings.structurePickerReachExtended.set(v.intValue()));

        reach.integer().limit(1, 300).setValue(BBSSettings.structurePickerReach.get());
        reach.tooltip(UIKeys.STRUCTURE_PICKER_REACH);
        reachExtended.integer().limit(1, 300).setValue(BBSSettings.structurePickerReachExtended.get());
        reachExtended.tooltip(UIKeys.STRUCTURE_PICKER_REACH_EXTENDED);

        this.sectionTools = UI.scrollView(5, 10,
            UI.row(this.boxTool, this.blockTool, this.undo, this.redo),
            subtract,
            scope,
            this.modelBlock,
            this.importFilm,
            this.deleteRegions,
            this.clearAll,
            this.breakBlocks,
            UI.label(UIKeys.STRUCTURE_PICKER_REACH).marginTop(UIConstants.SECTION_GAP),
            reach,
            UI.label(UIKeys.STRUCTURE_PICKER_REACH_EXTENDED),
            reachExtended
        );
    }

    private UITrackpad createCoordTrackpad(Consumer<Double> callback)
    {
        UITrackpad trackpad = new UITrackpad(callback);

        trackpad.integer();

        return trackpad;
    }

    private void applyPoint1()
    {
        int index = this.session.getScalableIndex();

        if (index < 0)
        {
            return;
        }

        BlockPos pos = new BlockPos((int) this.pos1X.getValue(), (int) this.pos1Y.getValue(), (int) this.pos1Z.getValue());

        this.session.setRegionPos1(index, pos);
        this.syncFromSession();
    }

    private void applyPoint2()
    {
        int index = this.session.getScalableIndex();

        if (index < 0)
        {
            return;
        }

        BlockPos pos = new BlockPos((int) this.pos2X.getValue(), (int) this.pos2Y.getValue(), (int) this.pos2Z.getValue());

        this.session.setRegionPos2(index, pos);
        this.syncFromSession();
    }

    private void pickGizmoTarget(Target target)
    {
        this.preview.getGizmo().setTarget(target);
        this.syncFromSession();
    }

    private void pickTool(Tool tool)
    {
        this.session.setTool(tool);
        this.syncFromSession();
    }

    private void focusCamera()
    {
        int index = this.session.getScalableIndex();
        LocalPlayer player = Minecraft.getInstance().player;

        if (index >= 0)
        {
            StructurePickerRegion region = this.session.getRegions().get(index);
            BlockPos min = region.getMin();
            BlockPos max = region.getMax();
            double cx = (min.getX() + max.getX() + 1D) * 0.5D;
            double cy = (min.getY() + max.getY() + 1D) * 0.5D;
            double cz = (min.getZ() + max.getZ() + 1D) * 0.5D;
            double size = Math.max(max.getX() - min.getX() + 1, Math.max(max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1));

            this.orbitCameraController.camera.position.set(cx, cy, cz);
            this.orbitCameraController.camera.rotation.set(MathUtils.toRad(25F), MathUtils.toRad(45F), 0F);

            if (this.uiOrbitCamera.orbit instanceof OrbitDistanceCamera distance)
            {
                distance.distance.setX((int) Math.round(Math.max(6D, size * 1.6D + 4D)));
            }
        }
        else if (player != null)
        {
            this.orbitCameraController.camera.position.set(player.getX(), player.getY() + 1.5D, player.getZ());
            this.orbitCameraController.camera.rotation.set(MathUtils.toRad(20F), MathUtils.toRad(player.getYRot()), 0F);
        }
    }

    private void syncFromSession()
    {
        List<StructurePickerRegion> regions = this.session.getRegions();

        this.regionList.clear();
        this.regionList.add(regions);

        int singleIndex = this.session.getSingleSelectedIndex();
        int scalableIndex = this.session.getScalableIndex();

        this.regionList.setIndex(singleIndex);

        boolean hasSingle = singleIndex >= 0;
        boolean hasBox = scalableIndex >= 0;
        Target target = this.preview.getGizmo().getTarget();

        if (hasSingle && !hasBox && target != Target.BOX)
        {
            this.preview.getGizmo().setTarget(Target.BOX);
            target = Target.BOX;
        }

        this.gizmoPos1.setEnabled(hasBox);
        this.gizmoPos2.setEnabled(hasBox);
        this.gizmoBox.setEnabled(hasSingle);
        this.gizmoPos1.color(hasBox && target == Target.POS1 ? Colors.ACTIVE : Colors.GRAY);
        this.gizmoPos2.color(hasBox && target == Target.POS2 ? Colors.ACTIVE : Colors.GRAY);
        this.gizmoBox.color(hasSingle && target == Target.BOX ? Colors.ACTIVE : Colors.GRAY);

        this.pos1X.setEnabled(hasBox);
        this.pos1Y.setEnabled(hasBox);
        this.pos1Z.setEnabled(hasBox);
        this.pos2X.setEnabled(hasBox);
        this.pos2Y.setEnabled(hasBox);
        this.pos2Z.setEnabled(hasBox);

        if (hasBox)
        {
            StructurePickerRegion region = regions.get(scalableIndex);
            BlockPos p1 = region.getPos1();
            BlockPos p2 = region.getPos2();

            this.pos1X.setValue(p1.getX());
            this.pos1Y.setValue(p1.getY());
            this.pos1Z.setValue(p1.getZ());
            this.pos2X.setValue(p2.getX());
            this.pos2Y.setValue(p2.getY());
            this.pos2Z.setValue(p2.getZ());
        }

        boolean apply = this.session.canApply();

        this.undo.setEnabled(this.history.canUndo());
        this.redo.setEnabled(this.history.canRedo());
        this.boxTool.color(this.session.getTool() == Tool.BOX ? Colors.ACTIVE : Colors.GRAY);
        this.blockTool.color(this.session.getTool() == Tool.BLOCK ? Colors.ACTIVE : Colors.GRAY);
        this.modelBlock.setEnabled(apply);
        this.importFilm.setEnabled(apply && StructurePickerActions.canImportToFilm());
        this.deleteRegions.setEnabled(this.session.hasSelection());
        this.clearAll.setEnabled(apply);
        this.breakBlocks.setEnabled(apply);
    }

    private void run(Runnable action)
    {
        if (!StructurePickerActions.isAvailable())
        {
            this.context.notifyError(UIKeys.STRUCTURE_PICKER_SINGLEPLAYER_ONLY);

            return;
        }

        action.run();
        this.syncFromSession();
    }

    private void confirm(IKey title, IKey message, boolean needsServer, Runnable action)
    {
        Runnable done = () ->
        {
            if (needsServer && !StructurePickerActions.isAvailable())
            {
                this.context.notifyError(UIKeys.STRUCTURE_PICKER_SINGLEPLAYER_ONLY);

                return;
            }

            action.run();
            this.syncFromSession();
        };

        if (Window.isShiftPressed())
        {
            done.run();

            return;
        }

        UIOverlay.addOverlay(this.context, new UIConfirmOverlayPanel(title, message, (confirmed) ->
        {
            if (confirmed)
            {
                done.run();
            }
        }));
    }

    private void setSection(UIElement element)
    {
        for (UIElement section : this.sections.keySet())
        {
            section.setVisible(false);
        }

        element.setVisible(true);
        this.currentSection = element;
        this.sectionTitle.label = element == this.sectionSelection
            ? UIKeys.STRUCTURE_PICKER_SECTION_SELECTION
            : UIKeys.STRUCTURE_PICKER_SECTION_TOOLS;
    }

    @Override
    public boolean canHideHUD()
    {
        return false;
    }

    @Override
    public boolean canPause()
    {
        return false;
    }

    @Override
    public void startRenderFrame(float tickDelta)
    {
        this.preview.getGizmo().beginFrame();
        boolean visible = this.main.isVisible();

        this.uiOrbitCamera.setEnabled(visible);
        this.uiOrbitCamera.setControl(visible);

        if (!visible)
        {
            this.preview.getGizmo().stop();
            this.uiOrbitCamera.orbit.reset();
            this.uiOrbitCamera.orbit.release();
        }

        this.previewSession.update(visible, this.context, this.preview.getViewport(),
            this.orbitCameraController, CameraType.THIRD_PERSON_FRONT);
    }

    @Override
    public void renderInWorld(AbstractLevelRenderContext context)
    {
        if (!BBSRendering.isIrisShadowPass())
        {
            Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix());
            PoseStack poseStack = LevelRenderContexts.poseStack(context);

            if (poseStack != null)
            {
                view.mul(poseStack.last().pose());
            }

            this.preview.getGizmo().captureWorld(
                Minecraft.getInstance().gameRenderer.mainCamera().position(),
                BBSRendering.getProjectionMatrix(),
                view
            );
        }
    }

    @Override
    public void onClose(UIBaseMenu nextMenu)
    {
        super.onClose(nextMenu);

        lastSection = this.iconBar.getChildren().indexOf(this.sections.get(this.currentSection));
        this.preview.getGizmo().stop();
        this.uiOrbitCamera.orbit.reset();
        this.uiOrbitCamera.orbit.release();
        this.previewSession.close();
    }

    @Override
    protected void preRenderMenu(UIRenderingContext context)
    {
        super.preRenderMenu(context);
        this.background.render(this.context, this.viewport);
        UIHomeBackground.renderAuroraSurface(this.context, this.currentSection.getParent().area);

        UIIcon icon = this.sections.get(this.currentSection);

        if (icon != null)
        {
            this.renderHighlight(context.batcher, icon.area);
        }
    }

    private void renderHighlight(Batcher2D batcher, Area area)
    {
        int color = BBSSettings.primaryColor.get();

        batcher.box(area.x, area.y, area.ex(), area.ey(), Colors.A50 | color);
        batcher.box(area.x, area.y, area.x + 2, area.ey(), Colors.A100 | color);
    }
}
