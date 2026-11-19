package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.gui.PovGuiBookAdapter;
import mchorse.bbs_mod.film.pov.gui.PovGuiMetadata;
import mchorse.bbs_mod.film.pov.gui.PovGuiModeScreen;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.film.pov.gui.PovGuiScope;
import mchorse.bbs_mod.film.pov.gui.PovGuiScreens;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiBooks;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mixin.client.PovScreenHandlerAccessor;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.ScreenHandlerProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.screen.Property;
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
    private Screen screen;
    private String type;
    private String metadata;
    private PovText heading;
    private NbtCompound details;
    private PovGuiBooks.State book;
    private List<String> encodedItems;
    private String encodedCarried;
    private List<ItemStack> items;
    private ItemStack carried;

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
        this.draw(context, clip, tick, form, actorTick, null, actorTick);
    }

    public void draw(DrawContext context, PovGuiClip clip, float tick, Form form, float actorTick, PovHudTracks style, float styleTick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null)
        {
            return;
        }
        String metadata = clip.metadata.interpolate(tick, "");
        PovText heading = clip.heading.interpolate(tick, PovText.empty());
        PovGuiBooks.State book = clip.book.state(tick);
        boolean worldChanged = this.world != client.world;
        boolean rebuild = this.source != clip || worldChanged || this.screen == null || !Objects.equals(this.book, book)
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
            this.book = book;
            this.screen = null;
            this.player = new PovGuiPlayer(client);
        }
        this.player.experienceLevel = clip.level.interpolate(tick, 0);
        this.player.age = (int) Math.floor(actorTick);
        /* Client permission level is read from player abilities in 1.21.11. */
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
                if (!clip.type.get().equals("minecraft:book") && !clip.type.get().equals("minecraft:book_edit"))
                {
                    PovGuiMetadata.prepare(this.player, this.details);
                }
                Screen screen = PovGuiScreens.create(clip, this.player, tick);
                if (screen == null)
                {
                    return;
                }
                screen.init(clip.canvasWidth.get(), clip.canvasHeight.get());
                PovGuiMetadata.apply(screen, this.details);
                this.screen = screen;
            }
            PovGuiMetadata.selectTab(this.details);
            PovGuiMetadata.applyEffects(this.player, clip.effects.interpolate(tick, ""));
            boolean inventory = this.updateInventory(clip, tick, rebuild, worldChanged, creative);
            if (rebuild || inventory)
            {
                PovGuiBookAdapter.apply(this.screen, book);
            }
            PovGuiMetadata.applyFields(this.screen, this.details);
            PovGuiMetadata.applyAnimation(this.screen, clip.animation.interpolate(tick, ""));
            if (this.screen instanceof PovGuiModeScreen mode)
            {
                mode.setSelected(PovTrackSampling.held(clip.mode, tick, 0));
            }
            boolean pointer = clip.cursorVisible.interpolate(tick, false);
            int mouseX = pointer ? (int) (clip.cursorX.interpolate(tick, 0.5D) * clip.canvasWidth.get()) : -100;
            int mouseY = pointer ? (int) (clip.cursorY.interpolate(tick, 0.5D) * clip.canvasHeight.get()) : -100;
            this.screen.renderWithTooltip(context, mouseX, mouseY, tick - (float) Math.floor(tick));
            if (pointer)
            {
                PovPointerRenderer.draw(context, style, styleTick, mouseX, mouseY);
            }
            /* Flushed by GuiRenderState in 1.21.11. */
        }
    }

    private boolean updateInventory(PovGuiClip clip, float tick, boolean rebuild, boolean worldChanged, boolean creative)
    {
        if (!(this.screen instanceof ScreenHandlerProvider<?> provider))
        {
            return false;
        }
        ScreenHandler handler = provider.getScreenHandler();
        List<String> encoded = new ArrayList<>();
        for (int i = 0; i < handler.slots.size(); i++)
        {
            encoded.add(i < clip.slots.getList().size() ? clip.slot(i).item.interpolate(tick, "") : "");
        }
        String carried = clip.carried.interpolate(tick, "");
        boolean changed = worldChanged || !encoded.equals(this.encodedItems) || !carried.equals(this.encodedCarried);
        if (changed)
        {
            this.encodedItems = encoded;
            this.encodedCarried = carried;
            this.items = new ArrayList<>();
            for (String item : encoded)
            {
                this.items.add(HotbarClientItems.decode(item));
            }
            this.carried = HotbarClientItems.decode(carried);
        }
        boolean applied = rebuild || changed || creative;
        if (applied)
        {
            List<ItemStack> stacks = new ArrayList<>();
            for (ItemStack item : this.items)
            {
                stacks.add(item.copy());
            }
            handler.updateSlotStacks(0, stacks, this.carried.copy());
        }
        List<Property> properties = ((PovScreenHandlerAccessor) handler).bbs$getPovProperties();
        for (int i = 0; i < Math.min(properties.size(), clip.properties.getList().size()); i++)
        {
            int value = clip.property(i).value.interpolate(tick, 0);
            if (properties.get(i).get() != value)
            {
                handler.setProperty(i, value);
            }
        }
        return applied;
    }
}
