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
import mchorse.bbs_mod.mixin.client.ScreenMouseAccessor;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Camera-context-owned GUI runtime. Reuse an isolated native view until its source structure/metadata changes. */
public final class PovGuiRenderer
{
    private PovGuiClip source;
    private ClientLevel world;
    private PovGuiPlayer player;
    private Screen screen;
    private String type;
    private String metadata;
    private PovText heading;
    private CompoundTag details;
    private PovGuiBooks.State book;
    private List<String> encodedItems;
    private String encodedCarried;
    private List<ItemStack> items;
    private ItemStack carried;

    public PovGuiPlayer getPlayer()
    {
        return this.player;
    }

    public void draw(GuiGraphicsExtractor context, PovGuiClip clip, float tick)
    {
        this.draw(context, clip, tick, null, tick);
    }

    public void draw(GuiGraphicsExtractor context, PovGuiClip clip, float tick, Form form, float actorTick)
    {
        this.draw(context, clip, tick, form, actorTick, null, actorTick);
    }

    public void draw(GuiGraphicsExtractor context, PovGuiClip clip, float tick, Form form, float actorTick, PovHudTracks style, float styleTick)
    {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null)
        {
            return;
        }
        String metadata = clip.metadata.interpolate(tick, "");
        PovText heading = clip.heading.interpolate(tick, PovText.empty());
        PovGuiBooks.State book = clip.book.state(tick);
        boolean worldChanged = this.world != client.level;
        boolean rebuild = this.source != clip || worldChanged || this.screen == null || !Objects.equals(this.book, book)
            || !Objects.equals(this.type, clip.type.get()) || !Objects.equals(this.metadata, metadata) || !Objects.equals(this.heading, heading)
            || this.screen.width != clip.canvasWidth.get() || this.screen.height != clip.canvasHeight.get();
        if (rebuild)
        {
            this.source = clip;
            this.world = client.level;
            this.type = clip.type.get();
            this.metadata = metadata;
            this.details = PovGuiMetadata.decode(metadata);
            this.heading = heading;
            this.book = book;
            this.screen = null;
            this.player = new PovGuiPlayer(client);
        }
        this.player.experienceLevel = clip.level.interpolate(tick, 0);
        this.player.tickCount = (int) Math.floor(actorTick);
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
            int prevMouseX = context.mouseX();
            int prevMouseY = context.mouseY();
            ((ScreenMouseAccessor) context).bbs$setMouseX(mouseX);
            ((ScreenMouseAccessor) context).bbs$setMouseY(mouseY);
            try
            {
                this.screen.extractRenderStateWithTooltipAndSubtitles(context);
            }
            finally
            {
                ((ScreenMouseAccessor) context).bbs$setMouseX(prevMouseX);
                ((ScreenMouseAccessor) context).bbs$setMouseY(prevMouseY);
            }
            if (pointer)
            {
                PovPointerRenderer.draw(context, style, styleTick, mouseX, mouseY);
            }
            /* Flushed by GuiRenderState in 1.21.11. */
        }
    }

    private boolean updateInventory(PovGuiClip clip, float tick, boolean rebuild, boolean worldChanged, boolean creative)
    {
        if (!(this.screen instanceof MenuAccess<?> provider))
        {
            return false;
        }
        AbstractContainerMenu handler = provider.getMenu();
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
            handler.initializeContents(0, stacks, this.carried.copy());
        }
        List<DataSlot> properties = ((PovScreenHandlerAccessor) handler).bbs$getProperties();
        for (int i = 0; i < Math.min(properties.size(), clip.properties.getList().size()); i++)
        {
            int value = clip.property(i).value.interpolate(tick, 0);
            if (properties.get(i).get() != value)
            {
                handler.setData(i, value);
            }
        }
        return applied;
    }
}
