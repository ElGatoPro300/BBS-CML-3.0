package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.camera.OrbitDistanceCamera;
import mchorse.bbs_mod.camera.controller.OrbitCameraController;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.items.GunProperties;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.UINestedEdit;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.context.UIInterpolationContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.WorldPreviewSession;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.presets.PresetManager;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIModelBlockEditorMenu extends UIBaseMenu
{
    private static int lastSection;

    public UIElement iconBar;
    public UIIcon def;
    public UIIcon thirdPerson;
    public UIIcon firstPerson;
    public UIIcon inventory;
    public UIIcon gun;
    public UIIcon projectile;
    public UIIcon impact;
    public UIIcon zoom;
    public UIIcon commands;

    public Map<UIElement, UIIcon> sections = new HashMap<>();
    public UIElement currentSection;
    public UIElement sectionDefault;
    public UIElement sectionTp;
    public UIElement sectionFp;
    public UIElement sectionInventory;
    public UIElement sectionGun;
    public UIElement sectionProjectile;
    public UIElement sectionImpact;
    public UIElement sectionZoom;
    public UIElement sectionCommands;

    /* Data */
    private ModelProperties properties;
    private GunProperties gunProperties;

    /* Camera */
    private UIOrbitCamera uiOrbitCamera;
    private OrbitCameraController orbitCameraController;

    private final WorldPreviewSession previewSession = new WorldPreviewSession();
    private final UIHomeBackground background = new UIHomeBackground();
    private UIItemEditorPreview preview;
    private UILabel sectionTitle;

    private UICopyPasteController copyPasteController;

    public UIModelBlockEditorMenu(ModelProperties properties)
    {
        this.properties = properties;

        if (properties instanceof GunProperties gunProperties)
        {
            this.gunProperties = gunProperties;
        }

        LocalPlayer player = Minecraft.getInstance().player;
        OrbitDistanceCamera orbit = new OrbitDistanceCamera();

        this.preview = new UIItemEditorPreview(player.getMainHandItem(), () -> this.currentSection == this.sectionInventory);
        this.sectionTitle = UI.label(UIKeys.MODEL_BLOCKS_TRANSFORM_DEFAULT);

        orbit.distance.setX(14);
        orbit.setFovRoll(false);
        this.uiOrbitCamera = new UIOrbitCamera();
        this.uiOrbitCamera.setControl(true);
        this.uiOrbitCamera.orbit = orbit;
        this.uiOrbitCamera.setViewport(this.preview::getViewport);
        this.orbitCameraController = new OrbitCameraController(this.uiOrbitCamera.orbit);
        this.orbitCameraController.camera.position.set(player.position().x, player.position().y + 1D, player.position().z);
        this.orbitCameraController.camera.rotation.set(0, MathUtils.toRad(player.yBodyRot), 0);

        if (this.gunProperties != null)
        {
            this.copyPasteController = new UICopyPasteController(PresetManager.GUNS, "_CopyGun")
                .supplier(() -> this.gunProperties.toData())
                .consumer((data, x, y) ->
                {
                    this.gunProperties.fromData(data);

                    this.saveSection();
                    this.createUI();
                    this.main.resize();
                });

            this.main.context((menu) ->
            {
                menu.custom(new UIPresetContextMenu(this.copyPasteController)
                    .labels(UIKeys.GUN_CONTEXT_COPY, UIKeys.GUN_CONTEXT_PASTE));
            });
        }

        this.createUI();
    }

    public GunProperties getGunProperties()
    {
        return this.gunProperties;
    }

    public Transform captureItemGizmo(ItemStack stack, ItemDisplayContext mode, Transform transform, PoseStack matrices)
    {
        boolean inventory = this.currentSection == this.sectionInventory;
        boolean thirdPerson = this.currentSection == this.sectionTp;
        boolean matchingMode = inventory ? mode == ItemDisplayContext.GUI
            : thirdPerson ? mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
            : mode.firstPerson();

        if (matchingMode && this.preview.isEditedStack(stack) && this.main.getChildren(UIFormPalette.class).isEmpty())
        {
            if (this.currentSection == this.sectionDefault)
            {
                transform = this.properties.getTransform();
            }

            this.preview.getGizmo().capture(transform, matrices, inventory, mode.firstPerson(), this.context);
        }

        return transform;
    }

    private void createUI()
    {
        this.sections.clear();
        this.main.removeAll();

        /* Initiate sections */
        this.sectionDefault = this.createTransform(
            this.properties.getTransform(),
            () -> this.properties.getForm(),
            (f) -> this.properties.setForm(f)
        );

        this.sectionTp = this.createTransform(
            this.properties.getTransformThirdPerson(),
            () -> this.properties.getFormThirdPerson(),
            (f) -> this.properties.setFormThirdPerson(f)
        );

        this.sectionFp = this.createTransform(
            this.properties.getTransformFirstPerson(),
            () -> this.properties.getFormFirstPerson(),
            (f) -> this.properties.setFormFirstPerson(f)
        );

        this.sectionInventory = this.createTransform(
            this.properties.getTransformInventory(),
            () -> this.properties.getFormInventory(),
            (f) -> this.properties.setFormInventory(f)
        );

        GunProperties gun = this.gunProperties;

        if (gun != null)
        {
            this.createGunSection(gun);
            this.createProjectileSection(gun);
            this.createImpactSection(gun);
            this.createZoomSection(gun);
            this.createCommandsSection(gun);
        }

        this.def = new UIIcon(Icons.OUTLINE_SPHERE, (b) -> this.setSection(this.sectionDefault));
        this.def.tooltip(UIKeys.MODEL_BLOCKS_TRANSFORM_DEFAULT);
        this.thirdPerson = new UIIcon(Icons.POSE, (b) -> this.setSection(this.sectionTp));
        this.thirdPerson.tooltip(UIKeys.MODEL_BLOCKS_TRANSFORM_THIRD_PERSON);
        this.firstPerson = new UIIcon(Icons.LIMB, (b) -> this.setSection(this.sectionFp));
        this.firstPerson.tooltip(UIKeys.MODEL_BLOCKS_TRANSFORM_FIRST_PERSON);
        this.inventory = new UIIcon(Icons.SPHERE, (b) -> this.setSection(this.sectionInventory));
        this.inventory.tooltip(UIKeys.MODEL_BLOCKS_TRANSFORM_INVENTORY);

        this.sections.put(this.sectionDefault, this.def);
        this.sections.put(this.sectionTp, this.thirdPerson);
        this.sections.put(this.sectionFp, this.firstPerson);
        this.sections.put(this.sectionInventory, this.inventory);

        this.iconBar = UI.row(0, this.def, this.thirdPerson, this.firstPerson, this.inventory, this.gun, this.projectile, this.impact, this.zoom, this.commands);
        this.iconBar.row().resize();

        this.main.add(this.uiOrbitCamera);

        if (gun != null)
        {
            this.sections.put(this.sectionGun, this.gun);
            this.sections.put(this.sectionProjectile, this.projectile);
            this.sections.put(this.sectionImpact, this.impact);
            this.sections.put(this.sectionZoom, this.zoom);
            this.sections.put(this.sectionCommands, this.commands);
        }

        ItemEditorLayout.mount(this.main, this.preview, this.iconBar, this.sectionTitle, this.sections.keySet());

        int index = Math.max(0, Math.min(lastSection, this.sections.size() - 1));

        this.setSection(CollectionUtils.getKey(this.sections, (UIIcon) this.iconBar.getChildren().get(index)));
        this.main.keys().register(Keys.FILM_CONTROLLER_CYCLE_EDITORS, () ->
        {
            List<UIIcon> children = this.iconBar.getChildren(UIIcon.class);
            int i = children.indexOf(this.sections.get(this.currentSection));
            int newIndex = MathUtils.cycler(i + (Window.isShiftPressed() ? -1 : 1), children);

            this.setSection(CollectionUtils.getKey(this.sections, children.get(newIndex)));
            UIUtils.playClick();
        });
    }

    private void createGunSection(GunProperties gun)
    {
        /* Gun properties */
        UIToggle launch = new UIToggle(UIKeys.GUN_ITEM_LAUNCH, (b) -> gun.launch = b.getValue());
        UITrackpad launchPower = new UITrackpad((v) -> gun.launchPower = v.floatValue());
        UIToggle launchAdditive = new UIToggle(UIKeys.GUN_ITEM_ADDITIVE, (b) -> gun.launchAdditive = b.getValue());
        UITrackpad scatterX = new UITrackpad((v) -> gun.scatterX = v.floatValue());
        UITrackpad scatterY = new UITrackpad((v) -> gun.scatterY = v.floatValue());
        UITrackpad projectiles = new UITrackpad((v) -> gun.projectiles = v.intValue()).limit(1).integer();

        launch.setValue(gun.launch);
        launchPower.setValue(gun.launchPower);
        launchAdditive.setValue(gun.launchAdditive);
        scatterX.setValue(gun.scatterX);
        scatterX.tooltip(UIKeys.GUN_ITEM_SCATTER_V);
        scatterY.setValue(gun.scatterY);
        scatterY.tooltip(UIKeys.GUN_ITEM_SCATTER_H);
        projectiles.setValue(gun.projectiles);
        projectiles.limit(1).integer();

        this.sectionGun = UI.scrollView(5, 10,
            launch, launchPower, launchAdditive,
            UI.label(UIKeys.GUN_ITEM_SCATTER).background().marginTop(UIConstants.SECTION_GAP), UI.row(scatterY, scatterX),
            UI.label(UIKeys.GUN_ITEM_PROJECTILES).background().marginTop(UIConstants.SECTION_GAP), projectiles
        );
        this.gun = new UIIcon(Icons.GEAR, (b) -> this.setSection(this.sectionGun));
        this.gun.tooltip(UIKeys.GUN_ITEM_TITLE);
    }

    private void createProjectileSection(GunProperties gun)
    {
        /* Projectile */
        UINestedEdit projectileForm = new UINestedEdit((edit) -> UIFormPalette.open(this.main, edit, gun.projectileForm, (f) ->
        {
            gun.projectileForm = FormUtils.copy(f);
            this.sectionProjectile.getChildren(UINestedEdit.class).get(0).setForm(f);
        })).keybinds();
        UIPropTransform projectileTransform = new UIPropTransform();
        UIToggle useTarget = new UIToggle(UIKeys.GUN_PROJECTILE_USE_TARGET, (b) -> gun.useTarget = b.getValue());
        UITrackpad lifeSpan = new UITrackpad((v) -> gun.lifeSpan = v.intValue());
        UITrackpad speed = new UITrackpad((v) -> gun.speed = v.floatValue());
        UITrackpad friction = new UITrackpad((v) -> gun.friction = v.floatValue());
        UITrackpad gravity = new UITrackpad((v) -> gun.gravity = v.floatValue());
        UIToggle yaw = new UIToggle(UIKeys.GUN_PROJECTILE_YAW, (b) -> gun.yaw = b.getValue());
        UIToggle pitch = new UIToggle(UIKeys.GUN_PROJECTILE_PITCH, (b) -> gun.pitch = b.getValue());
        UITrackpad fadeIn = new UITrackpad((v) -> gun.fadeIn = v.intValue());
        UITrackpad fadeOut = new UITrackpad((v) -> gun.fadeOut = v.intValue());

        projectileForm.setForm(gun.projectileForm);
        projectileTransform.setTransform(gun.projectileTransform);
        useTarget.setValue(gun.useTarget);
        lifeSpan.setValue(gun.lifeSpan);
        speed.setValue(gun.speed);
        friction.setValue(gun.friction);
        gravity.setValue(gun.gravity);
        yaw.setValue(gun.yaw);
        yaw.tooltip(UIKeys.GUN_PROJECTILE_YAW_TOOLTIP);
        pitch.setValue(gun.pitch);
        pitch.tooltip(UIKeys.GUN_PROJECTILE_PITCH_TOOLTIP);
        fadeIn.setValue(gun.fadeIn);
        fadeIn.limit(0).integer().tooltip(UIKeys.GUN_PROJECTILE_FADE_IN);
        fadeOut.setValue(gun.fadeOut);
        fadeOut.limit(0).integer().tooltip(UIKeys.GUN_PROJECTILE_FADE_OUT);

        this.sectionProjectile = UI.scrollView(5, 10,
            UI.label(UIKeys.GUN_PROJECTILE_FORM).background(), projectileForm,
            UI.label(UIKeys.GUN_PROJECTILE_TRANSFORM).background().marginTop(UIConstants.SECTION_GAP), projectileTransform,
            useTarget.marginTop(UIConstants.SECTION_GAP),
            UI.label(UIKeys.GUN_PROJECTILE_LIFE_SPAN).background().marginTop(UIConstants.SECTION_GAP), lifeSpan,
            UI.label(UIKeys.GUN_PROJECTILE_SPEED).background().marginTop(UIConstants.SECTION_GAP), speed,
            UI.label(UIKeys.GUN_PROJECTILE_FRICTION).background(), friction,
            UI.label(UIKeys.GUN_PROJECTILE_GRAVITY).background(), gravity,
            UI.label(UIKeys.GUN_PROJECTILE_ROTATIONS).background().marginTop(UIConstants.SECTION_GAP), UI.row(yaw, pitch),
            UI.label(UIKeys.GUN_PROJECTILE_FADING).background().marginTop(UIConstants.SECTION_GAP), UI.row(fadeIn, fadeOut)
        );
        this.projectile = new UIIcon(Icons.BULLET, (b) -> this.setSection(this.sectionProjectile));
        this.projectile.tooltip(UIKeys.GUN_PROJECTILE_TITLE);
    }

    private void createImpactSection(GunProperties gun)
    {
        /* Impact */
        UINestedEdit impactForm = new UINestedEdit((edit) -> UIFormPalette.open(this.main, edit, gun.impactForm, (f) ->
        {
            gun.impactForm = FormUtils.copy(f);
            this.sectionImpact.getChildren(UINestedEdit.class).get(0).setForm(f);
        })).keybinds();
        UITrackpad bounceHits = new UITrackpad((v) -> gun.bounces = v.intValue());
        UITrackpad bounceDamping = new UITrackpad((v) -> gun.bounceDamping = v.floatValue());
        UIToggle vanish = new UIToggle(UIKeys.GUN_IMPACT_VANISH, (b) -> gun.vanish = b.getValue());
        UITrackpad damage = new UITrackpad((v) -> gun.damage = v.floatValue());
        UITrackpad knockback = new UITrackpad((v) -> gun.knockback = v.floatValue());
        UIToggle collideBlocks = new UIToggle(UIKeys.GUN_IMPACT_BLOCKS, (b) -> gun.collideBlocks = b.getValue());
        UIToggle collideEntities = new UIToggle(UIKeys.GUN_IMPACT_ENTITIES, (b) -> gun.collideEntities = b.getValue());

        impactForm.setForm(gun.impactForm);
        bounceHits.setValue(gun.bounces);
        bounceDamping.setValue(gun.bounceDamping);
        vanish.setValue(gun.vanish);
        damage.setValue(gun.damage);
        knockback.setValue(gun.knockback);
        collideBlocks.setValue(gun.collideBlocks);
        collideEntities.setValue(gun.collideEntities);

        this.sectionImpact = UI.scrollView(5, 10,
            UI.label(UIKeys.GUN_IMPACT_FORM).background(), impactForm,
            UI.label(UIKeys.GUN_IMPACT_BOUNCES).background().marginTop(UIConstants.SECTION_GAP), bounceHits,
            UI.label(UIKeys.GUN_IMPACT_BOUNCE_DAMPING).background(), bounceDamping,
            vanish.marginTop(UIConstants.SECTION_GAP),
            UI.label(UIKeys.GUN_IMPACT_DAMAGE).background().marginTop(UIConstants.SECTION_GAP), damage,
            UI.label(UIKeys.GUN_IMPACT_KNOCKBACK).background().marginTop(UIConstants.SECTION_GAP), knockback,
            UI.label(UIKeys.GUN_IMPACT_COLLISION).background().marginTop(UIConstants.SECTION_GAP), UI.row(collideBlocks, collideEntities)
        );
        this.impact = new UIIcon(Icons.DOWNLOAD, (b) -> this.setSection(this.sectionImpact));
        this.impact.tooltip(UIKeys.GUN_IMPACT_TITLE);
    }

    private void createZoomSection(GunProperties gun)
    {
        /* Zoom */
        UINestedEdit zoomForm = new UINestedEdit((edit) -> UIFormPalette.open(this.main, edit, gun.getZoomForm(), (f) ->
        {
            gun.setZoomForm(FormUtils.copy(f));
            this.sectionZoom.getChildren(UINestedEdit.class).get(0).setForm(f);
        })).keybinds();
        UIPropTransform zoomTransform = new UIPropTransform();
        UITextbox cmdZoomOn = new UITextbox(10000, (t) -> gun.cmdZoomOn = t);
        UITextbox cmdZoomOff = new UITextbox(10000, (t) -> gun.cmdZoomOff = t);
        UIIcon fovInterp = new UIIcon(Icons.GRAPH, (b) ->
        {
            this.context.replaceContextMenu(new UIInterpolationContextMenu(gun.fovInterp));
        });
        UITrackpad fovDuration = new UITrackpad((v) -> gun.fovDuration = v.intValue());
        UITrackpad fovTarget = new UITrackpad((v) -> gun.fovTarget = v.floatValue());

        zoomForm.setForm(gun.getZoomForm());
        zoomTransform.setTransform(gun.zoomTransform);
        cmdZoomOn.setText(gun.cmdZoomOn);
        cmdZoomOff.setText(gun.cmdZoomOff);
        fovDuration.limit(1, 1000, true);
        fovDuration.setValue(gun.fovDuration);
        fovTarget.limit(0.001D, 179.999F);
        fovTarget.setValue(gun.fovTarget);

        this.sectionZoom = UI.scrollView(5, 10,
            UI.label(UIKeys.GUN_ZOOM_FORM).background(), zoomForm, zoomTransform,
            UI.label(UIKeys.GUN_ZOOM_ON).background().marginTop(UIConstants.SECTION_GAP), cmdZoomOn,
            UI.label(UIKeys.GUN_ZOOM_OFF).background(), cmdZoomOff,
            UI.label(UIKeys.GUN_ZOOM_FOV_DURATION).background().marginTop(UIConstants.SECTION_GAP), UI.row(fovDuration, fovInterp),
            UI.label(UIKeys.GUN_ZOOM_FOV_TARGET).background().marginTop(UIConstants.SECTION_GAP), fovTarget
        );
        this.zoom = new UIIcon(Icons.SEARCH, (b) -> this.setSection(this.sectionZoom));
        this.zoom.tooltip(UIKeys.GUN_ZOOM_TITLE);
    }

    private void createCommandsSection(GunProperties gun)
    {
        /* Commands */
        UITextbox cmdFiring = new UITextbox(10000, (t) -> gun.cmdFiring = t);
        UITextbox cmdImpact = new UITextbox(10000, (t) -> gun.cmdImpact = t);
        UITextbox cmdVanish = new UITextbox(10000, (t) -> gun.cmdVanish = t);
        UITextbox cmdTicking = new UITextbox(10000, (t) -> gun.cmdTicking = t);
        UITrackpad ticking = new UITrackpad((v) -> gun.ticking = v.intValue());

        cmdFiring.setText(gun.cmdFiring);
        cmdImpact.setText(gun.cmdImpact);
        cmdVanish.setText(gun.cmdVanish);
        cmdTicking.setText(gun.cmdTicking);
        ticking.limit(0).integer().setValue(gun.ticking);
        ticking.tooltip(UIKeys.GUN_COMMANDS_TICKING_TOOLTIP);

        this.sectionCommands = UI.scrollView(5, 10,
            UI.label(UIKeys.GUN_COMMANDS_FIRING).background(), cmdFiring,
            UI.label(UIKeys.GUN_COMMANDS_IMPACT).background(), cmdImpact,
            UI.label(UIKeys.GUN_COMMANDS_VANISH).background(), cmdVanish,
            UI.label(UIKeys.GUN_COMMANDS_TICKING).background(), cmdTicking,
            ticking
        );
        this.commands = new UIIcon(Icons.CONSOLE, (b) -> this.setSection(this.sectionCommands));
        this.commands.tooltip(UIKeys.GUN_COMMANDS_TITLE);
    }

    private UIElement createTransform(Transform transform, Supplier<Form> formSupplier, Consumer<Form> formConsumer)
    {
        UIElement section = UI.scrollView(5, 10);
        UINestedEdit uiPickEdit = new UINestedEdit((edit) -> UIFormPalette.open(this.main, edit, formSupplier.get(), (f) ->
        {
            formConsumer.accept(FormUtils.copy(f));
            section.getChildren(UINestedEdit.class).get(0).setForm(f);
        })).keybinds();
        UIPropTransform uiTransform = new UIPropTransform();

        uiPickEdit.setForm(formSupplier.get());
        uiTransform.enableHotkeys().h(95);
        uiTransform.setTransform(transform);

        section.add(uiPickEdit, uiTransform);

        return section;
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
        boolean thirdPerson = this.currentSection == this.sectionTp;
        boolean visible = this.main.isVisible() && this.main.getChildren(UIFormPalette.class).isEmpty();

        this.uiOrbitCamera.setEnabled(visible && thirdPerson);
        this.uiOrbitCamera.setControl(visible && thirdPerson);

        if (!visible)
        {
            this.preview.getGizmo().stop();
            this.uiOrbitCamera.orbit.reset();
            this.uiOrbitCamera.orbit.release();
        }

        this.previewSession.update(visible, this.context, this.preview.getViewport(),
            thirdPerson ? this.orbitCameraController : null,
            thirdPerson ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    @Override
    public void onClose(UIBaseMenu nextMenu)
    {
        super.onClose(nextMenu);

        this.saveSection();
        this.preview.getGizmo().stop();
        this.uiOrbitCamera.orbit.reset();
        this.uiOrbitCamera.orbit.release();
        this.previewSession.close();
        ClientNetwork.sendModelBlockTransforms(this.properties.toData());
    }

    private void saveSection()
    {
        lastSection = this.iconBar.getChildren().indexOf(this.sections.get(this.currentSection));
    }

    private void setSection(UIElement element)
    {
        this.uiOrbitCamera.orbit.reset();
        this.uiOrbitCamera.orbit.release();
        this.uiOrbitCamera.setEnabled(element == this.sectionTp);

        for (UIElement uiElement : this.sections.keySet())
        {
            uiElement.setVisible(false);
        }

        element.setVisible(true);

        this.currentSection = element;
        List<UIPropTransform> transforms = element.getChildren(UIPropTransform.class);
        this.preview.getGizmo().select(transforms.isEmpty() ? null : transforms.get(0));
        int index = this.iconBar.getChildren().indexOf(this.sections.get(element));

        this.sectionTitle.label = switch (index)
        {
            case 1 -> UIKeys.MODEL_BLOCKS_TRANSFORM_THIRD_PERSON;
            case 2 -> UIKeys.MODEL_BLOCKS_TRANSFORM_FIRST_PERSON;
            case 3 -> UIKeys.MODEL_BLOCKS_TRANSFORM_INVENTORY;
            case 4 -> UIKeys.GUN_ITEM_TITLE;
            case 5 -> UIKeys.GUN_PROJECTILE_TITLE;
            case 6 -> UIKeys.GUN_IMPACT_TITLE;
            case 7 -> UIKeys.GUN_ZOOM_TITLE;
            case 8 -> UIKeys.GUN_COMMANDS_TITLE;
            default -> UIKeys.MODEL_BLOCKS_TRANSFORM_DEFAULT;
        };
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
