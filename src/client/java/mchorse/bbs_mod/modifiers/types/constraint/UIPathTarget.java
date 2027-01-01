package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.UIKeys;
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
 * Chooses the target of a constraint among the paths of the film and the ones of its own form: the replay, which of its paths, and why the
 * constraint does nothing when it cannot be followed. Outside a film there is only its own form.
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
    private Form owner;
    private String uid = "";
    private String member = "";
    private TargetChoice target = new TargetChoice(null, null, "", false);
    private IKey shown;
    private long checked;

    /**
     * @param chosen   gets the uid of the replay and the path in it, which are chosen together
     * @param relayout called when it takes another height
     */
    public UIPathTarget(BiConsumer<String, String> chosen, Runnable relayout)
    {
        this.relayout = relayout;
        this.replay = new UIReplayPicker((uid) -> this.choose(chosen, uid), relayout);
        this.replay.filter(PathChoice::hasPath);
        this.replay.tooltip(ConstraintLabels.pathTip("target"));
        this.path = new UIButton(IKey.EMPTY, (b) -> PathChoice.open(
            this.getContext(), this.getForm(), this.target.member(), this.film == null, (path) -> this.choosePath(chosen, path)
        ));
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

    /** The replay the constraint is in means a path of its own form. */
    private void choose(BiConsumer<String, String> chosen, String uid)
    {
        Replay self = this.getSelf();

        if (self != null && uid.equals(self.uid.get()))
        {
            chosen.accept("", TargetChoice.keep(this.owner, getFirstOwn(this.getOwnerRoot())));

            return;
        }

        Replay replay = ReplayChoice.find(this.film, uid);

        chosen.accept(uid, PathChoice.getFirst(replay == null ? null : replay.form.get()));
    }

    /** Outside a film it is always one of the same form. */
    private void choosePath(BiConsumer<String, String> chosen, String path)
    {
        boolean own = this.film == null || this.uid.isEmpty();

        chosen.accept(own ? "" : this.uid, own && !path.isEmpty() ? TargetChoice.keep(this.owner, path) : path);
    }

    private static String getFirstOwn(Form root)
    {
        return PathForm.findAll(root).stream().filter((path) -> !path.isEmpty()).findFirst().orElse("");
    }

    /** The replay the constraint is in, or {@code null} outside a film. */
    private Replay getSelf()
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

        return panel == null ? null : panel.replayEditor.getReplay();
    }

    private Form getOwnerRoot()
    {
        return ConstraintMember.getRoot(this.owner);
    }

    /** The form the paths are of: the one that is chosen, or outside a film the one that is edited. */
    private Form getForm()
    {
        return this.film == null ? this.getOwnerRoot() : this.target.form();
    }

    public PathForm getPath()
    {
        return PathForm.find(this.target.form(), this.target.member());
    }

    /** @param owner the form whose stack the constraint is in */
    public void set(ConstraintModifier constraint, Form owner, String uid, String member)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

        this.film = panel == null ? null : panel.getData();

        /* The panel is filled again while the film plays: only another target has to be looked at right away */
        if (constraint != this.constraint || !uid.equals(this.uid) || !member.equals(this.member))
        {
            this.checked = 0L;
        }

        this.constraint = constraint;
        this.owner = owner;
        this.uid = uid;
        this.member = member;
        this.target = TargetChoice.of(this.film, owner, uid, member);

        Replay self = panel == null ? null : panel.replayEditor.getReplay();
        boolean ownPath = PathChoice.hasOwnPath(this.getOwnerRoot());

        this.replay.set(this.film, this.target.own() && self != null ? self.ensureUid() : uid, ownPath ? null : self);

        List<String> paths = PathForm.findAll(this.getForm());

        this.path.label = this.film == null && !this.target.own() ? UIKeys.GENERAL_NONE : PathChoice.getLabel(this.getForm(), this.target.member());
        this.mount(this.film != null, this.film == null ? ownPath || this.target.own() : this.target.own() || paths.size() > 1 || paths.size() == 1 && !paths.contains(member), this.shown);
    }

    /** Puts in the rows there are. The other replays are of a film, so outside one there are only the paths of the form. */
    private void mount(boolean film, boolean several, IKey note)
    {
        IKey text = film || several ? note : ConstraintLabels.common(this.uid.isEmpty() ? "no_own_path" : "only_film");
        List<UIElement> rows = new ArrayList<>();

        if (film)
        {
            rows.add(this.replay);
        }

        if (several)
        {
            rows.add(this.path);
        }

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

    private IKey findProblem(UIFilmPanel panel)
    {
        if (this.uid.isEmpty() && this.member.isEmpty())
        {
            return ConstraintLabels.common("problem.empty");
        }

        if (panel == null && !this.uid.isEmpty())
        {
            return ConstraintLabels.common("only_film");
        }

        return panel == null ? ConstraintProblem.find(this.getOwnerRoot(), this.constraint) : ConstraintProblem.find(panel, this.constraint, this.target);
    }

    @Override
    public void render(UIContext context)
    {
        UIFilmPanel panel = this.constraint == null ? null : ReplayChoice.panelOf(context);

        /* It may have been filled before it was in the tree, where the film is found from */
        if (this.constraint != null && (panel == null ? null : panel.getData()) != this.film)
        {
            this.set(this.constraint, this.owner, this.uid, this.member);
        }

        long now = System.nanoTime();

        if (this.constraint != null && now - this.checked > CHECK_NANOS)
        {
            IKey problem = this.findProblem(panel);

            this.checked = now;

            if (!Objects.equals(problem == null ? null : problem.get(), this.shown == null ? null : this.shown.get()))
            {
                this.mount(panel != null, this.path.getParent() == this, problem);
            }
        }

        super.render(context);
    }
}
