package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayPicker;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Chooses the target of a constraint among the paths of the film: the replay, which of its paths when it has several, and why the
 * constraint does nothing when it cannot be followed.
 */
public class UIPathTarget extends UIElement
{
    /** Whether it can be followed asks for the matrices of other actors, so it is looked at a few times in a second. */
    private static final long CHECK_NANOS = 250_000_000L;

    private final UIReplayPicker replay;
    private final UIButton path;
    private final UIText problem = new UIText();
    private final Runnable relayout;

    private ConstraintModifier constraint;
    private Film film;
    private String uid = "";
    private String member = "";
    private IKey shown;
    private long checked;

    /**
     * @param chosen   gets the uid of the replay and the path in it, which are chosen together
     * @param relayout called when it takes another height
     */
    public UIPathTarget(BiConsumer<String, String> chosen, Runnable relayout)
    {
        this.relayout = relayout;
        this.replay = new UIReplayPicker((uid) -> chosen.accept(uid, PathChoice.getFirst(ReplayChoice.find(ReplayChoice.filmOf(this.getContext()), uid))), relayout);
        this.replay.filter(PathChoice::hasPath);
        this.replay.tooltip(ConstraintLabels.pathTip("target"));
        this.path = new UIButton(IKey.EMPTY, (b) -> PathChoice.open(this.getContext(), this.getForm(), this.member, (path) -> chosen.accept(this.uid, path)));
        this.path.tooltip(ConstraintLabels.pathTip("target_member"));
        this.problem.color(Colors.ORANGE, true);

        this.column(4).vertical().stretch();
    }

    public UIReplayPicker getReplayPicker()
    {
        return this.replay;
    }

    public UIButton getPathButton()
    {
        return this.path;
    }

    /** The form of the replay that is chosen, or {@code null}. */
    public Form getForm()
    {
        Replay target = ReplayChoice.find(ReplayChoice.filmOf(this.getContext()), this.uid);

        return target == null ? null : target.form.get();
    }

    public PathForm getPath()
    {
        return PathForm.find(this.getForm(), this.member);
    }

    public void set(ConstraintModifier constraint, String uid, String member)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

        this.film = panel == null ? null : panel.getData();

        /* The panel is filled again while the film plays: only another target has to be looked at right away */
        if (constraint != this.constraint || !uid.equals(this.uid) || !member.equals(this.member))
        {
            this.checked = 0L;
        }

        this.constraint = constraint;
        this.uid = uid;
        this.member = member;
        this.replay.set(this.film, uid, panel == null ? null : panel.replayEditor.getReplay());

        List<String> paths = PathForm.findAll(this.getForm());

        this.path.label = PathChoice.getLabel(this.getForm(), member);
        this.mount(this.film != null, paths.size() > 1 || paths.size() == 1 && !paths.contains(member), this.shown);
    }

    /** Puts in the rows there are. The replays are of a film, so outside one there is only a note. */
    private void mount(boolean film, boolean several, IKey note)
    {
        IKey text = film ? note : ConstraintLabels.common("only_film");
        List<UIElement> rows = film ? (several ? List.of(this.replay, this.path) : List.of(this.replay)) : List.of();
        List<UIElement> all = text == null ? rows : concat(rows, this.problem);

        boolean same = this.getChildren().equals(all) && (text == null || text.get().equals(this.problem.getText().get()));

        this.shown = note;

        if (same)
        {
            return;
        }

        if (text != null)
        {
            this.problem.text(text);
        }

        this.removeAll();
        all.forEach(this::add);
        this.relayout.run();
    }

    private static List<UIElement> concat(List<UIElement> rows, UIElement last)
    {
        List<UIElement> all = new ArrayList<>(rows);

        all.add(last);

        return all;
    }

    @Override
    public void render(UIContext context)
    {
        UIFilmPanel panel = this.constraint == null ? null : ReplayChoice.panelOf(context);

        /* It may have been filled before it was in the tree, where the film is found from */
        if (this.constraint != null && (panel == null ? null : panel.getData()) != this.film)
        {
            this.set(this.constraint, this.uid, this.member);
        }

        long now = System.nanoTime();

        if (panel != null && now - this.checked > CHECK_NANOS)
        {
            IKey problem = ConstraintProblem.find(panel, this.constraint, this.uid);

            this.checked = now;

            if (!Objects.equals(problem == null ? null : problem.get(), this.shown == null ? null : this.shown.get()))
            {
                this.mount(true, this.path.getParent() == this, problem);
            }
        }

        super.render(context);
    }
}
