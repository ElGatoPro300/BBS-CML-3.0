package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;

import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.Map;

/** Supplies one evaluation's entity and bone matrices to the shared anchor resolver. */
public final class FilmAnchorResolver implements AnchorResolver.Source
{
    private final IntObjectMap<IEntity> entities;
    private final double cameraX;
    private final double cameraY;
    private final double cameraZ;
    private final float transition;
    private final Map<Integer, AnchorResolver.Node> nodes = new HashMap<>();
    private final Map<Integer, MatrixCache> attachments = new HashMap<>();

    public FilmAnchorResolver(IntObjectMap<IEntity> entities, double x, double y, double z, float transition)
    {
        this.entities = entities;
        this.cameraX = x;
        this.cameraY = y;
        this.cameraZ = z;
        this.transition = transition;
    }

    @Override
    public Matrix4f worldToRender(Matrix4f world)
    {
        return new Matrix4f().translation((float) -this.cameraX, (float) -this.cameraY, (float) -this.cameraZ).mul(world);
    }

    @Override
    public AnchorResolver.Node node(int replay)
    {
        IEntity entity = this.entities.get(replay);
        if (entity == null)
        {
            return null;
        }
        return this.nodes.computeIfAbsent(replay, key ->
        {
            Form form = entity.getForm();
            return new AnchorResolver.Node(BaseFilmController.getMatrixForRenderWithRotation(entity,
                this.cameraX, this.cameraY, this.cameraZ, this.transition), form == null ? new Anchor() : form.anchor.get());
        });
    }

    @Override
    public Matrix4f groupTransform(int replay)
    {
        return FilmEntities.groupTransform(this.entities, replay);
    }

    @Override
    public Matrix4f attachment(int replay, String path)
    {
        IEntity entity = this.entities.get(replay);
        Form form = entity == null ? null : entity.getForm();
        if (form == null)
        {
            return null;
        }
        return this.attachments.computeIfAbsent(replay, key ->
            FormUtilsClient.collectMatrices(form, entity, this.transition)).get(path).attachment();
    }
}
