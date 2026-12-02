import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormMaterial;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.forms.states.StatePlayer;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureModifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.types.variables.RuleMode;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import java.util.Set;

/**
 * Checks the Texture Overlay: the tracks of the owner form, of a body part and of a material lay their image over the textures in
 * a film pass and in an animation state, the value underneath comes back when the layer stops acting, and the scope, the
 * intensity, the stack order and a rule on the time decide which image shows. It runs inside the client (a body part needs the
 * registries of the game) as a temporary addon that closes the game when done, and changes no saved settings.
 */
public class OverlayTextureCheck implements BBSAddonMod
{
    private static final Link BASE = Link.bbs("textures/base.png");
    private static final Link PART_BASE = Link.bbs("textures/part_base.png");
    private static final Link FIRST = Link.bbs("textures/first.png");
    private static final Link SECOND = Link.bbs("textures/second.png");

    private static int failures;

    private boolean tested;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    /** An owner model form with a material, a billboard body part, and a film stack with its keys. */
    private static final class Setup
    {
        private final ModelForm owner = new ModelForm();
        private final BillboardForm billboard = new BillboardForm();
        private final BodyPart part = new BodyPart("");
        private final FormMaterial material;
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final ModifierStack stack = new ModifierStack("context", ModifierStackKind.REPLAY);
        private final String partId;

        private Setup()
        {
            this.owner.texture.set(BASE);
            this.billboard.texture.set(PART_BASE);
            this.part.setForm(this.billboard);
            this.owner.parts.addBodyPart(this.part);
            this.material = this.owner.materials.ensure("skin/head");
            this.partId = "bp/" + this.part.getUid() + "/self";
        }

        private OverlayTextureModifier overlay()
        {
            OverlayTextureModifier overlay = new OverlayTextureModifier();

            this.stack.addModifier(overlay);

            return overlay;
        }

        private void lay(OverlayTextureModifier overlay, String trackId, float tick, Link link)
        {
            key(this.maps, overlay, trackId, tick, link);
        }

        private void pass(float tick)
        {
            ModifierReplayOverlay.applyPropertyOverlays(this.owner, ModifierKeyframeContext.FILM_REPLAY, this.maps, tick, this.stack);
        }
    }

    @SuppressWarnings("unchecked")
    private static void key(ModifierKeyframeMaps maps, OverlayTextureModifier overlay, String trackId, float tick, Link link)
    {
        String id = overlay.instanceId.get();
        ModifierKeyframeBank bank = maps.getActiveBank(id);
        KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.getOrCreate(OverlayTextureTracks.pathOf(id, bank, trackId), KeyframeFactories.LINK);

        channel.insert(tick, link);
    }

    private static void checkFilm()
    {
        Setup setup = new Setup();
        OverlayTextureModifier overlay = setup.overlay();

        setup.lay(overlay, "self", 5F, FIRST);
        setup.lay(overlay, setup.partId, 0F, SECOND);

        setup.pass(0F);
        check(BASE.equals(setup.owner.texture.get()), "before its first key a track lets the texture through");
        check(SECOND.equals(setup.billboard.texture.get()), "the track of a body part lays over its texture");

        setup.pass(5F);
        check(FIRST.equals(setup.owner.texture.get()), "the track of the owner lays over its texture");
        check(BASE.equals(setup.owner.texture.getOriginalValue()), "the stored texture is not touched");

        /* What a base track writes stays underneath */
        setup.owner.texture.setRuntimeValue(PART_BASE);
        setup.pass(6F);
        check(FIRST.equals(setup.owner.texture.get()), "the layer is above the value of a base track");

        overlay.muted.set(true);
        setup.pass(6F);
        check(PART_BASE.equals(setup.owner.texture.get()), "muted: the base track shows again");
        check(PART_BASE.equals(setup.billboard.texture.get()), "muted: the body part shows its own again");
        overlay.muted.set(false);
        setup.owner.texture.setRuntimeValue(null);

        overlay.enabled.set(false);
        setup.pass(6F);
        check(BASE.equals(setup.owner.texture.get()), "disabled: the texture of the form shows");
        overlay.enabled.set(true);

        overlay.envelope.set(0.49F);
        setup.pass(6F);
        check(BASE.equals(setup.owner.texture.get()), "an image that cannot be mixed does not show under half intensity");
        overlay.envelope.set(0.5F);
        setup.pass(6F);
        check(FIRST.equals(setup.owner.texture.get()), "and shows whole from half intensity");
        overlay.envelope.set(1F);

        setup.lay(overlay, "self", 10F, ModifierLinks.NONE);
        setup.pass(10F);
        check(BASE.equals(setup.owner.texture.get()), "a key with no image lets the texture through");

        setup.stack.removeModifier(overlay);
        setup.pass(6F);
        check(BASE.equals(setup.owner.texture.get()) && PART_BASE.equals(setup.billboard.texture.get()), "a removed overlay leaves nothing behind");
    }

    private static void checkMaterialsAndScope()
    {
        Setup setup = new Setup();
        OverlayTextureModifier overlay = setup.overlay();
        String materialId = OverlayTextureTracks.materialId("self", "skin/head");

        setup.lay(overlay, materialId, 0F, FIRST);
        setup.pass(0F);
        check(FIRST.equals(setup.material.texture.get()), "the track of a material lays over its texture");
        check(BASE.equals(setup.owner.texture.get()), "and leaves the texture of the form alone");

        setup.lay(overlay, "self", 0F, SECOND);
        setup.lay(overlay, setup.partId, 0F, SECOND);
        overlay.targetFilter.scope.set(ModifierScope.LIMB.id);
        setup.pass(0F);
        check(BASE.equals(setup.owner.texture.get()) && PART_BASE.equals(setup.billboard.texture.get()) && setup.material.texture.get() == null, "limb scope with nothing ticked lays nothing");

        overlay.targetFilter.targets.set(Set.of(setup.partId));
        setup.pass(0F);
        check(SECOND.equals(setup.billboard.texture.get()) && BASE.equals(setup.owner.texture.get()), "limb scope: only the ticked body part");

        overlay.targetFilter.targets.set(Set.of("self"));
        setup.pass(0F);
        check(SECOND.equals(setup.owner.texture.get()) && FIRST.equals(setup.material.texture.get()) && PART_BASE.equals(setup.billboard.texture.get()), "limb scope: a ticked form brings its materials, not its body parts");
    }

    private static void checkStack()
    {
        Setup setup = new Setup();
        OverlayTextureModifier lower = setup.overlay();
        OverlayTextureModifier upper = setup.overlay();

        setup.lay(lower, "self", 0F, FIRST);
        setup.lay(upper, "self", 5F, SECOND);

        setup.pass(0F);
        check(FIRST.equals(setup.owner.texture.get()), "a later overlay with nothing to show lets the earlier one through");
        setup.pass(5F);
        check(SECOND.equals(setup.owner.texture.get()), "the later overlay of the stack wins");
    }

    private static void checkTimeRule()
    {
        Setup setup = new Setup();
        OverlayTextureModifier overlay = setup.overlay();
        VariablesModifier variables = new VariablesModifier();
        VariableRule rule = new VariableRule("rule");

        setup.lay(overlay, "self", 0F, FIRST);
        setup.lay(overlay, "self", 10F, SECOND);
        rule.targetModifier.set(overlay.instanceId.get());
        rule.targetParam.set("time");
        rule.mode.set(RuleMode.EVERY_N.id);
        rule.n.set(1);
        rule.value.set(10F);
        variables.rules.addRule(rule);
        setup.stack.addModifier(variables);

        setup.pass(0F);
        check(SECOND.equals(setup.owner.texture.get()), "a rule on the time moves the tick the tracks are read at");
    }

    private static void checkState()
    {
        Setup setup = new Setup();
        OverlayTextureModifier film = setup.overlay();
        AnimationState state = new AnimationState("state");
        OverlayTextureModifier overlay = new OverlayTextureModifier();
        OverlayTextureModifier other = new OverlayTextureModifier();
        AnimationState second = new AnimationState("second");

        setup.lay(film, "self", 0F, FIRST);
        state.fadeIn.set(0);
        state.fadeOut.set(0);
        state.contextModifiers.addModifier(overlay);
        key(state.modifierKeyframes, overlay, "self", 0F, SECOND);
        key(state.modifierKeyframes, overlay, setup.partId, 0F, SECOND);
        second.fadeIn.set(0);
        second.fadeOut.set(0);
        second.contextModifiers.addModifier(other);
        key(second.modifierKeyframes, other, setup.partId, 0F, FIRST);

        setup.pass(0F);

        StatePlayer player = new StatePlayer(state);
        StatePlayer later = new StatePlayer(second);

        player.assignValues(setup.owner, 0.5F);
        check(SECOND.equals(setup.owner.texture.get()) && SECOND.equals(setup.billboard.texture.get()), "an animation state lays its images, above the ones of the film");

        later.assignValues(setup.owner, 0.5F);
        check(SECOND.equals(setup.owner.texture.get()) && FIRST.equals(setup.billboard.texture.get()), "a second state lays over the first one and keeps the rest of it");

        player.resetValues(setup.owner);
        later.resetValues(setup.owner);
        check(FIRST.equals(setup.owner.texture.get()) && PART_BASE.equals(setup.billboard.texture.get()), "after the draw the states take their images away and the film keeps its own");
    }

    private static void checkIdsAndHosts()
    {
        String material = OverlayTextureTracks.materialId("bp/a/self", "skin:head/left");
        OverlayTextureTracks.Target target = OverlayTextureTracks.parse(material);

        check(target != null && "bp/a/self".equals(target.formId()) && "bp/a/".equals(target.chain())
            && "skin:head/left".equals(OverlayTextureTracks.materialName(target.material())), "the id of a material track gives its form and its name");
        check(OverlayTextureTracks.parse("self").material().isEmpty() && OverlayTextureTracks.parse("limb/head") == null, "a track id is a form or a material of one");

        String path = ModifierKeyframePaths.textureTrackPath("i", ModifierKeyframeBank.COMPACT, material);

        check(ModifierKeyframePaths.isTextureTrackPath(path) && material.equals(ModifierKeyframePaths.extractTextureTrackTarget(path))
            && !ModifierKeyframePaths.isFloatCompanionPath(path) && !ModifierKeyframePaths.isPoseTrackPath(path)
            && ModifierKeyframePaths.isOverlayTrackPath(path), "a texture track path is told apart from the other tracks");

        check(!new ModifierStack("form", ModifierStackKind.FORM).accepts(new OverlayTextureModifier()), "the stack of a form refuses it");
        check(new ModifierStack("state", ModifierStackKind.STATE).accepts(new OverlayTextureModifier()), "the stack of a state accepts it");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null)
                {
                    return;
                }

                this.tested = true;

                try
                {
                    run();
                }
                catch (Throwable error)
                {
                    System.out.println("FAIL OverlayTextureCheck threw");
                    error.printStackTrace();
                }
                finally
                {
                    client.scheduleStop();
                }
            }));
    }

    private static void run()
    {
        /* The runtime value is not saved: the setting of the user stays as it is */
        BBSSettings.modifiersEnabled.setRuntimeValue(true);

        try
        {
            check(ModifierRegistry.INSTANCE.get(Link.bbs("overlay_texture")) != null, "the type is registered");

            checkFilm();
            checkMaterialsAndScope();
            checkStack();
            checkTimeRule();
            checkState();
            checkIdsAndHosts();
        }
        finally
        {
            BBSSettings.modifiersEnabled.setRuntimeValue(null);
        }

        System.out.println(failures > 0 ? "FAIL OverlayTextureCheck: " + failures + " failure(s)" : "PASS OverlayTextureCheck ok");
    }
}
