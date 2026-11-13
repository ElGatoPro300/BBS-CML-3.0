package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.gui.PovGuiMetadata;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.film.pov.gui.PovGuiScope;
import mchorse.bbs_mod.film.pov.gui.PovGuiScreens;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.client.PovScreenHandlerAccessor;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.ScreenHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Camera-context-owned GUI runtime. Reuse an isolated native view until its source structure/metadata changes. */
public final class PovGuiRenderer
{
    private PovGuiClip source;
    private ClientWorld world;
    private PovGuiPlayer player;
    private HandledScreen<?> screen;
    private String type;
    private String metadata;
    private PovText heading;
    private NbtCompound details;

    public PovGuiPlayer getPlayer()
    {
        return this.player;
    }

    public void draw(DrawContext context, PovGuiClip clip, float tick)
    {
        this.draw(context, clip, tick, null, tick);
    }

    public void draw(DrawContext context, PovGuiClip clip, float tick, Form form, float actorTick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null)
        {
            return;
        }
        String metadata = clip.metadata.interpolate(tick, "");
        PovText heading = clip.heading.interpolate(tick, PovText.empty());
        boolean rebuild = this.source != clip || this.world != client.world || this.screen == null
            || !Objects.equals(this.type, clip.type.get()) || !Objects.equals(this.metadata, metadata) || !Objects.equals(this.heading, heading)
            || this.screen.width != clip.canvasWidth.get() || this.screen.height != clip.canvasHeight.get();
        if (rebuild)
        {
            this.source = clip;
            this.world = client.world;
            this.type = clip.type.get();
            this.metadata = metadata;
            this.details = PovGuiMetadata.decode(metadata);
            this.heading = heading;
            this.screen = null;
            this.player = new PovGuiPlayer(client);
        }
        this.player.experienceLevel = clip.level.interpolate(tick, 0);
        this.player.age = (int) Math.floor(actorTick);
        this.player.setClientPermissionLevel(clip.operator.interpolate(tick, false) ? 2 : 0);
        Morph morph = Morph.getMorph(this.player);
        if (morph != null)
        {
            morph.setFormForRendering(form);
        }
        boolean creative = clip.type.get().equals("minecraft:creative_inventory") || clip.creative.interpolate(tick, false);
        try (PovGuiScope scope = new PovGuiScope(this.player, creative))
        {
            if (rebuild)
            {
                PovGuiMetadata.prepare(this.player, this.details);
                HandledScreen<?> screen = PovGuiScreens.create(clip, this.player, tick);
                if (screen == null)
                {
                    return;
                }
                screen.init(client, clip.canvasWidth.get(), clip.canvasHeight.get());
                PovGuiMetadata.apply(screen, this.details);
                this.screen = screen;
            }
            PovGuiMetadata.selectTab(this.details);
            PovGuiMetadata.applyEffects(this.player, clip.effects.interpolate(tick, ""));
            ScreenHandler handler = this.screen.getScreenHandler();
            List<ItemStack> stacks = new ArrayList<>();
            for (int i = 0; i < handler.slots.size(); i++)
            {
                stacks.add(i < clip.slots.getList().size() ? HotbarClientItems.decode(clip.slot(i).item.interpolate(tick, "")) : ItemStack.EMPTY);
            }
            handler.updateSlotStacks(0, stacks, HotbarClientItems.decode(clip.carried.interpolate(tick, "")));
            int properties = ((PovScreenHandlerAccessor) handler).bbs$getPovProperties().size();
            for (int i = 0; i < Math.min(properties, clip.properties.getList().size()); i++)
            {
                handler.setProperty(i, clip.property(i).value.interpolate(tick, 0));
            }
            PovGuiMetadata.applyFields(this.screen, this.details);
            PovGuiMetadata.applyAnimation(this.screen, clip.animation.interpolate(tick, ""));
            boolean pointer = clip.cursorVisible.interpolate(tick, false);
            int mouseX = pointer ? (int) (clip.cursorX.interpolate(tick, 0.5D) * clip.canvasWidth.get()) : -100;
            int mouseY = pointer ? (int) (clip.cursorY.interpolate(tick, 0.5D) * clip.canvasHeight.get()) : -100;
            this.screen.renderWithTooltip(context, mouseX, mouseY, tick - (float) Math.floor(tick));
            if (pointer)
            {
                PovInventoryRenderer.drawPointer(context, mouseX, mouseY);
            }
            context.draw();
        }
    }
}
