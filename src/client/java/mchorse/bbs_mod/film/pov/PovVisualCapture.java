package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.film.pov.gui.PovGuiCapture;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovVisualClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovVisualMerge;
import mchorse.bbs_mod.mixin.client.PovChatHudAccessor;
import mchorse.bbs_mod.mixin.client.PovChatInputAccessor;
import mchorse.bbs_mod.mixin.client.PovTextFieldAccessor;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.particle.Particle;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.text.TextCodecs;

import com.mojang.serialization.JsonOps;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** No chat packets or game commands are executed during capture or visual playback. */
public final class PovVisualCapture
{
    private final Replay target;
    private final Clips data;
    private final PovToastCapture toasts;
    private final PovMenuCapture menus;
    private final PovGuiCapture guis;
    private final PovScreenEffectCapture effects;
    private final PovParticleCapture particles;
    private final Map<ChatHudLine, String> richText = new IdentityHashMap<>();
    private final Set<Class<? extends PovVisualClip>> families = new HashSet<>();
    private PovChatClip chat;

    public PovVisualCapture(Replay target, Clips data)
    {
        this.target = target;
        this.data = data;
        this.toasts = new PovToastCapture(data);
        this.menus = new PovMenuCapture(data);
        this.guis = new PovGuiCapture(data);
        this.effects = new PovScreenEffectCapture(data);
        this.particles = new PovParticleCapture(data);
    }

    public void capture(MinecraftClient client, int tick)
    {
        if (this.target.pov.recordParticles.get())
        {
            this.families.add(PovParticleClip.class);
            this.particles.capture(tick);
        }
        else
        {
            this.particles.reset();
        }
        if (client.world != null && this.target.pov.recordScreenEffects.get())
        {
            this.families.add(PovScreenEffectClip.class);
            this.effects.capture(client, tick);
        }
        else
        {
            this.effects.reset();
        }
        if (client.world != null && this.target.pov.recordGuis.get())
        {
            this.families.add(PovGuiClip.class);
            this.guis.capture(client, tick);
        }
        else
        {
            this.guis.reset();
        }
        if (client.world != null && this.target.pov.recordMenus.get())
        {
            this.families.add(PovMenuClip.class);
            this.menus.capture(client, tick);
        }
        else
        {
            this.menus.reset();
        }
        if (client.world != null && this.target.pov.recordToasts.get())
        {
            this.families.add(PovToastClip.class);
            this.toasts.capture(client, tick);
        }
        if (!this.target.pov.recordChat.get() || client.world == null)
        {
            this.chat = null;
            return;
        }
        this.families.add(PovChatClip.class);
        PovChatHudAccessor hud = (PovChatHudAccessor) client.inGameHud.getChatHud();
        List<ChatHudLine> messages = hud.bbs$getPovMessages().stream().limit(50).toList();
        this.richText.keySet().retainAll(messages);
        boolean focused = client.currentScreen instanceof ChatScreen;
        int now = client.inGameHud.getTicks();
        if (!focused && messages.stream().noneMatch(message -> now - message.creationTick() < 200))
        {
            this.chat = null;
            return;
        }
        if (this.chat == null)
        {
            this.chat = new PovChatClip();
            this.chat.tick.set(tick);
            this.chat.recorded.set(true);
            this.data.addClip(this.chat);
        }
        int local = tick - this.chat.tick.get();
        this.chat.duration.set(local + 1);
        this.chat.layer.set(this.data.findFreeLayer(this.chat));
        List<PovChatHistory.Line> lines = new ArrayList<>();
        for (ChatHudLine message : messages)
        {
            String encoded = this.richText.computeIfAbsent(message,
                line -> TextCodecs.CODEC.encodeStart(client.world.getRegistryManager().getOps(JsonOps.INSTANCE), line.content()).result().map(Object::toString).orElse(""));
            lines.add(new PovChatHistory.Line(encoded, message.content().getString(), local - (now - message.creationTick()),
                message.indicator() == null ? -1 : message.indicator().indicatorColor()));
        }
        PovRecording.write(this.chat.history, local, new PovChatHistory(lines));
        PovRecording.write(this.chat.focused, local, focused);
        PovRecording.write(this.chat.scroll, local, focused ? hud.bbs$getPovChatScroll() : 0);
        TextFieldWidget input = focused ? ((PovChatInputAccessor) client.currentScreen).bbs$getPovChatInput() : null;
        PovRecording.write(this.chat.input, local, input == null ? "" : input.getText());
        PovRecording.write(this.chat.cursor, local, input == null ? 0 : input.getCursor());
        PovRecording.write(this.chat.selection, local, input == null ? 0 : ((PovTextFieldAccessor) input).bbs$getPovSelectionEnd());
        PovChatAssistanceCapture.capture(this.chat, local, focused ? (ChatScreen) client.currentScreen : null);
    }

    public void queueParticle(ParticleEffect effect, Particle particle, double x, double y, double z, double vx, double vy, double vz)
    {
        this.particles.queue(effect, particle, x, y, z, vx, vy, vz);
    }

    public void merge(Replay replay, int start, int end)
    {
        PovVisualMerge.merge(replay.pov.actions, this.data, start, end, this.families);
    }
}
