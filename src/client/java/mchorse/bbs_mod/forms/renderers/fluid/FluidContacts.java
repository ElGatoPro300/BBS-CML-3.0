package mchorse.bbs_mod.forms.renderers.fluid;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.FluidForm;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidImpact;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidParameters;
import mchorse.bbs_mod.forms.forms.utils.fluid.FluidRipple;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.Pair;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Root-path interaction: bounded sampling independent of model polygon or bone count. */
public final class FluidContacts
{
    private FluidContacts()
    {}

    public static BaseFilmController owner(IEntity entity)
    {
        if (entity == null)
        {
            return null;
        }

        UIDashboard dashboard = UIScreen.getCurrentMenu() instanceof UIDashboard current
            ? current : BBSModClient.getDashboardIfCreated();

        if (dashboard != null && dashboard.getPanels().panel instanceof UIFilmPanel panel)
        {
            BaseFilmController controller = panel.getController().editorController;

            if (controller != null && controller.getEntities().containsValue(entity))
            {
                return controller;
            }
        }

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            if (controller.getEntities().containsValue(entity))
            {
                return controller;
            }
        }

        return null;
    }

    public static Matrix4f surfaceMatrix(IEntity entity, BaseFilmController owner, Matrix4f local)
    {
        Matrix4f matrix = BaseFilmController.getMatrixForRenderWithRotation(entity, 0D, 0D, 0D, 1F);

        if (owner != null)
        {
            FluidForm form = entity.getForm() instanceof FluidForm fluid ? fluid : null;

            if (form != null)
            {
                Pair<Matrix4f, Float> anchored = BaseFilmController.getTotalMatrix(
                    owner.getEntities(),
                    form.anchor.get(),
                    matrix,
                    0D,
                    0D,
                    0D,
                    1F,
                    0
                );

                if (anchored != null && anchored.a != null)
                {
                    matrix = anchored.a;
                }
            }
        }

        return new Matrix4f(matrix).mul(local);
    }

    public static List<FluidRipple> film(
        FluidForm form,
        IEntity self,
        BaseFilmController owner,
        Matrix4f surface,
        float tick
    )
    {
        List<FluidRipple> contacts = new ArrayList<>();

        if (!form.interactions.get() || form.parameters().mode() == 2 || Math.abs(surface.determinant()) < 0.000001F)
        {
            return contacts;
        }

        Matrix4f inverse = new Matrix4f(surface).invert();
        Vector3f point = new Vector3f();
        Vector3f delta = new Vector3f();
        FluidParameters p = form.parameters();
        int actorBudget = 0;
        List<Replay> replays = owner.film.replays.getList();
        FluidBoneContacts.Result bones = null;

        /* The realistic mode: the bones of the actors make the ripples, and the actors that have bones skip their box below */
        if (BBSSettings.fluidRealisticModelInteraction.get())
        {
            bones = FluidBoneContacts.collect(form, self, owner, surface, tick);
            contacts.addAll(bones.ripples());
        }
        else
        {
            FluidBoneContacts.forget(self);
        }

        for (int i = 0; i < replays.size() && actorBudget < 16; i++)
        {
            Replay replay = replays.get(i);

            if (owner.getEntities().get(i) == self || !replay.enabled.get()
                || bones != null && bones.actors().contains(owner.getEntities().get(i)))
            {
                continue;
            }

            actorBudget++;
            int end = (int) Math.floor(tick / 10F) * 10;

            for (int t = Math.max(0, end - 70); t <= end; t += 10)
            {
                int local = replay.getTick(t);
                float x = replay.keyframes.x.interpolate(local).floatValue();
                float y = replay.keyframes.y.interpolate(local).floatValue();
                float z = replay.keyframes.z.interpolate(local).floatValue();
                float dx = x - replay.keyframes.x.interpolate(replay.getTick(Math.max(0, t - 10))).floatValue();
                float dy = y - replay.keyframes.y.interpolate(replay.getTick(Math.max(0, t - 10))).floatValue();
                float dz = z - replay.keyframes.z.interpolate(replay.getTick(Math.max(0, t - 10))).floatValue();
                IEntity actor = owner.getEntities().get(i);
                float halfHeight = actor == null || actor.getForm() == null ? 0.9F
                    : FluidParameters.finite(actor.getForm().hitboxHeight.get(), 1.8F, 0.1F, 8F) * 0.5F;
                float halfWidth = actor == null || actor.getForm() == null ? 0.3F
                    : FluidParameters.finite(actor.getForm().hitboxWidth.get(), 0.6F, 0.1F, 8F) * 0.5F;

                inverse.transformPosition(
                    x + (float) replay.relativeOffset.get().x,
                    y + (float) replay.relativeOffset.get().y + halfHeight,
                    z + (float) replay.relativeOffset.get().z,
                    point
                );
                inverse.transformDirection(dx, dy, dz, delta);

                float extentX = halfWidth * (Math.abs(inverse.m00()) + Math.abs(inverse.m20())) + halfHeight * Math.abs(inverse.m10());
                float extentY = halfWidth * (Math.abs(inverse.m01()) + Math.abs(inverse.m21())) + halfHeight * Math.abs(inverse.m11());
                float extentZ = halfWidth * (Math.abs(inverse.m02()) + Math.abs(inverse.m22())) + halfHeight * Math.abs(inverse.m12());
                FluidImpact impact = FluidImpact.intersect(
                    point.x - delta.x,
                    point.y - delta.y,
                    point.z - delta.z,
                    point.x,
                    point.y,
                    point.z,
                    extentX,
                    extentY,
                    extentZ,
                    0F,
                    p,
                    form.sensitivity.get()
                );

                if (impact != null && contacts.size() < 128)
                {
                    contacts.add(new FluidRipple(impact.x(), impact.z(), t, impact.radius(), impact.strength()));
                }
            }
        }

        return contacts;
    }
}
