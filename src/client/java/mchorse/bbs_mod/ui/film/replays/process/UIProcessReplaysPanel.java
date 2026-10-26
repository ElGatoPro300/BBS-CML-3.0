package mchorse.bbs_mod.ui.film.replays.process;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.ReplayBatchProcessor;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIPanelBase;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * Overlay for batch-processing selected replays (normal shapes + advanced expression).
 */
public class UIProcessReplaysPanel extends UIConfirmOverlayPanel
{
    private final ProcessReplaysHost host;

    private final UIStringList properties = new UIStringList(null)
    {
        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            int h = this.scroll.scrollItemSize;
            int color = UIReplaysEditor.getColor(element);
            Icon icon = UIReplaysEditor.getIcon(element);

            context.batcher.box(x, y, x + 2, y + h, Colors.A100 | color);
            context.batcher.gradientHBox(x + 2, y, x + 24, y + h, Colors.A25 | color, color);
            context.batcher.icon(icon, x + 2, y + h / 2F, 0F, 0.5F);
            context.batcher.textShadow(this.elementToString(context, i, element), x + 24, y + (h - context.batcher.getFont().getHeight()) / 2, hover ? Colors.HIGHLIGHT : Colors.WHITE);
        }
    };

    private final UIPanelBase<UIElement> modes = new UIPanelBase<>(Direction.TOP);
    private final UINormalProcessView normal;
    private final UIAdvancedProcessView advanced = new UIAdvancedProcessView();

    public UIProcessReplaysPanel(Replay first, ProcessReplaysHost host)
    {
        super(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_TITLE, IKey.EMPTY, null);

        this.resizable(480, 320);

        this.host = host;
        this.normal = new UINormalProcessView(host);

        ProcessReplaysState state = ProcessReplaysState.INSTANCE;

        this.message.setVisible(false);

        this.properties.scroll.scrollItemSize = 16;

        for (String id : collectProcessChannelIds(first))
        {
            this.properties.add(id);
        }

        this.properties.background().multi();
        this.properties.update();

        if (!state.properties.isEmpty())
        {
            this.properties.setCurrentScroll(state.properties.get(0));
        }

        for (String property : state.properties)
        {
            this.properties.addIndex(this.properties.getList().indexOf(property));
        }

        this.modes.registerPanel(this.normal, UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_MODE_NORMAL, Icons.SHAPES);
        this.modes.registerPanel(this.advanced, UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_MODE_ADVANCED, Icons.CODE);
        this.modes.setPanel(state.advanced ? this.advanced : this.normal);

        UIElement body = new UIElement();
        body.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -40);

        this.modes.relative(body).x(0).y(0).w(1F, -126).h(1F);

        this.properties.relative(body).x(1F, -120).y(20).w(120).h(1F, -20);

        this.confirm.w(1F, -10);
        this.content.add(body);
        body.add(this.modes, this.properties);
    }

    @Override
    public void confirm()
    {
        if (this.apply())
        {
            super.confirm();
        }
    }

    private boolean apply()
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            context = this.host.getContext();
        }

        if (context == null)
        {
            return false;
        }

        List<String> selectedProperties = new ArrayList<>(this.properties.getCurrent());

        List<ReplayBatchProcessor.VisibleReplay> visible = this.collectVisibleReplays();

        if (visible.isEmpty())
        {
            return false;
        }

        boolean isAdvanced = this.modes.view == this.advanced;
        ProcessReplaysState state = ProcessReplaysState.INSTANCE;

        state.advanced = isAdvanced;

        if (isAdvanced)
        {
            if (selectedProperties.isEmpty())
            {
                context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NO_CHANNELS);

                return false;
            }

            state.properties = new ArrayList<>(selectedProperties);

            if (!this.applyAdvanced(context, visible, selectedProperties))
            {
                return false;
            }
        }
        else
        {
            NormalOperation operation = this.normal.getSelectedOperation();

            if (operation == null)
            {
                operation = NormalOperation.RANDOM;
            }

            if (operation != NormalOperation.LOOK_AT && selectedProperties.isEmpty())
            {
                context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NO_CHANNELS);

                return false;
            }

            if (operation == NormalOperation.FIT_HEIGHT && !selectedProperties.contains("y"))
            {
                context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NEED_Y_CHANNEL);

                return false;
            }

            state.properties = new ArrayList<>(selectedProperties);

            if (!this.applyNormal(context, visible, selectedProperties))
            {
                return false;
            }
        }

        this.host.afterProcessApplied();

        return true;
    }

    private List<ReplayBatchProcessor.VisibleReplay> collectVisibleReplays()
    {
        List<Replay> selected = this.host.getSelectedReplaysInViewOrder();
        List<Replay> visible = new ArrayList<>();
        int min = Integer.MAX_VALUE;

        for (Replay replay : selected)
        {
            int visibleI = this.host.getVisibleReplayIndex(replay);

            if (visibleI < 0)
            {
                continue;
            }

            min = Math.min(min, visibleI);
            visible.add(replay);
        }

        if (min == Integer.MAX_VALUE || visible.isEmpty())
        {
            return new ArrayList<>();
        }

        List<ReplayBatchProcessor.VisibleReplay> out = new ArrayList<>();

        for (Replay replay : visible)
        {
            int visibleI = this.host.getVisibleReplayIndex(replay);
            out.add(new ReplayBatchProcessor.VisibleReplay(replay, visibleI, visibleI - min));
        }

        return out;
    }

    private boolean applyAdvanced(UIContext context, List<ReplayBatchProcessor.VisibleReplay> selected, List<String> selectedProperties)
    {
        String expressionText = this.advanced.expression.getText();
        ReplayBatchProcessor.Error error = ReplayBatchProcessor.applyAdvanced(selected, selectedProperties, expressionText);

        if (error == ReplayBatchProcessor.Error.INVALID_EXPRESSION)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_INVALID_EXPRESSION);
            return false;
        }

        return error == null;
    }

    private boolean applyNormal(UIContext context, List<ReplayBatchProcessor.VisibleReplay> selected, List<String> selectedProperties)
    {
        NormalOperation operation = this.normal.getSelectedOperation();
        ProcessReplaysState state = ProcessReplaysState.INSTANCE;

        if (operation == null)
        {
            operation = NormalOperation.RANDOM;
        }

        state.operation = operation;

        if (operation == NormalOperation.RANDOM)
        {
            state.randomMin = this.normal.randomMin.getValue();
            state.randomMax = this.normal.randomMax.getValue();
        }
        else if (operation == NormalOperation.LINE)
        {
            state.lineOffset = this.normal.lineOffset.getValue();
        }
        else if (operation == NormalOperation.SQUARE || operation == NormalOperation.SQUARE_OUTLINE || operation == NormalOperation.CUBE || operation == NormalOperation.CIRCLE || operation == NormalOperation.CIRCLE_OUTLINE || operation == NormalOperation.SPHERE)
        {
            state.size = this.normal.size.getValue();
        }
        else if (operation == NormalOperation.SHIFT)
        {
            state.shift = this.normal.shift.getValue();
        }

        ReplayBatchProcessor.NormalParams params = new ReplayBatchProcessor.NormalParams();
        params.randomMin = state.randomMin;
        params.randomMax = state.randomMax;
        params.lineOffset = state.lineOffset;
        params.size = state.size;
        params.shift = state.shift;
        params.fill = state.fill;
        params.lookAtTarget = this.resolveLookAtTargetReplay();
        params.groundProvider = operation == NormalOperation.FIT_HEIGHT ? this.createGroundProvider() : null;

        ReplayBatchProcessor.Error error = ReplayBatchProcessor.applyNormal(selected, selectedProperties, operation.op, params);

        if (error == ReplayBatchProcessor.Error.NEED_TWO_CHANNELS)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NEED_TWO_CHANNELS);
            return false;
        }
        else if (error == ReplayBatchProcessor.Error.NEED_THREE_CHANNELS)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NEED_THREE_CHANNELS);
            return false;
        }
        else if (error == ReplayBatchProcessor.Error.NEED_Y_CHANNEL)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NEED_Y_CHANNEL);
            return false;
        }
        else if (error == ReplayBatchProcessor.Error.NEED_TARGET)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NO_TARGET);
            return false;
        }
        else if (error == ReplayBatchProcessor.Error.NO_WORLD)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NO_WORLD);
            return false;
        }
        else if (error == ReplayBatchProcessor.Error.NEED_POSITION_CHANNELS)
        {
            context.notifyError(UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS_ERROR_NEED_THREE_CHANNELS);
            return false;
        }

        return error == null;
    }

    private ReplayBatchProcessor.GroundProvider createGroundProvider()
    {
        Minecraft mc = Minecraft.getInstance();
        Level world = mc.level;

        if (world == null)
        {
            return null;
        }

        HashMap<Long, Double> cache = new HashMap<>();

        return (x, z) ->
        {
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            long key = (((long) bx) << 32) ^ (bz & 0xffffffffL);

            Double cached = cache.get(key);

            if (cached != null)
            {
                return cached;
            }

            double top = world.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) + 5;
            Vec3 pos = new Vec3(x, top, z);
            BlockHitResult result = RayTracing.rayTrace(world, pos, new Vec3(0D, -1D, 0D), top - world.getMinY() + 5D);

            double y = Double.NaN;

            if (result != null && result.getType() != HitResult.Type.MISS)
            {
                y = result.getLocation().y;
            }

            cache.put(key, y);

            return y;
        };
    }

    private Replay resolveLookAtTargetReplay()
    {
        if (ProcessReplaysState.INSTANCE.operation != NormalOperation.LOOK_AT)
        {
            return null;
        }

        Film film = this.host.getFilm();

        if (film == null)
        {
            return null;
        }

        List<Replay> replays = film.replays.getList();
        int index = ProcessReplaysState.INSTANCE.lookAtTarget;

        if (index < 0 || index >= replays.size())
        {
            return null;
        }

        return replays.get(index);
    }

    private static List<String> collectProcessChannelIds(Replay replay)
    {
        ArrayList<String> out = new ArrayList<>();
        HashSet<String> added = new HashSet<>();

        for (String id : ReplayKeyframes.CURATED_CHANNELS)
        {
            BaseValue baseValue = replay.keyframes.get(id);

            if (baseValue instanceof KeyframeChannel<?> channel && KeyframeFactories.isNumeric(channel.getFactory()))
            {
                out.add(id);
                added.add(id);
            }
        }

        for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
        {
            if (!KeyframeFactories.isNumeric(channel.getFactory()) || added.contains(channel.getId()))
            {
                continue;
            }

            out.add(channel.getId());
        }

        return out;
    }
}
