package mchorse.bbs_mod.ui.film.audio;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.wav.WaveWriter;
import mchorse.bbs_mod.camera.clips.misc.AudioClientClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.io.File;
import java.util.Locale;
import java.util.function.Consumer;

/** Studio-style microphone recorder overlay with live waveform, VU meter, pause and discard. */
public class UIAudioRecorder extends UIElement
{
    private static final int CARD_W = 340;
    private static final int CARD_H = 196;
    private static final int CARD_PAD = 12;

    private static final int COLOR_RECORDING = 0xFFE64545;
    private static final int COLOR_PAUSED = 0xFFE8A838;
    private static final int COLOR_DISCARD = 0xFF5A252A;
    private static final int COLOR_DISCARD_HOVER = 0xFF8A333A;

    private static String lastInput = "";

    private final OpenALRecorder recorder;
    private final String fileName;
    private final int cursorTick;
    private final float[] smoothedWaveform = new float[OpenALRecorder.WAVEFORM_BARS];

    private final UIElement card = new UIElement();
    private final UIButton pauseButton;
    private final UIButton stopButton;
    private final UIButton discardButton;
    private final UIButton closeButton;
    private final UIInsertTargetChip insertChip;

    private boolean insertAtCursor = true;
    private float smoothedVolume;
    private float peakHold;
    private long lastPeakTime;

    public static void addOption(UIFilmPanel filmPanel, ContextMenuManager menu)
    {
        menu.action(Icons.SOUND, UIKeys.CAMERA_TIMELINE_CONTEXT_RECORD_MICROPHONE, () -> prompt(filmPanel));
    }

    /** A recording whose file has a name, waiting to be told where its clip goes. */
    public interface Recording
    {
        public void start(int tick, int layer);
    }

    /** Asks for the name of the file and records into it at the playhead, on a new layer. */
    public static void prompt(UIFilmPanel filmPanel)
    {
        prompt(filmPanel, (recording) -> recording.start(Math.max(0, filmPanel.getCursor()), -1));
    }

    /** Asks for the name of the file and hands the recording over, to be started where it should go. */
    public static void prompt(UIFilmPanel filmPanel, Consumer<Recording> named)
    {
        UIContext context = filmPanel.getContext();
        String timestampFilename = StringUtils.createTimestampFilename();
        String value = lastInput.isEmpty() ? timestampFilename : lastInput;
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.CAMERA_TIMELINE_CONTEXT_RECORD_MICROPHONE_TITLE,
            UIKeys.CAMERA_TIMELINE_CONTEXT_RECORD_MICROPHONE_DESCRIPTION,
            (t) -> named.accept((tick, layer) -> launchRecorder(filmPanel, context, t.isEmpty() ? timestampFilename : t, value, tick, layer))
        );

        panel.text.setText(value);
        panel.text.path();

        UIOverlay.addOverlay(context, panel);
    }

    private static void launchRecorder(UIFilmPanel filmPanel, UIContext context, String targetName, String initialValue, int startCursor, int layer)
    {
        UIElement overlay = context.menu.overlay;
        final UIAudioRecorder[] holder = new UIAudioRecorder[1];

        OpenALRecorder recorder = new OpenALRecorder((wave) ->
        {
            try
            {
                File file = new File(BBSMod.getAudioFolder(), targetName + ".wav");

                file.getParentFile().mkdirs();
                WaveWriter.write(file, wave);

                int clipTick = holder[0] != null && holder[0].isInsertAtCursor() ? startCursor : 0;
                int clipDuration = Math.max(1, (int) Math.round(wave.getDuration() * 20D));

                Minecraft.getInstance().execute(() ->
                {
                    AudioClientClip clip = new AudioClientClip();
                    Clips clips = filmPanel.cameraEditor.clips.getClips();

                    clip.audio.set(Link.assets("audio/" + targetName + ".wav"));
                    clip.tick.set(clipTick);
                    clip.duration.set(clipDuration);
                    clip.layer.set(layer < 0 ? clips.getTopLayer() + 1 : layer);

                    if (layer >= 0)
                    {
                        clip.layer.set(clips.findFreeLayer(clip));
                    }

                    clips.addClip(clip);
                    filmPanel.cameraEditor.clips.clearSelection();
                    filmPanel.cameraEditor.clips.pickClip(clip);

                    lastInput = targetName.equals(initialValue) ? "" : targetName;
                });
            }
            catch (Exception exception)
            {}
        });

        UIAudioRecorder audioRecorder = new UIAudioRecorder(recorder, targetName, startCursor);

        holder[0] = audioRecorder;
        audioRecorder.full(overlay);
        audioRecorder.resize();
        overlay.add(audioRecorder);

        Thread thread = new Thread(recorder, "BBS Audio Recorder");

        thread.setDaemon(true);
        thread.start();
    }

    public UIAudioRecorder(OpenALRecorder recorder, String fileName, int cursorTick)
    {
        this.recorder = recorder;
        this.fileName = fileName;
        this.cursorTick = cursorTick;

        this.eventPropagataion(EventPropagation.BLOCK);

        this.card.relative(this).xy(0.5F, 0.5F).wh(CARD_W, CARD_H).anchor(0.5F, 0.5F);

        this.pauseButton = new UIButton(UIKeys.AUDIO_RECORDER_PAUSE, (button) -> this.togglePause());
        this.stopButton = new UIButton(UIKeys.AUDIO_RECORDER_STOP_SAVE, (button) -> this.stopAndSave());
        this.discardButton = new UIButton(UIKeys.AUDIO_RECORDER_DISCARD, (button) -> this.discardAndClose());
        this.closeButton = new UIButton(UIKeys.GENERAL_CLOSE, (button) -> this.discardAndClose());

        this.discardButton.color(COLOR_DISCARD, COLOR_DISCARD_HOVER);

        int primary = BBSSettings.primaryColor.get();

        this.stopButton.color(Colors.mulRGB(primary, 0.85F) | Colors.A100, Colors.mulRGB(primary, 1.15F) | Colors.A100);

        this.pauseButton.relative(this.card).x(CARD_PAD).y(1F, -30).w(96).h(20);
        this.stopButton.relative(this.card).x(CARD_PAD + 102).y(1F, -30).w(1F, -(CARD_PAD * 2 + 102 + 78)).h(20);
        this.discardButton.relative(this.card).x(1F, -CARD_PAD).y(1F, -30).w(72).h(20).anchorX(1F);
        this.closeButton.relative(this.card).x(0.5F).y(1F, -30).w(120).h(20).anchorX(0.5F);
        this.closeButton.setVisible(false);

        this.insertChip = new UIInsertTargetChip();
        this.insertChip.relative(this.card).x(CARD_PAD).y(1F, -52).w(160).h(16);

        this.card.add(this.pauseButton, this.stopButton, this.discardButton, this.closeButton, this.insertChip);
        this.add(this.card);
    }

    public boolean isInsertAtCursor()
    {
        return this.insertAtCursor;
    }

    private void togglePause()
    {
        this.recorder.togglePause();
        this.pauseButton.label = this.recorder.isPaused() ? UIKeys.AUDIO_RECORDER_RESUME : UIKeys.AUDIO_RECORDER_PAUSE;
    }

    private void stopAndSave()
    {
        this.recorder.stop();
        this.closeOverlay();
    }

    private void discardAndClose()
    {
        this.recorder.cancel();
        this.closeOverlay();
    }

    private void closeOverlay()
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            context.render.postRunnable(this::removeFromParent);
        }
        else
        {
            this.removeFromParent();
        }
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.recorder.getError() != null)
        {
            if (context.isPressed(InputCodes.KEY_ESCAPE) || context.isPressed(InputCodes.KEY_ENTER))
            {
                this.discardAndClose();

                return true;
            }

            return super.subKeyPressed(context);
        }

        if (context.isPressed(InputCodes.KEY_ESCAPE) || context.isPressed(InputCodes.KEY_ENTER))
        {
            this.stopAndSave();

            return true;
        }

        if (context.isPressed(InputCodes.KEY_SPACE))
        {
            this.togglePause();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        boolean hasError = this.recorder.getError() != null;

        this.pauseButton.setVisible(!hasError);
        this.stopButton.setVisible(!hasError);
        this.discardButton.setVisible(!hasError);
        this.insertChip.setVisible(!hasError);
        this.closeButton.setVisible(hasError);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A50);

        this.renderCard(context, hasError);

        super.render(context);
    }

    private void renderCard(UIContext context, boolean hasError)
    {
        int x = this.card.area.x;
        int y = this.card.area.y;
        int ex = this.card.area.ex();
        int ey = this.card.area.ey();
        int w = this.card.area.w;

        boolean paused = this.recorder.isPaused();
        int statusColor = (hasError || !paused) ? COLOR_RECORDING : COLOR_PAUSED;

        ListingChrome.paintHomeWash(context, x, y, ex, ey, BBSSettings.neutralDarkest());
        context.batcher.box(x, y, ex, y + 2, statusColor);
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BBSSettings.neutralDarkest()));

        this.renderHeader(context, x, y, ex, hasError, paused, statusColor);

        int boxX = x + CARD_PAD;
        int boxY = y + 48;
        int boxW = w - CARD_PAD * 2;
        int waveH = 62;
        int surface = BBSSettings.isSurfaceBlur() ? 0x26000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(boxX, boxY, boxX + boxW, boxY + waveH, surface);
        context.batcher.outline(boxX, boxY, boxX + boxW, boxY + waveH, BBSSettings.outlineFor(surface));

        if (hasError)
        {
            this.renderErrorBox(context, boxX, boxY, boxW, waveH);
        }
        else
        {
            this.renderWaveform(context, boxX, boxY, boxW, waveH, paused);
            this.renderLevelMeter(context, boxX, boxY + waveH + 5, boxW, paused);
            this.renderShortcutHint(context, ex - CARD_PAD, y + CARD_H - 48);
        }
    }

    private void renderHeader(UIContext context, int x, int y, int ex, boolean hasError, boolean paused, int statusColor)
    {
        FontRenderer font = context.batcher.getFont();
        float pulse = paused || hasError ? 1F : 0.45F + 0.55F * (float) (0.5D + 0.5D * Math.sin(System.currentTimeMillis() / 220D));
        int dotColor = Colors.setA(statusColor, pulse);

        context.batcher.icon(hasError ? Icons.WARNING : Icons.SPHERE, dotColor, x + CARD_PAD + 5, y + 16, 0.5F, 0.5F);

        IKey statusKey = hasError
            ? UIKeys.AUDIO_RECORDER_ERROR
            : (paused ? UIKeys.AUDIO_RECORDER_PAUSED : UIKeys.AUDIO_RECORDER_RECORDING);
        String statusText = statusKey.get();

        context.batcher.textShadow(statusText, x + CARD_PAD + 15, y + 12, statusColor);

        String device = this.recorder.getDeviceName();

        if (device.isEmpty())
        {
            device = UIKeys.AUDIO_RECORDER_NO_DEVICE.get();
        }

        String meta = font.limitToWidth("audio/" + this.fileName + ".wav  ·  " + device, 185);

        context.batcher.text(meta, x + CARD_PAD, y + 28, Colors.LIGHTER_GRAY, true);

        String timer = formatElapsed(this.recorder.getTime());
        float timerScale = 1.5F;
        GuiGraphicsExtractor graphics = context.batcher.getContext();

        GuiMatrices.push(graphics);
        GuiMatrices.translate(graphics, ex - CARD_PAD, y + 13F);
        GuiMatrices.scale(graphics, timerScale, timerScale);
        context.batcher.textShadow(timer, -font.getWidth(timer), 0, paused ? COLOR_PAUSED : Colors.WHITE);
        GuiMatrices.pop(graphics);
    }

    private void renderErrorBox(UIContext context, int x, int y, int w, int h)
    {
        FontRenderer font = context.batcher.getFont();
        String message = font.limitToWidth(this.recorder.getError(), Math.max(40, w - 20));
        int textY = y + (h - font.getHeight()) / 2;

        context.batcher.textShadow(message, x + (w - font.getWidth(message)) / 2, textY, COLOR_RECORDING);
    }

    private void renderWaveform(UIContext context, int x, int y, int w, int h, boolean paused)
    {
        float[] samples = this.recorder.copyWaveform();
        int count = samples.length;
        int innerPad = 6;
        int usableW = w - innerPad * 2;
        int centerY = y + h / 2;
        int maxHalfH = (h - 10) / 2;
        int primary = BBSSettings.primaryColor.get() | Colors.A100;

        context.batcher.box(x + 2, centerY, x + w - 2, centerY + 1, 0x1EFFFFFF);
        context.batcher.box(x + 2, y + h / 4, x + w - 2, y + h / 4 + 1, 0x0CFFFFFF);
        context.batcher.box(x + 2, y + (h * 3) / 4, x + w - 2, y + (h * 3) / 4 + 1, 0x0CFFFFFF);

        float step = usableW / (float) count;
        int barW = Math.max(2, Math.round(step) - 2);

        for (int i = 0; i < count; i++)
        {
            float target = paused ? this.smoothedWaveform[i] * 0.92F : samples[i];

            this.smoothedWaveform[i] = Lerps.lerp(this.smoothedWaveform[i], target, 0.45F);

            float level = this.smoothedWaveform[i];
            int halfH = Math.max(1, Math.round(level * maxHalfH));
            int bx = x + innerPad + Math.round(i * step);
            int color = levelColor(level, primary);

            if (paused)
            {
                color = Colors.setA(color, 0.45F);
            }

            context.batcher.box(bx, centerY - halfH, bx + barW, centerY + halfH + 1, color);
        }
    }

    private void renderLevelMeter(UIContext context, int x, int y, int w, boolean paused)
    {
        float target = paused ? 0F : Math.min(1F, (float) Math.pow(Math.max(this.recorder.getVolume(), this.recorder.getRms() * 1.4F), 0.72D));

        this.smoothedVolume = Lerps.lerp(this.smoothedVolume, target, 0.45F);

        long now = System.currentTimeMillis();

        if (this.smoothedVolume >= this.peakHold)
        {
            this.peakHold = this.smoothedVolume;
            this.lastPeakTime = now;
        }
        else if (now - this.lastPeakTime > 700L)
        {
            this.peakHold = Math.max(this.smoothedVolume, this.peakHold - 0.025F);
        }

        int h = 6;
        int meterW = w - 10;
        int surface = BBSSettings.isSurfaceBlur() ? 0x26000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x, y, x + meterW, y + h, surface);
        context.batcher.outline(x, y, x + meterW, y + h, BBSSettings.outlineFor(surface));

        int fillW = Math.round(meterW * this.smoothedVolume);

        if (fillW > 0)
        {
            int barColor = levelColor(this.smoothedVolume, BBSSettings.primaryColor.get() | Colors.A100);

            context.batcher.box(x + 1, y + 1, Math.min(x + meterW - 1, x + fillW), y + h - 1, barColor);
        }

        if (this.peakHold > 0.02F)
        {
            int peakX = x + Math.min(meterW - 2, Math.max(1, Math.round(meterW * this.peakHold)));

            context.batcher.box(peakX, y + 1, peakX + 1, y + h - 1, Colors.WHITE);
        }

        boolean clipping = this.peakHold > 0.92F;

        context.batcher.box(x + w - 6, y, x + w, y + h, clipping ? COLOR_RECORDING : surface);
        context.batcher.outline(x + w - 6, y, x + w, y + h, BBSSettings.outlineFor(surface));
    }

    private void renderShortcutHint(UIContext context, int rightX, int y)
    {
        FontRenderer font = context.batcher.getFont();
        String hint = font.limitToWidth(UIKeys.AUDIO_RECORDER_HINT.get(), 150);

        context.batcher.text(hint, rightX - font.getWidth(hint), y, Colors.GRAY, true);
    }

    private static int levelColor(float level, int baseColor)
    {
        if (level > 0.88F)
        {
            return COLOR_RECORDING;
        }
        else if (level > 0.65F)
        {
            return COLOR_PAUSED;
        }

        return baseColor;
    }

    private static String formatElapsed(long millis)
    {
        long totalCentis = Math.max(0L, millis / 10L);
        long centis = totalCentis % 100L;
        long totalSeconds = totalCentis / 100L;
        long seconds = totalSeconds % 60L;
        long minutes = totalSeconds / 60L;

        return String.format(Locale.ROOT, "%02d:%02d.%02d", minutes, seconds, centis);
    }

    /** Compact clickable pill choosing cursor tick vs start of timeline. */
    private final class UIInsertTargetChip extends UIClickable<UIInsertTargetChip>
    {
        private UIInsertTargetChip()
        {
            super((button) -> UIAudioRecorder.this.insertAtCursor = !UIAudioRecorder.this.insertAtCursor);
            this.tooltip(UIKeys.AUDIO_RECORDER_INSERT_TOOLTIP);
        }

        @Override
        protected UIInsertTargetChip get()
        {
            return this;
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String label = UIAudioRecorder.this.insertAtCursor
                ? UIKeys.AUDIO_RECORDER_INSERT_CURSOR.format(TimeUtilsClient.formatTime(UIAudioRecorder.this.cursorTick)).get()
                : UIKeys.AUDIO_RECORDER_INSERT_START.get();
            String clamped = font.limitToWidth(label, Math.max(8, this.area.w - 8));
            int textColor = this.hover ? Colors.WHITE : Colors.LIGHTER_GRAY;

            ListingChrome.paintHomeWash(context, this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                this.hover ? BBSSettings.neutralLight() : BBSSettings.neutralDark());
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
                this.hover ? BBSSettings.primaryColor(Colors.A100) : BBSSettings.outlineFor(BBSSettings.neutralDark()));
            context.batcher.text(clamped, this.area.x + 5, this.area.my(font.getHeight()), textColor, true);
        }
    }
}
