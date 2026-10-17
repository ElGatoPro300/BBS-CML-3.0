import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.AnchorKeyframeEdit;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

/** Temporary, unsaved native UI fixture; never loads or changes a user's film or world. */
public class AnchorInteractionCheck implements BBSAddonMod
{
    private boolean started;

    public static final class Fixture extends UIBaseMenu
    {
        final Film film = new Film();
        final IntObjectMap<IEntity> entities = new IntObjectHashMap<>();
        final Keyframe<Anchor> frame;
        final UIAnchorKeyframeFactory inspector;
        int changes;

        Fixture()
        {
            for (int index = 0; index < 3; index++)
            {
                Replay replay = this.film.replays.addReplay();
                AnchorForm form = new AnchorForm();
                BodyPart hand = new BodyPart("0");
                hand.setForm(new AnchorForm());
                hand.transform.get().translate.set(2F, 1F, 0F);
                form.parts.add(hand);
                replay.form.set(form);
                replay.keyframes.x.insert(0F, index == 0 ? 10D : index == 1 ? 3D : -20D);
                replay.keyframes.x.insert(40F, index == 0 ? 50D : index == 1 ? 100D : -5D);
                StubEntity entity = new StubEntity();
                entity.setForm(form);
                this.entities.put(index, entity);
            }
            Replay child = this.film.replays.getList().get(1);
            KeyframeChannel<Anchor> channel = child.properties.getOrCreate(child.form.get(), "anchor");
            channel.insert(0F, new Anchor());
            channel.insert(20F, new Anchor());
            this.frame = channel.get(1);
            this.frame.postCallback((value, flags) ->
            {
                this.changes++;
                System.out.println("ANCHOR_UI_EDIT " + this.frame.getValue().toData());
            });
            this.inspector = new UIAnchorKeyframeFactory(this.frame, new UIKeyframes(null),
                () -> new AnchorKeyframeEdit.Context(this.film, this.entities, 1));
            this.inspector.relative(this.main).xy(12, 12).wh(290, 350);
            this.main.add(this.inspector);
            UIElement preview = new UIElement()
            {
                @Override
                public void render(UIContext context)
                {
                    this.area.render(context.batcher, 0xff10151f);
                    FilmAnchorSampler sample = new FilmAnchorSampler(Fixture.this.film, Fixture.this.frame.getTick(), null);
                    Matrix4f matrix = AnchorResolver.resolve(sample, Fixture.this.frame.getValue(), sample.node(1).matrix(), 1).matrix();
                    context.batcher.textShadow(Fixture.this.frame.getValue().toData().toString(), this.area.x + 8, this.area.y + 8);
                    context.batcher.textShadow(matrix.getTranslation(new Vector3f()).toString(), this.area.x + 8, this.area.y + 30);
                    context.batcher.box(this.area.x + 40, this.area.y + 80, this.area.x + 60, this.area.y + 100, 0xff2288ff);
                    super.render(context);
                }
            };
            preview.relative(this.main).xy(315, 12).w(1F, -325).h(1F, -24);
            this.main.add(preview);
        }

        void click(int x, int y)
        {
            this.mouseClicked(x, y, 0);
            this.mouseReleased(x, y, 0);
        }

        void button(IKey key)
        {
            UIButton button = this.inspector.getChildren(UIButton.class).stream()
                .filter(item -> item.label == key).findFirst().orElseThrow();
            this.click(button.area.mx(), button.area.my());
        }

        UIBonePickerContextMenu picker()
        {
            require(this.context.hasContextMenu(), "Expected an open picker");
            return (UIBonePickerContextMenu) this.context.contextMenu;
        }

        void row(String id)
        {
            UIBonePickerContextMenu picker = this.picker();
            int index = picker.bones.getList().indexOf(id);
            require(index >= 0, "Missing picker row: " + id);
            this.click(picker.bones.area.x + 60, picker.bones.area.y + index * picker.bones.scroll.scrollItemSize
                + picker.bones.scroll.scrollItemSize / 2 - (int) picker.bones.scroll.getScroll());
        }

        void actor(int index)
        {
            String id = this.picker().bones.getList().stream().filter(label -> label.startsWith(index + " - "))
                .findFirst().orElseThrow();
            this.row(id);
        }

        Matrix4f matrix()
        {
            FilmAnchorSampler sample = new FilmAnchorSampler(this.film, this.frame.getTick(), null);
            return AnchorResolver.resolve(sample, this.frame.getValue(), sample.node(1).matrix(), 1).matrix();
        }

        void check()
        {
            this.resize(900, 500);
            this.button(UIKeys.ANCHOR_GRAB);
            UIBonePickerContextMenu actorPicker = this.picker();
            this.actor(1);
            require(this.context.contextMenu == actorPicker && this.changes == 0, "Self attachment was selectable");
            this.actor(0);
            require(this.context.contextMenu != actorPicker, "Selecting an actor failed to open the bone picker");
            require(this.changes == 0, "Actor selection mutated the anchor before bone confirmation");
            this.row("0");
            require(!this.context.hasContextMenu(), "Bone picker stayed open after confirmation");
            require(this.frame.getValue().replay == 0 && this.frame.getValue().attachment.equals("0")
                && this.changes == 1, "Grab did not commit exactly one edit");
            Matrix4f grabbed = this.matrix();
            this.button(UIKeys.ANCHOR_TRANSFER);
            this.actor(2);
            this.row("0");
            require(this.frame.getValue().replay == 2 && this.matrix().equals(grabbed, 0.001F), "Transfer jumped or did not commit");
            this.button(UIKeys.ANCHOR_RELEASE);
            require(this.frame.getValue().world && this.matrix().equals(grabbed, 0.001F)
                && !this.context.hasContextMenu(), "Release opened a picker or moved the object");
            this.button(UIKeys.ANCHOR_FOLLOW_TRACK);
            require(!this.frame.getValue().world && this.frame.getValue().replay == -1
                && !this.context.hasContextMenu(), "Follow track did not detach directly");
            int changes = this.changes;
            this.button(UIKeys.ANCHOR_GRAB);
            this.actor(0);
            this.context.closeContextMenu();
            require(this.changes == changes, "Cancelling the bone picker modified the film");
            Film roundTrip = new Film();
            roundTrip.fromData(this.film.toData());
            require(roundTrip.toData().equals(this.film.toData()), "UI edits failed save/load");
            System.out.println("PASS: native mouse clicks through grab, self exclusion, actor-to-bone popup, transfer, release, follow, cancellation and save/load");
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.started && client.getOverlay() == null)
                {
                    this.started = true;
                    client.execute(() ->
                    {
                        try
                        {
                            Fixture fixture = new Fixture();
                            UIScreen.open(fixture);
                            fixture.check();
                        }
                        catch (Throwable error)
                        {
                            System.err.println("FAIL: anchor native interaction");
                            error.printStackTrace();
                        }
                    });
                }
            }));
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
