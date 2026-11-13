import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.hud.HudSurfaceRenderer;
import mchorse.bbs_mod.client.hud.PovGuiRenderer;
import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.film.pov.gui.PovGuiScope;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.EntityRendererDispatcherInvoker;
import mchorse.bbs_mod.mixin.client.PovCreativeScreenAccessor;
import mchorse.bbs_mod.mixin.client.PovHandledScreensInvoker;
import mchorse.bbs_mod.mixin.client.PovInteractionModeAccessor;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.EnchantmentScreen;
import net.minecraft.client.gui.screen.ingame.FurnaceScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.FurnaceScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;
import net.minecraft.world.GameMode;

import org.joml.Quaternionf;

import org.lwjgl.opengl.GL11;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Companion keeps real-world GUI coverage outside the main camera/hand/HUD fixture. */
public final class PovWorldClientCheckGui
{
    private final Map<String, PovGuiClip> cases = new LinkedHashMap<>();
    private PovGuiClip integrated;
    private Replay target;
    private PovGuiClip avatar;

    private static HandledScreen<?> source(String type, PovGuiPlayer player)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (type.equals("inventory")) return new InventoryScreen(player);
        if (type.equals("creative_inventory")) return new CreativeInventoryScreen(player, client.world.getEnabledFeatures(), false);
        if (type.equals("generic_9x3")) return new GenericContainerScreen(GenericContainerScreenHandler.createGeneric9x3(0, player.getInventory()), player.getInventory(), Text.literal("Native chest fixture"));
        if (type.equals("furnace")) return new FurnaceScreen(new FurnaceScreenHandler(0, player.getInventory()), player.getInventory(), Text.literal("Native furnace fixture"));
        if (type.equals("anvil")) return new AnvilScreen(new AnvilScreenHandler(0, player.getInventory()), player.getInventory(), Text.literal("Native anvil fixture"));
        ScreenHandlerType handlerType = Registries.SCREEN_HANDLER.get(Identifier.ofVanilla(type));
        ScreenHandler handler = handlerType.create(0, player.getInventory());
        HandledScreens.Provider provider = PovHandledScreensInvoker.bbs$getPovProvider(handlerType);
        return (HandledScreen<?>) provider.create(handler, player.getInventory(), Text.literal(type));
    }

    private static void configure(HandledScreen<?> screen, PovGuiPlayer player, String type)
    {
        if (screen instanceof CreativeInventoryScreen creative)
        {
            PovCreativeScreenAccessor view = (PovCreativeScreenAccessor) creative;
            view.bbs$selectPovTab(Registries.ITEM_GROUP.get(Identifier.ofVanilla("search")));
            view.bbs$getPovSearch().setText("diamond");
            view.bbs$searchPovItems();
            view.bbs$getPovSearch().setCursor(3, false);
            view.bbs$getPovSearch().setSelectionEnd(6);
            view.bbs$getPovSearch().setFocused(true);
        }
        ScreenHandler handler = screen.getScreenHandler();
        if (handler instanceof MerchantScreenHandler merchant)
        {
            TradeOfferList offers = new TradeOfferList();
            offers.add(new TradeOffer(new TradedItem(Items.EMERALD, 2), new ItemStack(Items.DIAMOND), 10, 3, 0.05F));
            merchant.setOffers(offers);
            merchant.setLevelProgress(3);
            merchant.setExperienceFromServer(52);
            merchant.setLeveled(true);
        }
        if (type.equals("inventory"))
        {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 600, 1));
        }
        if (screen instanceof EnchantmentScreen book)
        {
            book.ticks = 42;
            book.nextPageAngle = 0.75F;
            book.pageAngle = 0.6F;
            book.nextPageTurningSpeed = 0.9F;
            book.pageTurningSpeed = 0.85F;
        }
        ItemStack item = new ItemStack(Items.DIAMOND, 7);
        item.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Saved GUI slot"));
        handler.getSlot(handler.slots.size() - 1).setStack(item);
        handler.setCursorStack(new ItemStack(Items.EMERALD, 3));
        if (handler instanceof FurnaceScreenHandler)
        {
            handler.setProperty(0, 200);
            handler.setProperty(1, 400);
            handler.setProperty(2, 50);
            handler.setProperty(3, 200);
        }
    }

    private static void verifyFailureRestoration()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        GameMode mode = ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode();
        Quaternionf rotation = new Quaternionf(client.getEntityRenderDispatcher().getRotation());
        boolean shadows = ((EntityRendererDispatcherInvoker) client.getEntityRenderDispatcher()).bbs$getRenderShadows();
        ItemStack item = PovCreativeScreenAccessor.bbs$getPovSharedInventory().getStack(0).copy();
        RuntimeException expected = new RuntimeException("fixture");
        try
        {
            try (PovGuiScope scope = new PovGuiScope(new PovGuiPlayer(client), true))
            {
                client.getEntityRenderDispatcher().setRotation(new Quaternionf().rotateY(1F));
                client.getEntityRenderDispatcher().setRenderShadows(!shadows);
                PovCreativeScreenAccessor.bbs$getPovSharedInventory().setStack(0, new ItemStack(Items.DIAMOND));
                throw expected;
            }
        }
        catch (RuntimeException error)
        {
            if (error != expected) throw error;
        }
        PovWorldClientCheck.require(client.player == player && ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode() == mode
            && client.getEntityRenderDispatcher().getRotation().equals(rotation)
            && ((EntityRendererDispatcherInvoker) client.getEntityRenderDispatcher()).bbs$getRenderShadows() == shadows
            && ItemStack.areEqual(item, PovCreativeScreenAccessor.bbs$getPovSharedInventory().getStack(0)),
            "GUI failure scope must restore player, mode, preview orientation/shadows and shared creative items");
    }

    public void prepare(Replay target)
    {
        verifyFailureRestoration();
        this.target = target;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity previousPlayer = client.player;
        Screen previousScreen = client.currentScreen;
        GameMode previousMode = ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode();
        ItemGroup previousTab = PovCreativeScreenAccessor.bbs$getPovTab();
        for (String type : List.of("inventory", "creative_inventory", "generic_9x3", "furnace", "anvil", "crafting", "merchant",
            "generic_9x6", "generic_3x3", "crafter_3x3", "beacon", "blast_furnace", "brewing_stand", "enchantment", "grindstone",
            "hopper", "loom", "shulker_box", "smithing", "smoker", "cartography_table", "stonecutter"))
        {
            PovGuiPlayer player = new PovGuiPlayer(client);
            try (PovGuiScope scope = new PovGuiScope(player, type.equals("creative_inventory")))
            {
                player.experienceLevel = 27;
                HandledScreen<?> screen = source(type, player);
                player.currentScreenHandler = screen.getScreenHandler();
                screen.init(client, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
                configure(screen, player, type);
                ScreenHandler handler = screen.getScreenHandler();
                client.currentScreen = screen;
                Replay recorded = new Replay("gui-source");
                recorded.pov.enabled.set(true);
                recorded.pov.recordChat.set(false);
                recorded.pov.recordMenus.set(false);
                recorded.pov.recordToasts.set(false);
                PovCapture take = new PovCapture(recorded);
                take.capture(0);
                if (type.equals("inventory"))
                {
                    player.clearStatusEffects();
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 580, 1));
                }
                take.capture(20);
                take.merge(recorded);
                PovGuiClip clip = recorded.pov.actions.getClips(PovGuiClip.class).getFirst();
                PovWorldClientCheck.require(clip.slots.getList().size() == handler.slots.size(), "Native slot capture lost GUI inventory cells: " + type);
                PovWorldClientCheck.require(clip.level.interpolate(20F, 0) == 27, "Native GUI player context was not recorded");
                clip.duration.set(1000);
                this.cases.put(type, clip);
                long packets = player.getBlockedPackets();
                client.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.REQUEST_STATS));
                PovWorldClientCheck.require(player.getBlockedPackets() == packets + 1L, "GUI-side packets must be intercepted before reaching the connection");
                client.setScreen(new GameMenuScreen(true));
                PovWorldClientCheck.require(client.currentScreen == screen && player.getBlockedScreens() > 0L, "Detached GUI navigation replaced the live screen");
            }
            finally
            {
                client.currentScreen = previousScreen;
            }
            PovWorldClientCheck.require(client.player == previousPlayer && ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode() == previousMode
                && PovCreativeScreenAccessor.bbs$getPovTab() == previousTab, "GUI capture scope leaked player/mode/creative state");
        }
        this.integrated = (PovGuiClip) this.cases.get("generic_9x3").copy();
        this.integrated.enabled.set(false);
        this.integrated.layer.set(target.pov.actions.findFreeLayer(this.integrated));
        target.pov.actions.addClip(this.integrated);
        this.avatar = (PovGuiClip) this.cases.get("inventory").copy();
        this.avatar.enabled.set(false);
        this.avatar.layer.set(target.pov.actions.findFreeLayer(this.avatar));
        target.pov.actions.addClip(this.avatar);
        System.out.println("PASS: actual native GUI capture across " + this.cases.size() + " screen types; isolated slots/properties and blocked packets/navigation");
    }

    public void steps(int tick, PovWorldClientCheck.Capture capture) throws Exception
    {
        if (tick == 118 || tick == 196)
        {
            this.render(tick == 196);
        }
        if (tick == 114 || tick == 192)
        {
            this.integrated = this.target.pov.actions.getClips(PovGuiClip.class).get(tick == 192 ? 1 : 0);
            this.integrated.enabled.set(true);
        }
        if (tick == 116 || tick == 194)
        {
            PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
            PovWorldClientCheck.require(frame != null && frame.replay().pov.actions.getClips((int) frame.tick()).contains(this.integrated),
                "Integrated native GUI was not active in the actual playback frame");
            PovWorldClientCheck.require(this.integrated.opacity(frame.tick()) > 0F, "Integrated native GUI has zero playback opacity");
            PovWorldClientCheck.require(BBSModClient.getFramebuffers().framebuffers.containsKey(Link.bbs("pov_gui_surface")),
                "Integrated GUI must render a real surface before its screenshot is counted");
            capture.save(tick == 116 ? "gui-integrated-vanilla" : "gui-integrated-iris");
        }
        if (tick == 117 || tick == 195)
        {
            this.integrated.enabled.set(false);
        }
    }

    private void render(boolean iris) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        Screen screen = client.currentScreen;
        GameMode mode = ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode();
        ItemGroup tab = PovCreativeScreenAccessor.bbs$getPovTab();
        DrawContext draw = new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers());
        UIRenderingContext rendering = new UIRenderingContext(draw);
        PovGuiRenderer renderer = new PovGuiRenderer();
        Link link = Link.bbs("pov_fixture_gui");
        Path output = Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent();
        for (Map.Entry<String, PovGuiClip> entry : this.cases.entrySet())
        {
            PovGuiClip clip = entry.getValue();
            clip.layout.evaluate(20F, 1F);
            HudSurfaceRenderer.render(new MatrixStack(), rendering.batcher, link, clip.layout, clip.canvasWidth.get(), clip.canvasHeight.get(),
                context -> renderer.draw(context, clip, 20F));
            PovWorldClientCheck.require(client.player == player && client.currentScreen == screen
                && ((PovInteractionModeAccessor) client.interactionManager).bbs$getPovGameMode() == mode && PovCreativeScreenAccessor.bbs$getPovTab() == tab,
                "Native GUI painting leaked live client state: " + entry.getKey());
            ScreenHandler handler = renderer.getPlayer().currentScreenHandler;
            PovWorldClientCheck.require(handler.getSlot(handler.slots.size() - 1).getStack().isOf(Items.DIAMOND), "Saved native item did not reach the isolated GUI: " + entry.getKey());
            if (entry.getKey().equals("inventory"))
            {
                PovWorldClientCheck.require(renderer.getPlayer().hasStatusEffect(StatusEffects.SPEED) && !player.hasStatusEffect(StatusEffects.SPEED),
                    "Inventory status sidebar must use saved effects on the isolated GUI player only");
            }
            if (handler instanceof MerchantScreenHandler merchant)
            {
                PovWorldClientCheck.require(merchant.getRecipes().size() == 1 && merchant.getRecipes().getFirst().getSellItem().isOf(Items.DIAMOND),
                    "Recorded merchant offers must survive native component codecs and GUI reconstruction");
            }
            Texture texture = BBSModClient.getFramebuffers().framebuffers.get(link).getMainTexture();
            int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            try (NativeImage image = new NativeImage(texture.width, texture.height, false))
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
                image.loadFromTextureImage(0, false);
                image.mirrorVertically();
                image.writeTo(output.resolve("gui-" + entry.getKey() + (iris ? "-iris" : "-vanilla") + ".png"));
            }
            finally
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            }
        }
        System.out.println("PASS: native GUI surface painting across " + this.cases.size() + " screen types; shaders=" + iris);
    }
}
