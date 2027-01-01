package mchorse.bbs_mod.modifiers.types.constraint;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.constraint.ConstraintMember;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.types.color.ReplayChoice;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayPicker;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Chooses the target of a constraint: the replay, which part of it, and why the constraint does nothing when it cannot be followed. The replay the
 * constraint is in means its own form, and outside a film there is nothing else.
 */
public abstract class UIConstraintTarget extends UIElement
{
    /** Whether it can be followed asks for the matrices of other actors, so it is looked at a few times in a second. */
    private static final long CHECK_NANOS = 250_000_000L;

    protected final UIReplayPicker replay;

    private final BiConsumer<String, String> chosen;
    private final UIText problem = new UIText();
    private final Runnable relayout;

    private ConstraintModifier constraint;
    private Film film;
    private Form owner;
    private String uid = "";
    private String member = "";
    private TargetChoice target = new TargetChoice(null, null, "", false);
    /** The own form was chosen, and not which part of it yet. */
    private boolean own;
    private IKey shown;
    private long checked;

    /**
     * @param chosen   gets the uid of the replay and the part of it, which are chosen together
     * @param relayout called when it takes another height
     */
    protected UIConstraintTarget(BiConsumer<String, String> chosen, Runnable relayout)
    {
        this.chosen = chosen;
        this.relayout = relayout;
        this.replay = new UIReplayPicker(this::chooseReplay, relayout);
        this.problem.color(Colors.ORANGE, true);

        this.column(4).vertical().stretch();
    }

    public UIReplayPicker getReplayPicker()
    {
        return this.replay;
    }

    /** What the part of the replay is chosen with. */
    public abstract UIElement getMemberElement();

    /** Whether a form has parts that others of its parts can have as a target. */
    protected abstract boolean hasOwn(Form root);

    /** The part that is chosen with a form, empty for the form itself or for none. */
    protected abstract String getFirst(Form root, boolean own);

    /**
     * Fills {@link #getMemberElement}.
     *
     * @param form   the one whose parts are seen, or {@code null}
     * @param target what is chosen
     * @return whether it has to be there
     */
    protected abstract boolean fillMember(Form form, TargetChoice target);

    private void chooseReplay(String uid)
    {
        Replay self = this.getSelf();

        this.own = self != null && !uid.isEmpty() && uid.equals(self.uid.get());

        if (this.own)
        {
            String first = this.getFirst(this.getOwnerRoot(), true);

            this.chosen.accept("", first.isEmpty() ? "" : TargetChoice.keep(this.owner, first));

            return;
        }

        Replay replay = ReplayChoice.find(this.film, uid);

        this.chosen.accept(uid, replay == null ? "" : this.getFirst(replay.form.get(), false));
    }

    /** Outside a film it is always one of the same form. */
    protected final void chooseMember(String member)
    {
        boolean own = this.film == null || this.uid.isEmpty();

        this.chosen.accept(own ? "" : this.uid, own && !member.isEmpty() ? TargetChoice.keep(this.owner, member) : member);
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

    /** The form the parts are of: the one that is chosen, or outside a film the one that is edited. */
    protected final Form getForm()
    {
        return this.film == null || this.own ? this.getOwnerRoot() : this.target.form();
    }

    protected final TargetChoice getTarget()
    {
        return this.target;
    }

    protected final boolean isInFilm()
    {
        return this.film != null;
    }

    /** @param owner the form whose stack the constraint is in */
    public final void set(ConstraintModifier constraint, Form owner, String uid, String member)
    {
        UIFilmPanel panel = ReplayChoice.panelOf(this.getContext());

        this.film = panel == null ? null : panel.getData();

        /* The panel is filled again while the film plays: only another target has to be looked at right away */
        if (constraint != this.constraint || !uid.equals(this.uid) || !member.equals(this.member))
        {
            this.checked = 0L;
        }

        this.own &= constraint == this.constraint && uid.isEmpty() && member.isEmpty();
        this.constraint = constraint;
        this.owner = owner;
        this.uid = uid;
        this.member = member;
        this.target = TargetChoice.of(this.film, owner, uid, member);

        Replay self = panel == null ? null : panel.replayEditor.getReplay();

        this.replay.set(this.film, (this.target.own() || this.own) && self != null ? self.ensureUid() : uid, this.hasOwn(this.getOwnerRoot()) ? null : self);
        this.mount(this.film != null, this.fillMember(this.getForm(), this.target), this.shown);
    }

    /** Puts in the rows there are. The other replays are of a film, so outside one there is only the form. */
    private void mount(boolean film, boolean parts, IKey note)
    {
        IKey text = film || parts ? note : ConstraintLabels.target(this.constraint, this.uid.isEmpty() ? "no_own" : "only_film");
        List<UIElement> rows = new ArrayList<>();

        if (film)
        {
            rows.add(this.replay);
        }

        if (parts)
        {
            rows.add(this.getMemberElement());
        }

        if (text != null)
        {
            rows.add(this.problem);
        }

        boolean same = this.getChildren().equals(rows) && (text == null || text.get().equals(this.problem.getText().get()));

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
        rows.forEach(this::add);
        this.relayout.run();
    }

    private IKey findProblem(UIFilmPanel panel)
    {
        if (this.uid.isEmpty() && this.member.isEmpty())
        {
            return ConstraintLabels.target(this.constraint, "empty");
        }

        if (panel == null && !this.uid.isEmpty())
        {
            return ConstraintLabels.target(this.constraint, "only_film");
        }

        return panel == null ? ConstraintProblem.find(this.getOwnerRoot(), this.constraint, this.target.own()) : ConstraintProblem.find(panel, this.constraint, this.target);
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
                this.mount(panel != null, this.getMemberElement().getParent() == this, problem);
            }
        }

        super.render(context);
    }
}
