package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.ActionClip;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.utils.UICameraUtils;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public abstract class UIActionClip <T extends ActionClip> extends UIClip<T>
{
    public UITrackpad frequency;
    private UIToggle capturedSpawns;
    protected UIToggle capturedSounds;
    private UIElement consumed;
    public UISection frequencySection;

    public UIActionClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    protected boolean hasExecutionSettings()
    {
        return true;
    }

    /**
     * Whether the clip hurts somebody. Those show the toggle of its sounds next to the damage, as
     * a mute of the sound of the hurt, instead of among the settings of the use.
     */
    protected boolean hurts()
    {
        return false;
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.capturedSpawns = new UIToggle(UIKeys.ACTIONS_CAPTURED_SPAWNS, value -> this.editor.editMultiple(this.clip.capturedSpawns, field -> field.set(value.getValue())));
        this.capturedSounds = new UIToggle(this.hurts() ? UIKeys.ACTIONS_MUTE_DAMAGE_SOUND : UIKeys.ACTIONS_CAPTURED_SOUNDS, value -> this.editor.editMultiple(this.clip.capturedSounds, field -> field.set(value.getValue())));
        this.capturedSpawns.tooltip(UIKeys.ACTIONS_CAPTURED_SPAWNS_TOOLTIP);
        /* The clips that hurt set their own */
        this.capturedSounds.tooltip(UIKeys.ACTIONS_CAPTURED_SOUNDS_TOOLTIP);
        this.consumed = new UIElement();
        this.consumed.column(5).vertical().stretch().height(20);
        this.frequency = new UITrackpad((v) -> this.editor.editMultiple(this.clip.frequency, (frequency) -> frequency.set(v.intValue())));
        this.frequency.limit(0).integer();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        if (!this.hasExecutionSettings())
        {
            return;
        }

        this.frequencySection = new UISection(UIKeys.ACTIONS_FREQUENCY, this.frequency);
        this.panels.add(this.frequencySection);
        UIButton add = new UIButton(UIKeys.GENERAL_ADD, button ->
        {
            this.editor.editMultiple(this.clip.consumedItems, field ->
            {
                List<ItemStack> stacks = new ArrayList<>(field.getStacks());
                stacks.add(ItemStack.EMPTY);
                field.setStacks(stacks);
            });
            this.fillConsumed();
        });
        this.panels.add(new UISection(UIKeys.ACTIONS_ITEM_CONSUMED, this.consumed, add),
            this.hurts()
                ? new UISection(UIKeys.ACTIONS_USE_PHASE, this.capturedSpawns)
                : new UISection(UIKeys.ACTIONS_USE_PHASE, this.capturedSpawns, this.capturedSounds));
    }

    @Override
    protected void addEnvelopes()
    {}

    @Override
    public void fillData()
    {
        super.fillData();

        this.capturedSpawns.setValue(this.clip.capturedSpawns.get());
        this.capturedSounds.setValue(this.clip.capturedSounds.get());
        this.fillConsumed();
        this.frequency.setValue(this.clip.frequency.get());
    }

    private void fillConsumed()
    {
        this.consumed.removeAll();
        List<ItemStack> stacks = this.clip.consumedItems.getStacks();

        for (int i = 0; i < stacks.size(); i++)
        {
            int index = i;
            UIItemStack stack = new UIItemStack(value -> this.editor.editMultiple(this.clip.consumedItems, field ->
            {
                List<ItemStack> edited = new ArrayList<>(field.getStacks());

                if (index < edited.size())
                {
                    edited.set(index, value);
                    field.setStacks(edited);
                }
            }));
            stack.setStack(stacks.get(i));
            UIIcon remove = new UIIcon(Icons.REMOVE, button ->
            {
                this.editor.editMultiple(this.clip.consumedItems, field ->
                {
                    List<ItemStack> edited = new ArrayList<>(field.getStacks());

                    if (index < edited.size())
                    {
                        edited.remove(index);
                        field.setStacks(edited);
                    }
                });
                this.fillConsumed();
            });
            this.consumed.add(UI.row(stack, remove));
        }
    }

    protected void addBlockPositionContext(UITrackpad x, UITrackpad y, UITrackpad z, IntSupplier getX, IntSupplier getY, IntSupplier getZ, IntConsumer setX, IntConsumer setY, IntConsumer setZ)
    {
        x.context((menu) -> this.populateBlockPositionContext(menu, getX, getY, getZ, setX, setY, setZ));
        y.context((menu) -> this.populateBlockPositionContext(menu, getX, getY, getZ, setX, setY, setZ));
        z.context((menu) -> this.populateBlockPositionContext(menu, getX, getY, getZ, setX, setY, setZ));
    }

    private void populateBlockPositionContext(ContextMenuManager menu, IntSupplier getX, IntSupplier getY, IntSupplier getZ, IntConsumer setX, IntConsumer setY, IntConsumer setZ)
    {
        menu.action(Icons.COPY, UIKeys.CAMERA_PANELS_CONTEXT_COPY_POINT, Colors.POSITIVE, () ->
        {
            Map<String, Double> map = new LinkedHashMap<>();

            map.put("X", (double) getX.getAsInt());
            map.put("Y", (double) getY.getAsInt());
            map.put("Z", (double) getZ.getAsInt());

            Window.setClipboard(UICameraUtils.mapToString(map));
        });

        menu.action(Icons.PASTE, UIKeys.CAMERA_PANELS_CONTEXT_PASTE_POINT, () ->
        {
            Map<String, Double> map = UICameraUtils.stringToMap(Window.getClipboard());

            if (map.containsKey("x") && map.containsKey("y") && map.containsKey("z"))
            {
                setX.accept(map.get("x").intValue());
                setY.accept(map.get("y").intValue());
                setZ.accept(map.get("z").intValue());
                this.editor.fillData();
            }
        });

        menu.action(Icons.BLOCK, UIKeys.ACTIONS_BLOCK_POSITION_FROM_LOOK, () ->
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            HitResult result = mc == null ? null : mc.crosshairTarget;

            if (result instanceof BlockHitResult bhr && result.getType() == HitResult.Type.BLOCK)
            {
                BlockPos pos = bhr.getBlockPos();

                setX.accept(pos.getX());
                setY.accept(pos.getY());
                setZ.accept(pos.getZ());
                this.editor.fillData();
            }
        });
    }
}
