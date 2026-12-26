package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.modules.UILensModule;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import org.joml.Vector3f;

public class UIKeyframeClip extends UIClip<KeyframeClip>
{
    private static final float DEFAULT_FOV = 70F;

    public UIButton edit;
    public UIKeyframeEditor keyframes;
    public UIToggle additive;
    public UISection keyframeSection;

    public UIKeyframeClip(KeyframeClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void addEnvelopes()
    {
        super.addEnvelopes();

        this.additive = new UIToggle(UIKeys.CAMERA_PANELS_ADDITIVE, (b) ->
        {
            this.clip.additive.set(b.getValue());
        });

        if (this.envelopesSection != null)
        {
            this.envelopesSection.fields.add(this.additive);
        }
        else
        {
            this.panels.add(this.additive);
        }
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.keyframes = UIClip.inspect(new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer)), this.editor);
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("keyframe_keyframes");

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.keyframeSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.edit, new UILensModule(this::getFov, this::setFov));
        this.panels.add(this.keyframeSection);
    }

    private float getFov()
    {
        return this.clip.fov.isEmpty() ? DEFAULT_FOV : this.clip.fov.interpolate(this.editor.getCursor() - this.clip.tick.get()).floatValue();
    }

    /** Changes the lens at the cursor, as moving the camera does. */
    private void setFov(float fov)
    {
        this.insertKeyframe(this.editor.getCursor() - this.clip.tick.get(), this.clip.fov, fov);
    }

    @Override
    public void editClip(Position position)
    {
        Position newPos = position.copy();
        long tick = this.editor.getCursor() - this.clip.tick.get();

        if (!this.clip.distance.isEmpty())
        {
            double distance = this.clip.distance.interpolate(tick);

            if (distance != 0D)
            {
                Vector3f rotation = Matrices.rotation(
                    MathUtils.toRad(newPos.angle.pitch),
                    MathUtils.toRad(-newPos.angle.yaw - 180)
                );

                newPos.point.x -= rotation.x * distance;
                newPos.point.y -= rotation.y * distance;
                newPos.point.z -= rotation.z * distance;
            }
        }

        this.insertKeyframe(tick, this.clip.x, newPos.point.x);
        this.insertKeyframe(tick, this.clip.y, newPos.point.y);
        this.insertKeyframe(tick, this.clip.z, newPos.point.z);
        this.insertKeyframe(tick, this.clip.yaw, newPos.angle.yaw);
        this.insertKeyframe(tick, this.clip.pitch, newPos.angle.pitch);
        this.insertKeyframe(tick, this.clip.roll, newPos.angle.roll);
        this.insertKeyframe(tick, this.clip.fov, newPos.angle.fov);
    }

    private void insertKeyframe(long tick, KeyframeChannel<Double> channel, double x)
    {
        KeyframeSegment<Double> segment = channel.findSegment(tick);
        int insert = channel.insert(tick, x);

        if (segment != null)
        {
            channel.get(insert).copyOverExtra(segment.a);
        }
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.updateDuration(this.clip.duration.get());
        this.keyframes.setClip(this.clip);
        this.additive.setValue(this.clip.additive.get());
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getString("embed").equals("keyframe"))
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.keyframes.hasParent())
        {
            data.putString("embed", "keyframe");
        }
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
