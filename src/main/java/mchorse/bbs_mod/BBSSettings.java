package mchorse.bbs_mod;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.collab.values.ValueKeyframeInterpolation;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;
import mchorse.bbs_mod.settings.values.ui.ValueColors;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.settings.values.ui.ValueFormEditorGizmoToolbar;
import mchorse.bbs_mod.settings.values.ui.ValueGizmoToolbar;
import mchorse.bbs_mod.settings.values.ui.ValueIKDebug;
import mchorse.bbs_mod.settings.values.ui.ValueLanguage;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;
import mchorse.bbs_mod.settings.values.ui.ValueOnionSkin;
import mchorse.bbs_mod.settings.values.ui.ValueOverlayLayouts;
import mchorse.bbs_mod.settings.values.ui.ValuePhysicsDebug;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.settings.values.ui.ValueVideoSettings;
import mchorse.bbs_mod.settings.values.ui.ValueViewportToolbar;
import mchorse.bbs_mod.textures.browser.TextureBrowserPreferences;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.background.BackgroundImageFit;
import mchorse.bbs_mod.utils.background.BackgroundStyle;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.colors.Oklab;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;

import java.util.HashSet;

public class BBSSettings {
	public static final int DEFAULT_STENCIL_HIGHLIGHT_COLOR = 0x800080ff;
	public static final int MODEL_PREVIEW_CLASSIC = 0;
	public static final int MODEL_PREVIEW_FROZEN = 1;
	public static final int MODEL_PREVIEW_OPTIMIZED = 2;


	public static ValueIKDebug ikDebug;
	public static ValuePhysicsDebug physicsDebug;
	public static ValueBoolean welcomeShown;
	/** Whether the listings of the home and of the open window show tiles (true) or a list. */
	public static ValueBoolean lastViewMosaic;
	/** Whether the layouts of the film editor that come with the mod were already written to the presets of the user. */
	public static ValueBoolean filmLayoutPresetsSeeded;
	public static ValueColors favoriteColors;
	public static ValueColors recentColors;
	public static ValueStringKeys disabledSheets;
	public static ValueLanguage language;
	public static ValueInt primaryColor;
	public static ValueInt secondaryColor;
	public static ValueBoolean coloredUI;
	public static ValueFloat backgroundBrightness;
	public static ValueBoolean surfaceBlur;
	public static ValueBoolean uiAnimations;
	public static ValueBoolean confirmWindowClose;
	public static ValueString recentProjects;
	/** Where the Mine-imator of the person is, for what comes with it. */
	public static ValueString mineimatorFolder;
	public static ValueString unlockedEasterEggs;
    public static ValueStringKeys readNews;
    public static ValueStringKeys shownPriorityAnnouncements;
    public static ValueStringKeys favoriteStructures;
    public static ValueStringKeys favoriteVideos;
    public static ValueStringKeys favoriteModels;
    public static ValueStringKeys favoriteFonts;
    public static ValueStringKeys favoriteBiomes;
    public static ValueStringKeys favoriteModelForms;
    public static ValueStringKeys favoritePoses;
    public static ValueStringKeys poseCategories;
    public static ValueStringKeys favoritePresets;
    public static ValueStringKeys favoriteItems;
    public static ValueStringKeys favoriteBlocks;
    public static ValueStringKeys favoriteParticles;
    public static ValueStringKeys favoriteInterpolations;
	public static ValueList<ValueLink> texturePins;
	public static ValueBoolean texturePinsMigrated;
    public static TextureBrowserPreferences textureBrowser;
	public static ValueInt settingsWindowWidth;
	public static ValueInt settingsWindowHeight;
	public static ValueOverlayLayouts overlayLayouts;
	public static ValueBoolean enableTrackpadIncrements;
	public static ValueBoolean enableTrackpadScrolling;
	public static ValueFloat userIntefaceScale;
	public static ValueInt tooltipStyle;
	public static ValueInt taskBarPosition;
	public static ValueFloat fov;
	public static ValueBoolean hsvColorPicker;
	public static ValueBoolean forceQwerty;
	public static ValueBoolean touchMode;
	public static ValueBoolean gamepadMode;
	public static ValueInt modelPreviewMode;
	public static ValueBoolean worldGammaOverride;
	public static ValueDouble worldGammaPercent;
	public static ValueFloat worldSunPathRotation;
	public static ValueBoolean previewEquipment;
	public static ValueString uiFont;
	public static ValueFloat uiFontSize;
	public static ValueBoolean modifiersEnabled;
	public static ValueBoolean constraintsEnabled;
	public static ValueBoolean modifiersRemoveFolderDeletesModifiers;
	public static ValueBoolean variablesRemoveGroupDeletesVariables;
	public static ValueBoolean modifiersShowCompanionTracks;
	public static ValueBoolean modifiersAutoFoldCompanionGroups;
	public static ValueBoolean modifiersShowFormTreeThumbnails;
	public static ValueInt outlineClipRects;
	public static ValueInt outlineStructureFaces;
	public static ValueInt outlineStructureBlockEntities;
	public static ValueBoolean outlineFaintAfterFrame;
	public static ValueBoolean framebufferEmission;
	public static ValueInt framebufferPbrFormatFallback;
	public static ValueBoolean modifiersCompactPicker;
	public static ValueInt modifiersCompactPickerLetters;
	public static ValueBoolean modifiersInspectorTitleOnTop;
	public static ValueBoolean modifiersParentInspectorOnTracks;
	public static ValueBoolean glintFollowPlayerOptions;
	public static ValueFloat modifiersGeometryMinWeight;
	/** The most vertices of a structure (or of many blocks) whose points the geometry modifiers move; a bigger one is moved as one thing. */
	public static ValueInt modifiersGeometryMaxVertices;
	/** How many times the usual cells a form with many faces can be cut into by a geometry modifier. */
	public static ValueFloat modifiersGeometryDetail;
	public static ValueInt colorEffectLimit;
	/** The most copies an Array modifier may draw, the original included; there is no upper limit. */
	public static ValueInt arrayMaxCopies;
	/**
	 * When true (default), model {@code disabledBones} / {@code picking_overrides} hide or remap
	 * bones in form/pose UI. When false, every bone stays selectable (e.g. player torso/body).
	 */
	public static ValueBoolean applyModelBoneFilters;
    public static ValueBoneMarks poseBoneMarks;
    public static ValueBoolean poseBonesFilterMarked;
    public static ValueBoolean modelBlockCategoriesPanelEnabled;
    public static ValueFloat modelBlockAnimationStateDistance;
    public static ValueString modelBlockPanelLayout;
    public static ValueBoolean discordPresence;
    public static ValueString discordApplicationId;
    public static ValueBoolean discordShowFilmName;
    public static ValueBoolean mcpEnabled;
    public static ValueInt mcpPort;
    public static ValueBoolean mcpEdit;
    public static ValueBoolean mcpFiles;
    public static ValueBoolean mcpFilesAuto;
    public static ValueBoolean mcpExport;
    public static ValueBoolean mcpWorld;
    public static ValueBoolean mcpWorldAuto;
    public static ValueString mcpProtectedFilms;
    public static ValueString mcpAssetFolders;
    public static ValueString mcpCommands;
    public static ValueInt blockPickerDefaultMode;
    public static ValueInt structurePickerReach;
    public static ValueInt structurePickerReachExtended;
    public static ValueBoolean presetsGridPanel;
    public static ValueBoolean presetsGridTrackers;
    public static ValueInt presetsGridCellSize;
	public static ValueFloat axesScale;
	public static ValueFloat axesThickness;
	public static ValueBoolean uniformScale;
	public static ValueBoolean morphingAutoMorph;
	public static ValueBoolean clickSound;
	/** The Film editor switches the player to Spectator while it is open, so the body does not collide with replays. */
	public static ValueBoolean autoSpectatorInEditors;
	public static ValueBoolean gizmos;
	/** Keep form-editor gizmos / bone picking while model-block F7 world rendering is on (2.2). */
	public static ValueBoolean gizmosWorldRendering;
	public static ValueBoolean gizmoKeepScreenSize;
	/** Floor for {@link #gizmoKeepScreenSize}; 0 = no floor (2.2 {@code gizmo_constant_size_min}). */
	public static ValueFloat gizmoKeepScreenSizeMin;
	public static ValueFloat gizmoHitbox;
	/** The thickness saved before the gizmo was made thinner was already looked at. */
	public static ValueBoolean gizmoThinned;
	/** Dragging a bone that is not selected picks it and moves it with the same press. */
	public static ValueBoolean gizmoDirectDrag;
	public static ValueBoolean gizmoFlipAxes;
	public static ValueBoolean disablePivotTransform;
	public static ValueBoolean gizmoYAxisHorizontal;
	public static ValueBoolean gizmoShowTranslate;
	public static ValueBoolean gizmoShowScale;
	public static ValueBoolean gizmoShowRotate;
	public static ValueBoolean gizmoShowViewRotate;
	/** Free-rotate sphere (2.2 {@code gizmo_trackball} unified under this id). */
	public static ValueBoolean gizmoShowSphere;
	/** 1..5 size multiplier for the trackball sphere (2.2). */
	public static ValueInt gizmoTrackballScale;
	/** 0 Style1 / 1 Style2 / 2 Style3 combined tip layout (2.2). */
	public static ValueInt gizmoStyle;
	public static ValueBoolean gizmoFullRotationRings;
	public static ValueFloat gizmoGuideLength;
	public static ValueFloat gizmoGuideThickness;
	public static ValueFloat gizmoGuideOpacity;
	/** 0 Translate, 1 Scale, 2 Rotate, 3 Combined, 4 Top — ordinals match {@code GizmoDrawMode}. */
	public static ValueInt gizmoDefaultMode;
	/** 1..20; neutral 5 matches baseline translate drag (2.2). */
	public static ValueInt gizmoTranslateSpeed;
	public static ValueGizmoToolbar editorGizmoToolbar;
	public static ValueBoolean editorGizmoToolbarHorizontal;
	public static ValueBoolean editorScreenClipGizmo;
	/** Whether the points of a path that is drawn in a film go on the blocks. */
	public static ValueBoolean editorPathSurfaces;
	public static ValueFormEditorGizmoToolbar editorFormGizmoToolbar;
	public static ValueBoolean hideInactiveHandles;
	public static ValueInt stencilHighlightColor;
	public static ValueInt modelPickingColor;
	public static ValueInt modelAltPickingColor;
	public static ValueBoolean modelAltPickingMultipleColors;
	public static ValueBoolean fluidRealisticModelInteraction;
	public static ValueInt rotate3dSphereMode;
	public static ValueInt transformSpace;
	public static ValueFloat snapTranslate;
	public static ValueFloat snapRotate;
	public static ValueFloat snapScale;
	public static ValueFloat trackballSensitivity;
	public static ValueFloat gizmoOpacity;
	public static ValueFloat gizmoPlaneSize;
	public static ValueInt gizmoHoverTolerance;
	public static ValueBoolean posePreKeyframes;
	public static ValueBoolean poseMirrorEdit;
	public static ValueBoolean poseAlternateInvert;
	public static ValueBoolean transformLocalDefault;

	public static ValueBoolean enableCursorRendering;
	public static ValueBoolean enableMouseButtonRendering;
	public static ValueBoolean enableKeystrokeRendering;
	public static ValueInt keystrokeOffset;
	public static ValueInt keystrokeMode;

	public static ValueInt backgroundStyle;
	public static ValueLink backgroundImage;
	public static ValueInt backgroundImageFit;
	public static ValueLink textureDefaultPath;
	public static ValueInt backgroundColor;
	public static ValueInt backgroundSecondaryColor;
	public static ValueFloat backgroundDim;
	public static ValueBoolean backgroundParticles;
	public static ValueBoolean backgroundParallax;
	public static ValueBoolean backgroundCursorGlow;
	public static ValueFloat backgroundSpeed;
	public static ValueFloat backgroundIntensity;

	public static ValueBoolean chromaSkyEnabled;
	public static ValueInt chromaSkyColor;
	public static ValueBoolean chromaSkyTerrain;
	public static ValueBoolean chromaSkyModelBlocks;
	public static ValueBoolean chromaSkyClouds;
	public static ValueFloat chromaSkyBillboard;

	public static ValueInt scrollbarShadow;
	public static ValueInt scrollbarWidth;
	public static ValueFloat scrollingSensitivity;
	public static ValueFloat scrollingSensitivityHorizontal;
	public static ValueBoolean scrollingSmoothness;

	public static ValueBoolean multiskinMultiThreaded;

	public static ValueInt dynamicLightsMode;
	public static ValueBoolean dynamicLightsHeldItems;

	public static ValueString videoEncoderPath;
	public static ValueBoolean videoEncoderLog;
	public static ValueBoolean worldExportResizeWindow;
	public static ValueVideoSettings videoSettings;

	public static ValueFloat editorCameraSpeed;
	public static ValueFloat editorCameraAngleSpeed;
	public static ValueInt duration;
	public static ValueBoolean editorLoop;
	public static ValueBoolean realtimeKeyframes;
	public static ValueInt editorImportMode;
	public static ValueBoolean editorMuteRenderAudioClips;
	public static ValueBoolean editorFilmStatusIcons;
	public static ValueInt editorJump;
	public static ValueInt editorGuidesColor;
	public static ValueBoolean editorRuleOfThirds;
	public static ValueBoolean editorCenterLines;
	public static ValueBoolean editorCrosshair;
	public static ValueBoolean editorSafeMargins;
	public static ValueFloat editorSensorWidth;
	public static ValueFloat editorPassepartoutOpacity;
	public static ValueFloat editorFrameMask;
	public static ValueInt editorSafeMarginsColor;
	public static ValueInt editorDisplayTime;
	public static ValueInt editorPeriodicSave;
	/** An undo or a redo brings forward the timeline tab where the change was made; OFF keeps the tab that is in use. */
	public static ValueBoolean editorUndoFocusesTab;
	public static ValueBoolean editorHorizontalFlight;
	public static ValueBoolean editorFlightFreeLook;
	public static ValueBoolean editorRotation2;
	public static ValueBoolean editorOrbitMovementRequiresFlight;
	public static ValueBoolean editorOrbitRestrictToViewport;
	public static ValueBoolean editorOrbitSmoothTransition;
	public static ValueFloat editorOrbitTransitionDuration;
	public static ValueBoolean editorPlayerFollowsCamera;
	public static ValueEditorLayout editorLayoutSettings;
	public static ValueBoolean editorTimelineToolbar;
	public static ValueViewportToolbar editorViewportToolbar;
	public static ValueBoolean editorFilmOverlayVisible;
	public static ValueBoolean editorViewportHudVisible;
	public static ValueBoolean editorGuidesVisible;
	public static ValueTimelineToolbarDocks timelineToolbarDocks;
	public static ValueOnionSkin editorOnionSkin;
	public static ValueBoolean editorSnapToMarkers;
	public static ValueBoolean replayMarkedBonesOnly;
	public static ValueBoolean usingInMemoryClipboard;
	public static ValueBoolean editorClipPreview;
	public static ValueBoolean editorRewind;
	public static ValueBoolean editorMinutesBackup;
	public static ValueInt editorMaxBackups;
	/** Whether a film is saved also with what 3.0 can read of it. */
	public static ValueBoolean saveAsCompatible;
	public static ValueBoolean editorMergeReplayProperties;
	public static ValueBoolean editorTrackLines;
    public static ValueBoolean editorBodyPartsCollapsed;
	public static ValueInt editorTrackWidth;
    public static ValueFloat editorTrackOpacity;
	public static ValueInt keyframeDefaultShape;
	public static ValueInt keyframePreviewColor;
	public static ValueFloat keyframePreviewOpacity;
	public static ValueBoolean keyframeDefaultInterpolationEnabled;
	public static ValueKeyframeInterpolation keyframeDefaultInterpolation;
	public static ValueKeyframeInterpolation keyframeDefaultModelInterpolation;
	public static ValueKeyframeInterpolation pathDefaultInterpolation;
	public static ValueInt editorPreviewSizeMode;
	public static ValueInt editorPreviewCustomWidth;
	public static ValueInt editorPreviewCustomHeight;
	public static ValueFloat editorPreviewResolutionScale;
	public static ValueBoolean editorClipAutoName;
	public static ValueBoolean editorClipTypeLabels;
	public static ValueBoolean editorShowBlueCamera;
	public static ValueInt editorFreeViewSize;
	public static ValueString editorFreeViewShape;
	public static ValueInt editorFreeViewWidth;
	public static ValueInt editorFreeViewHeight;
	public static ValueInt editorFreeViewFps;
	public static ValueString editorCml2Migration;
	public static ValueBoolean modelDiskCache;
	public static ValueBoolean preloadModels;
	public static ValueBoolean formPreviewCache;

	public static ValueFloat recordingCountdown;
	public static ValueBoolean recordingSwipeDamage;
	public static ValueBoolean recordingOverlays;
	public static ValueInt recordingTransformOverlays;
	public static ValueInt recordingPoseOverlays;
	/** The camera of a film in the editor and while an actor is recorded. */
	public static ValueBoolean recordingCameraPreview;
	/** The same while a film plays in the world. */
	public static ValueBoolean recordingCameraPreviewPlaying;
	public static ValueInt recordingCameraPreviewFutureCount;
	public static ValueBoolean recordingAutoCaptureMobs;
	public static ValueBoolean recordingAutoCaptureProjectiles;
	public static ValueBoolean recordingAutoCaptureMobActions;
	public static ValueBoolean recordingVanillaMobPlaybackDefault;
	public static ValueBoolean recordingMobNbtForTextureMods;
	public static ValueBoolean recordingHideCapturedEntities;
	public static ValueBoolean recordingMobCaptureOnAlt;
	public static ValueBoolean recordingSoundRealDuration;
	public static ValueBoolean recordingSoundOneTickWhole;
	public static ValueMobCaptureConditions recordingMobCaptureConditions;
	/** Whether a moving world item gets a corrective clip every N ticks; off, only its spawn and its changes are recorded. */
	public static ValueBoolean recordingItemPositionCorrection;
	public static ValueInt recordingItemPositionCorrectionTicks;

	/** Actor natural limb swing and emoticon/BOBJ animations pause with the film timeline. */
	public static ValueBoolean replayActorPauseAnimations;
	public static ValueBoolean replayHud;
	public static ValueInt replayContextOptions;
	public static ValueInt replayHudPosition;
	public static ValueBoolean replayHudDisplayName;
	/** Paused actor emoticon/BOBJ forms keep looping run/walk instead of settling to idle. */
	public static ValueBoolean replayActorPausedRunInPlace;
	/** Parking the film on a swipe tick keeps repeating the actor arm swing. */
	public static ValueBoolean replayActorPausedSwipeLoop;
	/** Actor replays flash red when hit during film playback. */
	public static ValueBoolean replayActorDamageFlash;
	/** Actor replays play their damage reaction when hit during world playback. */
	public static ValueBoolean replayActorDamageAnimation;
	/** Moving the playhead before a combat death brings the actor replay back. */
	public static ValueBoolean replaySyncDeathTimeline;
	/** Non-actor replays emit sprint particles while sprinting. */
	public static ValueBoolean replaySprintParticles;
	/** Replays emit step sounds while driven by replay data. */
	public static ValueBoolean replayStepSound;
	/** Mob forms step with the sounds of their mob instead of the ones of the block. */
	public static ValueBoolean mobStepSounds;
	/** Scales the amplitude of the first person view and hand bobbing during replay playback; 1 is vanilla. */
	public static ValueFloat replayFpBobbingIntensity;
	/** Scales the speed of the first person view and hand bobbing during replay playback; 1 is vanilla. */
	public static ValueFloat replayFpBobbingFrequency;

	public static ValueBoolean renderAllModelBlocks;
	public static ValueBoolean clickModelBlocks;

	public static ValueString entitySelectorsPropertyWhitelist;

	public static ValueBoolean damageControl;

	public static ValueBoolean shaderCurvesEnabled;
	public static ValueBoolean shaderCurvesAllFloats;

	/** Master switch of the soft transparency path (deferred, sorted drawing of translucent forms). */
	public static ValueBoolean irisImprovements;
	/** Soft forms and limbs draw their back faces (ON) or cull them (OFF, cleaner colors). */
	public static ValueBoolean softTransparencyBackfaces;
	/** The No Shading toggle also applies at 100% opacity; OFF limits it to forms below 100%. */
	public static ValueBoolean noshadingOpaqueForms;
	/** Soft shadow casters are dithered in the shadow map instead of being all-or-nothing. */
	public static ValueBoolean shaderShadowDither;
	/** The most cube pieces all the soft limbs of one form may be sorted by; 0 sorts every limb as a whole. */
	public static ValueInt softSortPieces;
	public static ValueInt softTransparencyBrightness;
	public static ValueInt softTransparencyBrightnessPeak;
	/** Translucent mob forms sort their faces back to front (ON); OFF draws them twice, depth first, so only the nearest surface shows. */
	public static ValueBoolean mobFaceSorting;
	/** Translucent mob forms are sorted by pieces against the other soft forms (ON); OFF keeps the sorting inside one mob. */
	public static ValueBoolean mobPieceSorting;
	/** With a shader pack, the particle effects that brighten and are read inside each particle get an extra additive pass (ON); OFF saves that pass. */
	public static ValueBoolean particleMaskAdditivePass;

	/** Player and procedural models raise and bob the holding arm while eating or drinking; OFF matches vanilla third person. */
	public static ValueBoolean eatingArmAnimation;

	public static ValueBoolean audioWaveformVisibleInPreview;
	public static ValueBoolean audioWaveformVisibleInKeyframes;
	public static ValueInt audioWaveformDensity;
	public static ValueFloat audioWaveformWidth;
	public static ValueInt audioWaveformHeight;
	public static ValueBoolean audioWaveformFilename;
	public static ValueBoolean audioWaveformTime;
	public static ValueBoolean audioWaveformPreviewCombined;

	public static ValueString cdnUrl;
	public static ValueString cdnToken;
	public static ValueBoolean assetSyncDownload;
	public static ValueBoolean assetSyncUpload;
	public static ValueBoolean assetSyncReceive;
	public static ValueBoolean assetSyncProgressBar;
	public static ValueBoolean assetSyncProgressBarAlways;

	public static ValueBoolean assetAutoSync;
	public static ValueInt assetAutoSyncCooldownSec;
	public static ValueInt assetSendIntervalMs;
	public static ValueInt assetSendBatchKb;
	public static ValueInt assetEgressKbps;
	public static ValueInt assetUploadIntervalMs;
	public static ValueInt assetUploadBatchKb;
	public static ValueInt assetUploadKbps;
	public static ValueInt assetSyncMaxMb;

	public static ValueInt behaviorLogLimit;
	/** Cooperative recording invite response timeout in seconds. */
	public static ValueInt coopInviteSeconds;

	public static ValueBoolean devMode;
	/** Draws the no shading forms against the scene depth the shader pack rendered; OFF draws them without a depth test. */
	public static ValueBoolean postCompositeDepth;
	/** Patches the glint program of a shader pack so the glint of a model or a mob skips the texels its texture leaves transparent; read when the shaders compile. */
	public static ValueBoolean glintAlphaMaskWithPack;

	/** Neutral tint behind the low alpha surface washes and panel drop shadows. */
	private static final int NEUTRAL_SURFACE = 0x646473;

	/* The three neutral surface tones, recessed to raised. Chrome that has to stay gray
	 * regardless of the colored UI toggle reads them through neutralDarkest(), neutralDark()
	 * and neutralLight(); everything else goes through the accessors below, which swap in a
	 * factor of the primary color. Both follow the background brightness. */
	private static final int SURFACE_DARKEST = Colors.A100 | 0x111115;
	private static final int SURFACE_DARK = Colors.A100 | 0x141418;
	private static final int SURFACE_LIGHT = Colors.A100 | 0x1a1a22;

	/** Blue gray line drawn between one UI surface and the next. */
	private static final int SURFACE_OUTLINE = Colors.A100 | 0x2a2a35;

	/** How far an outline steps from its surface, and the brightness it turns around at. */
	private static final int OUTLINE_STEP = 22;
	private static final int OUTLINE_PIVOT = 128;

	/** Makes the gizmo thinner for those who never changed its thickness, and as easy to grab as it was. */
	public static void migrateGizmoThickness()
	{
		if (gizmoThinned.get())
		{
			return;
		}

		if (axesThickness.get() == 1.2F)
		{
			float before = gizmoHitbox.get() * 1.2F;

			axesThickness.reset();

			if (gizmoHitbox.get() == 1.5F)
			{
				gizmoHitbox.reset();
			}
			else
			{
				gizmoHitbox.set(Math.min(before / axesThickness.get(), 5F));
			}
		}

		gizmoThinned.set(true);
	}

	public static void migrateLegacyStencilColor()
	{
		/* The previous default had zero alpha and was never used by the shader. */
		if (stencilHighlightColor.get() == 0x00ddddff)
		{
			stencilHighlightColor.set(DEFAULT_STENCIL_HIGHLIGHT_COLOR);
		}
	}


	public static int primaryColor() {
		return primaryColor(Colors.A50);
	}

	public static int primaryColor(int alpha) {
		return primaryColor.get() | alpha;
	}

	public static int secondaryColor() {
		return secondaryColor(Colors.A50);
	}

	public static int secondaryColor(int alpha) {
		return secondaryColor.get() | alpha;
	}

	/**
	 * Color of the white ghost keyframe: the chosen color with the chosen opacity plus the
	 * blink offset the renderer passes in.
	 */
	public static int keyframePreviewHighlight(float pulse)
	{
		float alpha = Math.max(0F, Math.min(1F, keyframePreviewOpacity.get() + pulse));

		return Colors.setA(keyframePreviewColor.get() & Colors.RGB, alpha);
	}

	public static boolean isColoredUI() {
		return coloredUI != null && coloredUI.get();
	}

	public static boolean isSurfaceBlur() {
		return surfaceBlur != null && surfaceBlur.get();
	}

	public static BackgroundStyle getBackgroundStyle() {
		return backgroundStyle == null ? BackgroundStyle.AURORA : BackgroundStyle.fromIndex(backgroundStyle.get());
	}

	public static BackgroundImageFit getBackgroundImageFit() {
		return backgroundImageFit == null ? BackgroundImageFit.COVER : BackgroundImageFit.fromIndex(backgroundImageFit.get());
	}

	public static float getBackgroundDim() {
		return backgroundDim == null ? 0.35F : backgroundDim.get();
	}

	public static boolean isBackgroundParticles() {
		return backgroundParticles == null || backgroundParticles.get();
	}

	public static boolean isBackgroundParallax() {
		return backgroundParallax == null || backgroundParallax.get();
	}

	public static boolean isBackgroundCursorGlow() {
		return backgroundCursorGlow == null || backgroundCursorGlow.get();
	}

	public static float getBackgroundSpeed() {
		return backgroundSpeed == null ? 1F : backgroundSpeed.get();
	}

	public static float getBackgroundIntensity() {
		return backgroundIntensity == null ? 1F : backgroundIntensity.get();
	}

	public static int surfaceAlpha() {
		return Colors.A100;
	}

	/**
	 * Tint for the drop shadows cast by floating panels, rather than for the surfaces
	 * themselves. Neutral gray unless the colored UI is enabled.
	 */
	public static int surfaceColor() {
		return isColoredUI() ? primaryColor.get() : NEUTRAL_SURFACE;
	}

	/**
	 * The faint tint layered on top of a surface. Fully transparent while the colored UI
	 * is off, so the tone underneath shows through at exactly its declared value.
	 */
	public static int surfaceWash(int alpha) {
		return isColoredUI() ? primaryColor.get() | alpha : 0;
	}

	/**
	 * The factor only applies once the colored UI is on. Keep these low: a surface is meant
	 * to read as dark chrome with a hint of the primary color in it, not as a colored panel.
	 */
	public static int surfaceTone(int neutral, float factor) {
		return applyBackgroundBrightness(rawSurfaceTone(neutral, factor));
	}

	private static int rawSurfaceTone(int neutral, float factor) {
		return isColoredUI() ? (Colors.mulRGB(primaryColor.get() | Colors.A100, factor)) : (neutral | Colors.A100);
	}

	/** Moves a surface tone toward black or white by the background brightness setting. */
	public static int applyBackgroundBrightness(int color) {
		return Colors.shade(color, backgroundBrightness == null ? 1F : backgroundBrightness.get());
	}

	/** Recessed neutral tone, the gray chrome keeps whatever the colored UI says. */
	public static int neutralDarkest() {
		return applyBackgroundBrightness(SURFACE_DARKEST);
	}

	public static int neutralDark() {
		return applyBackgroundBrightness(SURFACE_DARK);
	}

	public static int neutralLight() {
		return applyBackgroundBrightness(SURFACE_LIGHT);
	}

	/** Middle surface tone, for panel bodies, sidebars and floating panels. #141418 when neutral. */
	public static int surfaceDark() {
		return surfaceTone(SURFACE_DARK, 0.10F);
	}

	/** Most raised surface tone, for the working areas nested inside those panels. #1a1a22 when neutral. */
	public static int surfaceLight() {
		return surfaceTone(SURFACE_LIGHT, 0.20F);
	}

	/** Recessed ground for lists and panes nested inside a window. Keep fully opaque to avoid double-stacking */
	public static int surfaceRecessed() {
		int rgb = isColoredUI() ? (Colors.mulRGB(primaryColor.get(), 0.07F) & Colors.RGB) : (SURFACE_DARKEST & Colors.RGB);

		return applyBackgroundBrightness(Colors.A100 | rgb);
	}

	/** Outline separating surfaces, so they read as distinct panes rather than one slab. */
	public static int surfaceOutline() {
		return rawSurfaceTone(SURFACE_OUTLINE, 0.35F);
	}

	/**
	 * The outline for a given surface, a fixed step away from it rather than one colour
	 * for everything. A single outline tone glares against the darkest surfaces and
	 * disappears into the lightest; stepping from the surface itself keeps the same
	 * contrast wherever it is drawn.
	 *
	 * <p>The step goes up from a dark surface and down from a light one, so an outline
	 * stays visible on both instead of running out of headroom at either end.</p>
	 */
	public static int outlineFor(int surface) {
		if ((surface & Colors.A100) == 0 || ((surface >>> 24) & 0xff) < 0x80) {
			surface = surfaceRecessed();
		}

		int r = (surface >> 16) & 0xff;
		int g = (surface >> 8) & 0xff;
		int b = surface & 0xff;
		int step = (r * 30 + g * 59 + b * 11) / 100 > OUTLINE_PIVOT ? -OUTLINE_STEP : OUTLINE_STEP;

		return Colors.A100 | (clampByte(r + step) << 16) | (clampByte(g + step) << 8) | clampByte(b + step);
	}

	private static int clampByte(int value) {
		return value < 0 ? 0 : (value > 0xff ? 0xff : value);
	}

	public static int getDefaultDuration() {
		return duration == null ? 30 : duration.get();
	}

	public static float getFov() {
		return BBSSettings.fov == null ? MathUtils.toRad(50) : MathUtils.toRad(BBSSettings.fov.get());
	}

	/**
	 * Returns the user-configured default shape for newly created keyframes. Falls back to
	 * {@link KeyframeShape#SQUARE} before settings are registered or if the stored ordinal
	 * is out of range (e.g. after the enum shrinks in a future version).
	 */
	public static KeyframeShape getDefaultKeyframeShape() {
		if (keyframeDefaultShape == null) {
			return KeyframeShape.SQUARE;
		}

		int index = keyframeDefaultShape.get();
		KeyframeShape[] values = KeyframeShape.values();

		return index >= 0 && index < values.length ? values[index] : KeyframeShape.SQUARE;
	}

	public static boolean shouldApplyDefaultKeyframeInterpolation()
	{
		return keyframeDefaultInterpolationEnabled != null && keyframeDefaultInterpolationEnabled.get();
	}

	public static IInterp getDefaultKeyframeInterpolation()
	{
		return keyframeDefaultInterpolation == null ? Interpolations.LINEAR : keyframeDefaultInterpolation.getInterpolation();
	}

	/** The default of a new key of the track: the keys of a form property have their own, the rest (replay) use the general one. */
	public static IInterp getDefaultKeyframeInterpolation(KeyframeChannel<?> channel)
	{
		if (channel != null && channel.isModel() && keyframeDefaultModelInterpolation != null)
		{
			return keyframeDefaultModelInterpolation.getInterpolation();
		}

		return getDefaultKeyframeInterpolation();
	}

	/** The interpolation a new Path clip starts with, for its points and its angles. */
	public static IInterp getDefaultPathInterpolation()
	{
		return pathDefaultInterpolation == null ? Interpolations.HERMITE : pathDefaultInterpolation.getInterpolation();
	}

	public static void register(SettingsBuilder builder) {
		HashSet<String> defaultFilters = new HashSet<>();

		defaultFilters.add("item_off_hand");
		defaultFilters.add("item_head");
		defaultFilters.add("item_chest");
		defaultFilters.add("item_legs");
		defaultFilters.add("item_feet");
		defaultFilters.add("vX");
		defaultFilters.add("vY");
		defaultFilters.add("vZ");
		defaultFilters.add("grounded");
		defaultFilters.add("stick_rx");
		defaultFilters.add("stick_ry");
		defaultFilters.add("trigger_l");
		defaultFilters.add("trigger_r");
		defaultFilters.add("extra1_x");
		defaultFilters.add("extra1_y");
		defaultFilters.add("extra2_x");
		defaultFilters.add("extra2_y");

		builder.category("appearance");
		builder.register(language = new ValueLanguage("language"));
		welcomeShown = builder.getBoolean("welcome_shown", false);
		welcomeShown.invisible();
		lastViewMosaic = builder.getBoolean("last_view_mosaic", true);
		lastViewMosaic.invisible();
		filmLayoutPresetsSeeded = builder.getBoolean("film_layout_presets_seeded", false);
		filmLayoutPresetsSeeded.invisible();
		/* Off until the player asks for it: it talks to the Discord app on the computer */
		discordPresence = builder.getBoolean("discord_presence", false);
		discordApplicationId = builder.getString("discord_application_id", "");
		/* Only matters while the presence is on */
		discordShowFilmName = builder.getBoolean("discord_show_film_name", true);
		primaryColor = builder.getInt("primary_color", 0xe08820).color();
		secondaryColor = builder.getInt("secondary_color", 0x7209b7).color();
		coloredUI = builder.getBoolean("colored_ui", false);
		backgroundBrightness = builder.getFloat("background_brightness", 1F, 0.5F, 1.5F);
		surfaceBlur = builder.getBoolean("surface_blur", true);
		uiAnimations = builder.getBoolean("ui_animations", true);
		confirmWindowClose = builder.getBoolean("confirm_window_close", true);

		/* Legacy Settings dimensions remain the fallback until shared geometry is saved. */
		settingsWindowWidth = builder.getInt("settings_window_width", 600, 320, 4096);
		settingsWindowHeight = builder.getInt("settings_window_height", 370, 200, 4096);
		settingsWindowWidth.invisible();
		settingsWindowHeight.invisible();
		overlayLayouts = new ValueOverlayLayouts("overlay_layouts");
		overlayLayouts.invisible();
		builder.register(overlayLayouts);

		/* Trail of projects most recently opened, newest first, as "type:id" entries */
		recentProjects = builder.getString("recent_projects", "");
		recentProjects.invisible();
		mineimatorFolder = builder.getString("mineimator_folder", "");
		mineimatorFolder.invisible();
		unlockedEasterEggs = builder.getString("unlocked_easter_eggs", "");
		unlockedEasterEggs.invisible();
        readNews = new ValueStringKeys("read_news");
        readNews.invisible();
        builder.register(readNews);
        shownPriorityAnnouncements = new ValueStringKeys("shown_priority_announcements");
        shownPriorityAnnouncements.invisible();
        builder.register(shownPriorityAnnouncements);
        favoriteStructures = new ValueStringKeys("favorite_structures");
        favoriteStructures.invisible();
        builder.register(favoriteStructures);
        favoriteVideos = new ValueStringKeys("favorite_videos");
        favoriteVideos.invisible();
        builder.register(favoriteVideos);
        favoriteModels = new ValueStringKeys("favorite_models");
        favoriteModels.invisible();
        builder.register(favoriteModels);
        favoriteFonts = new ValueStringKeys("favorite_fonts");
        favoriteFonts.invisible();
        builder.register(favoriteFonts);
        favoriteBiomes = new ValueStringKeys("favorite_biomes");
        favoriteBiomes.invisible();
        builder.register(favoriteBiomes);
        favoriteModelForms = new ValueStringKeys("favorite_model_forms");
        favoriteModelForms.invisible();
        builder.register(favoriteModelForms);
        favoritePoses = new ValueStringKeys("favorite_poses");
        favoritePoses.invisible();
        builder.register(favoritePoses);
        poseCategories = new ValueStringKeys("pose_categories");
        poseCategories.invisible();
        builder.register(poseCategories);
        favoritePresets = new ValueStringKeys("favorite_presets");
        favoritePresets.invisible();
        builder.register(favoritePresets);
        favoriteItems = new ValueStringKeys("favorite_items");
        favoriteItems.invisible();
        builder.register(favoriteItems);
        favoriteBlocks = new ValueStringKeys("favorite_blocks");
        favoriteBlocks.invisible();
        builder.register(favoriteBlocks);
        favoriteParticles = new ValueStringKeys("favorite_particles");
        favoriteParticles.invisible();
        builder.register(favoriteParticles);
        favoriteInterpolations = new ValueStringKeys("favorite_interpolations");
        favoriteInterpolations.invisible();
        builder.register(favoriteInterpolations);
        texturePins = new ValueList<ValueLink>("texture_pins")
        {
            @Override
            protected ValueLink create(String id)
            {
                return new ValueLink(id, null);
            }
        };
        texturePins.invisible();
        builder.register(texturePins);
        texturePinsMigrated = builder.getBoolean("texture_pins_migrated", false);
        texturePinsMigrated.invisible();
        textureBrowser = new TextureBrowserPreferences();
        textureBrowser.invisible();
        builder.register(textureBrowser);
		enableTrackpadIncrements = builder.getBoolean("trackpad_increments", true);
		enableTrackpadScrolling = builder.getBoolean("trackpad_scrolling", true);
		userIntefaceScale = builder.getFloat("ui_scale", 2F, 0F, 4F);
		tooltipStyle = builder.getInt("tooltip_style", 1);
		taskBarPosition = builder.getInt("task_bar_position", 0, 0, 3);
		fov = builder.getFloat("fov", 40, 0, 180);
		hsvColorPicker = builder.getBoolean("hsv_color_picker", true);
		forceQwerty = builder.getBoolean("force_qwerty", false);
		touchMode = builder.getBoolean("touch_mode", false);
		gamepadMode = builder.getBoolean("gamepad_mode", false);
		previewEquipment = builder.getBoolean("preview_equipment", true);
		uiFont = builder.getString("ui_font", "");
		uiFontSize = builder.getFloat("ui_font_size", 1F, 0.25F, 4F);
		worldGammaOverride = builder.getBoolean("world_gamma_override", false);
		worldGammaPercent = builder.getDouble("world_gamma_percent", 100D, 0D, 1500D);
		worldSunPathRotation = builder.getFloat("world_sun_path_rotation", 0F, -180F, 180F);
		modelPreviewMode = builder.getInt("model_preview_mode", MODEL_PREVIEW_CLASSIC, MODEL_PREVIEW_CLASSIC, MODEL_PREVIEW_OPTIMIZED);
		applyModelBoneFilters = builder.getBoolean("apply_model_bone_filters", true);
        poseBoneMarks = new ValueBoneMarks("pose_bone_marks");
        poseBoneMarks.invisible();
        builder.register(poseBoneMarks);
        poseBonesFilterMarked = builder.getBoolean("pose_bones_filter_marked", false);
        poseBonesFilterMarked.invisible();
		uniformScale = builder.getBoolean("uniform_scale", false);
		morphingAutoMorph = builder.getBoolean("auto_morph", true);
		clickSound = builder.getBoolean("click_sound", true);
		autoSpectatorInEditors = builder.getBoolean("auto_spectator_in_editors", true);
		editorTrackLines = builder.getBoolean("track_lines", true);
        editorBodyPartsCollapsed = builder.getBoolean("body_parts_collapsed", false);
		editorTrackWidth = builder.getInt("track_width", 2, 1, 10);
        editorTrackOpacity = builder.getFloat("track_opacity", 0.65F, 0F, 1F);
		keyframeDefaultShape = builder.getInt("keyframe_default_shape", 0, 0, KeyframeShape.values().length - 1);
		keyframePreviewColor = builder.getInt("keyframe_preview_color", Colors.RGB).color();
		keyframePreviewOpacity = builder.getFloat("keyframe_preview_opacity", 0.5F, 0F, 1F);
		textureDefaultPath = builder.getRL("texture_default_path", null);
		keyframeDefaultInterpolationEnabled = builder.getBoolean("keyframe_default_interpolation_enabled", false);
		keyframeDefaultInterpolation = new ValueKeyframeInterpolation("keyframe_default_interpolation", 0);
		builder.register(keyframeDefaultInterpolation);
		keyframeDefaultModelInterpolation = new ValueKeyframeInterpolation("keyframe_default_model_interpolation", 0);
		builder.register(keyframeDefaultModelInterpolation);
		pathDefaultInterpolation = new ValueKeyframeInterpolation("path_default_interpolation", ValueKeyframeInterpolation.indexOf(Interpolations.HERMITE));
		builder.register(pathDefaultInterpolation);
		favoriteColors = new ValueColors("favorite_colors");
		recentColors = new ValueColors("recent_colors");
		disabledSheets = new ValueStringKeys("disabled_sheets");
		disabledSheets.set(defaultFilters);
		builder.register(favoriteColors);
		builder.register(recentColors);
		builder.register(disabledSheets);
		editorClipAutoName = builder.getBoolean("clip_auto_name", true);
		editorClipTypeLabels = builder.getBoolean("clip_type_labels", false);

		builder.category("gizmos");
		builder.register(ikDebug = new ValueIKDebug("ik_debug"));
		builder.register(physicsDebug = new ValuePhysicsDebug("physics_debug"));
		gizmos = builder.getBoolean("gizmos", true);
		gizmosWorldRendering = builder.getBoolean("gizmos_world_rendering", true);
		/* The scale is the one of BBS CML 2.2. The thickness is between BBS 2 and BBS FS, and the hitbox makes up for it. */
		axesScale = builder.getFloat("axes_scale", 1.5F, 0F, 10F);
		axesThickness = builder.getFloat("axes_thickness", 0.7F, 0.25F, 6F);
		gizmoThinned = builder.getBoolean("gizmo_thinned", false);
		gizmoThinned.invisible();
		gizmoHitbox = builder.getFloat("gizmo_hitbox", 2.6F, 0.25F, 5F);
		gizmoPlaneSize = builder.getFloat("gizmo_plane_size", 2F, 0.25F, 3F);
		gizmoOpacity = builder.getFloat("gizmo_opacity", 1F, 0.05F, 1F);
		gizmoHoverTolerance = builder.getInt("gizmo_hover_tolerance", 4, 0, 40);
		gizmoKeepScreenSize = builder.getBoolean("gizmo_keep_screen_size", true);
		gizmoKeepScreenSizeMin = builder.getFloat("gizmo_keep_screen_size_min", 0.5F, 0F, 10F);
		gizmoFlipAxes = builder.getBoolean("gizmo_flip_axes", true);
		disablePivotTransform = builder.getBoolean("disable_pivot_transform", false);
		gizmoYAxisHorizontal = builder.getBoolean("gizmo_y_axis_horizontal", true);
		gizmoShowTranslate = builder.getBoolean("gizmo_show_translate", true);
		gizmoShowScale = builder.getBoolean("gizmo_show_scale", true);
		gizmoShowRotate = builder.getBoolean("gizmo_show_rotate", true);
		gizmoShowViewRotate = builder.getBoolean("gizmo_show_view_rotate", true);
		gizmoShowSphere = builder.getBoolean("gizmo_show_sphere", true);
		gizmoTrackballScale = builder.getInt("gizmo_trackball_scale", 1, 1, 5);
		gizmoStyle = builder.getInt("gizmo_style", 0, 0, 2);
		gizmoFullRotationRings = builder.getBoolean("gizmo_full_rotation_rings", false);
		gizmoGuideLength = builder.getFloat("gizmo_guide_length", 2F, 0.1F, 10F);
		gizmoGuideThickness = builder.getFloat("gizmo_guide_thickness", 2F, 0.1F, 10F);
		gizmoGuideOpacity = builder.getFloat("gizmo_guide_opacity", 0.35F, 0.05F, 1F);
		/* Default Combined (3) keeps pre-mode 3.0 all-handles UX; 2.2 used Translate (0). */
		gizmoDefaultMode = builder.getInt("gizmo_default_mode", 3, 0, 4);
		gizmoDirectDrag = builder.getBoolean("gizmo_direct_drag", true);
		gizmoTranslateSpeed = builder.getInt("gizmo_translate_speed", 5, 1, 20);
		builder.register(editorGizmoToolbar = new ValueGizmoToolbar("gizmo_toolbar"));
		/* 2.2 starts horizontal; 3.0 keeps its column unless asked */
		editorGizmoToolbarHorizontal = builder.getBoolean("gizmo_toolbar_horizontal", false);
		editorScreenClipGizmo = builder.getBoolean("screen_clip_gizmo", true);
		editorPathSurfaces = builder.getBoolean("path_surfaces", true);
		editorPathSurfaces.invisible();
		builder.register(editorFormGizmoToolbar = new ValueFormEditorGizmoToolbar("form_gizmo_toolbar"));
		hideInactiveHandles = builder.getBoolean("gizmo_hide_inactive_handles", true);
		rotate3dSphereMode = builder.getInt("rotate_3d_sphere_mode", 0, 0, 1);
		trackballSensitivity = builder.getFloat("trackball_sensitivity", 1F, 0.05F, 5F);
		stencilHighlightColor = builder.getInt("stencil_highlight_color", DEFAULT_STENCIL_HIGHLIGHT_COLOR).colorAlpha();
		modelPickingColor = builder.getInt("model_picking_color", 0x800080ff).colorAlpha();
		modelAltPickingColor = builder.getInt("model_alt_picking_color", 0x80ffff00).colorAlpha();
		modelAltPickingMultipleColors = builder.getBoolean("model_alt_picking_multiple_colors", true);
		snapTranslate = builder.getFloat("snap_translate", 1F, 0.001F, 100F);
		snapRotate = builder.getFloat("snap_rotate", 5F, 0.001F, 90F);
		snapScale = builder.getFloat("snap_scale", 0.1F, 0.001F, 10F);
		transformSpace = builder.getInt("transform_space", 3);
		transformSpace.invisible();
		posePreKeyframes = builder.getBoolean("pose_pre_keyframes", true);
		poseMirrorEdit = builder.getBoolean("pose_mirror_edit", false);
		poseMirrorEdit.invisible();
		poseAlternateInvert = builder.getBoolean("pose_alternate_invert", false);
		poseAlternateInvert.invisible();
		transformLocalDefault = builder.getBoolean("transform_local_default", false);
		transformLocalDefault.invisible();

		builder.category("tutorials");
		enableCursorRendering = builder.getBoolean("cursor", false);
		enableMouseButtonRendering = builder.getBoolean("mouse_buttons", false);
		enableKeystrokeRendering = builder.getBoolean("keystrokes", false);
		keystrokeOffset = builder.getInt("keystrokes_offset", 10, 0, 20);
		keystrokeMode = builder.getInt("keystrokes_position", 1);

		builder.category("background");
		backgroundStyle = builder.getInt("style", 0, 0, 5);
		backgroundColor = builder.getInt("color", Colors.A100 | 0x0c0d12).colorAlpha();
		backgroundSecondaryColor = builder.getInt("secondary_color", 0x1b2338).color();
		backgroundDim = builder.getFloat("dim", 0.35F, 0F, 0.95F);
		backgroundImage = builder.getRL("image", Link.assets("textures/banners/Home.png"));
		backgroundImageFit = builder.getInt("image_fit", 0, 0, 3);
		backgroundParticles = builder.getBoolean("particles", true);
		backgroundParallax = builder.getBoolean("parallax", true);
		backgroundCursorGlow = builder.getBoolean("cursor_glow", true);
		backgroundSpeed = builder.getFloat("speed", 1F, 0F, 2F);
		backgroundIntensity = builder.getFloat("intensity", 1F, 0F, 1.5F);

		builder.category("chroma_sky");
		chromaSkyEnabled = builder.getBoolean("enabled", false);
		chromaSkyColor = builder.getInt("color", Colors.A75).color();
		chromaSkyTerrain = builder.getBoolean("terrain", true);
		chromaSkyModelBlocks = builder.getBoolean("model_blocks", false);
		chromaSkyClouds = builder.getBoolean("clouds", true);
		chromaSkyBillboard = builder.getFloat("billboard", 0F, 0F, 256F);

		builder.category("scrollbars");
		scrollbarShadow = builder.getInt("shadow", Colors.A50).colorAlpha();
		scrollbarWidth = builder.getInt("width", 4, 2, 10);
		scrollingSensitivity = builder.getFloat("sensitivity", 1F, 0F, 10F);
		scrollingSensitivityHorizontal = builder.getFloat("sensitivity_horizontal", 1F, 0F, 10F);
		scrollingSmoothness = builder.getBoolean("smoothness", true);

		builder.category("multiskin");
		multiskinMultiThreaded = builder.getBoolean("multithreaded", true);

		builder.category("video");
		videoEncoderPath = builder.getString("encoder_path", "ffmpeg");
		videoEncoderLog = builder.getBoolean("log", true);
		worldExportResizeWindow = builder.getBoolean("world_export_resize_window", false);
		builder.register(videoSettings = new ValueVideoSettings("settings"));

		builder.category("compatibility");
		saveAsCompatible = builder.getBoolean("save_as_compatible", false);

		/* Camera editor */
		builder.category("editor");
		editorCameraSpeed = builder.getFloat("speed", 1F, 0.1F, 100F);
		editorCameraAngleSpeed = builder.getFloat("angle_speed", 1F, 0.1F, 100F);
		duration = builder.getInt("duration", 30, 1, 1000);
		editorJump = builder.getInt("jump", 5, 1, 1000);
		editorLoop = builder.getBoolean("loop", false);
		realtimeKeyframes = builder.getBoolean("realtime_keyframes", false);
		usingInMemoryClipboard = builder.getBoolean("using_in_memory_clipboard", false);
		editorImportMode = builder.getInt("import_mode", 0, 0, 1);
		editorMuteRenderAudioClips = builder.getBoolean("mute_render_audio_clips", false);
		editorFilmStatusIcons = builder.getBoolean("film_status_icons", true);
		editorGuidesColor = builder.getInt("guides_color", 0xcccc0000).colorAlpha();
		editorRuleOfThirds = builder.getBoolean("rule_of_thirds", false);
		editorCenterLines = builder.getBoolean("center_lines", false);
		editorCrosshair = builder.getBoolean("crosshair", false);
		editorSafeMargins = builder.getBoolean("safe_margins", false);
		editorSafeMarginsColor = builder.getInt("safe_margins_color", 0xcccc0000).colorAlpha();
		editorSensorWidth = builder.getFloat("sensor_width", CameraLens.DEFAULT_SENSOR, 1F, 100F);
		editorPassepartoutOpacity = builder.getFloat("passepartout_opacity", 0.5F, 0F, 1F);
		editorFrameMask = builder.getFloat("frame_mask", 0F, 0F, 10F);
		editorFrameMask.invisible();
		editorDisplayTime = builder.getInt("display_time", 0, 0, 2);
		editorPeriodicSave = builder.getInt("periodic_save", 60, 0, 3600);
		editorHorizontalFlight = builder.getBoolean("horizontal_flight", false);
		editorFlightFreeLook = builder.getBoolean("flight_free_look", false);
		editorRotation2 = builder.getBoolean("rotation_2", false);
		editorOrbitMovementRequiresFlight = builder.getBoolean("orbit_movement_requires_flight", true);
		editorOrbitRestrictToViewport = builder.getBoolean("orbit_restrict_to_viewport", false);
		editorOrbitSmoothTransition = builder.getBoolean("orbit_smooth_transition", false);
		editorOrbitTransitionDuration = builder.getFloat("orbit_transition_duration", 1.25F, 0.1F, 10F);
		editorPlayerFollowsCamera = builder.getBoolean("player_follows_camera", false);
		builder.register(editorLayoutSettings = new ValueEditorLayout("layout"));
		builder.register(editorOnionSkin = new ValueOnionSkin("onion_skin"));
		builder.register(editorViewportToolbar = new ValueViewportToolbar("viewport_toolbar"));
		editorFilmOverlayVisible = builder.getBoolean("film_overlay_visible", true);
		editorFilmOverlayVisible.invisible();
		editorViewportHudVisible = builder.getBoolean("viewport_hud_visible", true);
		editorViewportHudVisible.invisible();
		editorGuidesVisible = builder.getBoolean("guides_visible", true);
		editorGuidesVisible.invisible();
		editorSnapToMarkers = builder.getBoolean("snap_to_markers", false);
		editorClipPreview = builder.getBoolean("clip_preview", true);
		editorRewind = builder.getBoolean("rewind", true);
		editorMinutesBackup = builder.getBoolean("minutes_backup", true);
		editorMaxBackups = builder.getInt("max_backups", 20, 0, 500);
		editorMergeReplayProperties = builder.getBoolean("merge_replay_properties", false);
		editorUndoFocusesTab = builder.getBoolean("undo_focuses_tab", true);
		editorPreviewSizeMode = builder.getInt("preview_size_mode", 0, 0, 2);
		editorPreviewCustomWidth = builder.getInt("preview_custom_width", 1280, 2, 16384);
		editorPreviewCustomHeight = builder.getInt("preview_custom_height", 720, 2, 16384);
		editorPreviewResolutionScale = builder.getFloat("preview_resolution_scale", 2F, 1F, 3F);
		editorShowBlueCamera = builder.getBoolean("show_blue_camera", false);
		editorShowBlueCamera.invisible();
		editorFreeViewSize = builder.getInt("free_view_size", 640, 160, 1280);
		editorFreeViewSize.invisible();
		editorFreeViewShape = builder.getString("free_view_shape", "16:9");
		editorFreeViewShape.invisible();
		editorFreeViewWidth = builder.getInt("free_view_width", 1280, 160, 3840);
		editorFreeViewWidth.invisible();
		editorFreeViewHeight = builder.getInt("free_view_height", 720, 90, 3840);
		editorFreeViewHeight.invisible();
		editorFreeViewFps = builder.getInt("free_view_fps", 30, 1, 60);
		editorFreeViewFps.invisible();
		editorCml2Migration = builder.getString("cml2_migration", "");
		modelDiskCache = builder.getBoolean("model_disk_cache", true);
		preloadModels = builder.getBoolean("preload_models", true);
		formPreviewCache = builder.getBoolean("form_preview_cache", true);

		builder.category("recording");
		recordingCountdown = builder.getFloat("countdown", 1.5F, 0F, 30F);
		recordingSwipeDamage = builder.getBoolean("swipe_damage", false);
		recordingOverlays = builder.getBoolean("overlays", true);
		recordingTransformOverlays = builder.getInt("transform_overlays", 0, 0, 42);
		recordingPoseOverlays = builder.getInt("pose_overlays", 0, 0, 42);
		recordingCameraPreview = builder.getBoolean("camera_preview", true);
		recordingCameraPreviewPlaying = builder.getBoolean("camera_preview_playing", false);
		recordingCameraPreviewFutureCount = builder.getInt("camera_preview_future_count", 3, 1, 8);
		recordingItemPositionCorrection = builder.getBoolean("item_position_correction", false);
		recordingItemPositionCorrectionTicks = builder.getInt("item_position_correction_ticks", 10, 2, 200);
		eatingArmAnimation = builder.getBoolean("eating_arm_animation", false);
		recordingAutoCaptureMobs = builder.getBoolean("auto_capture_mobs", true);
		recordingAutoCaptureProjectiles = builder.getBoolean("auto_capture_projectiles", true);
		recordingAutoCaptureMobActions = builder.getBoolean("auto_capture_mob_actions", true);
		recordingVanillaMobPlaybackDefault = builder.getBoolean("vanilla_mob_playback_default", false);
		recordingMobNbtForTextureMods = builder.getBoolean("mob_nbt_texture_mods", true);
		recordingHideCapturedEntities = builder.getBoolean("hide_captured_entities", true);
		recordingMobCaptureOnAlt = builder.getBoolean("mob_capture_on_alt", false);
		recordingSoundRealDuration = builder.getBoolean("sound_real_duration", true);
		recordingSoundOneTickWhole = builder.getBoolean("sound_one_tick_whole", false);
		recordingMobCaptureConditions = new ValueMobCaptureConditions("mob_capture_conditions");
		builder.register(recordingMobCaptureConditions);
		recordingMobCaptureConditions.invisible();

		builder.category(ModifiersConstants.SETTINGS_CATEGORY);
		modifiersEnabled = builder.getBoolean(ModifiersConstants.SETTINGS_ENABLED_KEY, ModifiersConstants.FEATURE_ENABLED_DEFAULT);
		constraintsEnabled = builder.getBoolean(ModifiersConstants.SETTINGS_CONSTRAINTS_ENABLED_KEY, true);
		modifiersRemoveFolderDeletesModifiers = builder.getBoolean("remove_folder_deletes_modifiers", true);
		modifiersShowCompanionTracks = builder.getBoolean(ModifiersConstants.SETTINGS_SHOW_COMPANION_TRACKS_KEY, true);
		modifiersAutoFoldCompanionGroups = builder.getBoolean(ModifiersConstants.SETTINGS_AUTO_FOLD_COMPANION_GROUPS_KEY, true);
		modifiersShowFormTreeThumbnails = builder.getBoolean(ModifiersConstants.SETTINGS_SHOW_FORM_TREE_THUMBNAILS_KEY, true);
		modifiersCompactPicker = builder.getBoolean(ModifiersConstants.SETTINGS_COMPACT_PICKER_KEY, true);
		modifiersCompactPickerLetters = builder.getInt("compact_picker_letters", 2, 0, 16);
		modifiersInspectorTitleOnTop = builder.getBoolean("inspector_title_on_top", true);
		modifiersParentInspectorOnTracks = builder.getBoolean("parent_inspector_on_tracks", false);
		glintFollowPlayerOptions = builder.getBoolean("glint_follow_player_options", true);
		modifiersGeometryMinWeight = builder.getFloat("geometry_min_weight", 0.05F, 0F, 1F);
		modifiersGeometryMaxVertices = builder.getInt("geometry_max_vertices", 100000, 0, 4000000);
		modifiersGeometryDetail = builder.getFloat("geometry_detail", 1F, 0.125F, 8F);
		colorEffectLimit = builder.getInt("color_effect_limit", 4, 4, 16);
		arrayMaxCopies = builder.getInt("array_max_copies", 1000, 1, Integer.MAX_VALUE);
		outlineClipRects = builder.getInt("outline_clip_rects", 1024, 1, 65536);
		outlineStructureFaces = builder.getInt("outline_structure_faces", 50000, 1, 1000000);
		outlineStructureBlockEntities = builder.getInt("outline_structure_block_entities", 6400, 0, 65536);
		outlineFaintAfterFrame = builder.getBoolean("outline_faint_after_frame", false);
		framebufferEmission = builder.getBoolean("framebuffer_emission", true);
		framebufferPbrFormatFallback = builder.getInt("framebuffer_pbr_format_fallback", 0, 0, 1);

		builder.category("timeline_toolbar");
		editorTimelineToolbar = builder.getBoolean("enabled", true);
		builder.register(timelineToolbarDocks = new ValueTimelineToolbarDocks("docks"));
		timelineToolbarDocks.invisible();

		builder.category("variables");
		variablesRemoveGroupDeletesVariables = builder.getBoolean("remove_group_deletes_variables", true);

		builder.category("replays");
		replayActorPauseAnimations = builder.getBoolean("actor_pause_animations", true);
		replayHud = builder.getBoolean("replay_hud", false);
		replayContextOptions = builder.getInt("compacted_options", 0, 0, 2);
		replayHudPosition = builder.getInt("replay_hud_position", 0, 0, 3);
		replayHudDisplayName = builder.getBoolean("replay_hud_display_name", true);
		blockPickerDefaultMode = builder.getInt("block_picker_default_mode", 0, 0, 1);
		presetsGridPanel = builder.getBoolean("presets_grid_panel", false);
		presetsGridTrackers = builder.getBoolean("presets_grid_trackers", true);
		presetsGridTrackers.invisible();
		presetsGridCellSize = builder.getInt("presets_grid_cell_size", 1, 0, 3);
		presetsGridCellSize.invisible();
		fluidRealisticModelInteraction = builder.getBoolean("fluid_realistic_model_interaction", false);
		replayActorPausedRunInPlace = builder.getBoolean("actor_paused_run_in_place", false);
		replayActorPausedSwipeLoop = builder.getBoolean("actor_paused_swipe_loop", false);
		replayActorDamageFlash = builder.getBoolean("actor_damage_flash", true);
		replayActorDamageAnimation = builder.getBoolean("actor_damage_animation", true);
		replaySyncDeathTimeline = builder.getBoolean("sync_death_timeline", true);
		replayMarkedBonesOnly = builder.getBoolean("replay_marked_bones_only", false);
		replaySprintParticles = builder.getBoolean("replay_sprint_particles", true);
		replayStepSound = builder.getBoolean("replay_step_sound", true);
		mobStepSounds = builder.getBoolean("mob_step_sounds", true);
		replayFpBobbingIntensity = builder.getFloat("replay_fp_bobbing_intensity", 1F, 0F, 2F);
		replayFpBobbingFrequency = builder.getFloat("replay_fp_bobbing_frequency", 1F, 0F, 3F);

		builder.category("structure_picker");
		structurePickerReach = builder.getInt("reach", 50, 1, 300);
		structurePickerReachExtended = builder.getInt("reach_extended", 200, 1, 300);

		builder.category("model_blocks");
		renderAllModelBlocks = builder.getBoolean("render_all", true);
		clickModelBlocks = builder.getBoolean("click", true);
		modelBlockCategoriesPanelEnabled = builder.getBoolean("categories_panel_enabled", false);
		modelBlockAnimationStateDistance = builder.getFloat("distance", 64F, 1F, 512F);
		modelBlockPanelLayout = builder.getString("panel_layout", "");
		modelBlockPanelLayout.invisible();

		builder.category("entity_selectors");
		entitySelectorsPropertyWhitelist = builder.getString("whitelist", "CustomName,Name");

		builder.category("dc");
		damageControl = builder.getBoolean("enabled", true);

		builder.category("shader_curves");
		shaderCurvesEnabled = builder.getBoolean("enabled", true);
		shaderCurvesAllFloats = builder.getBoolean("all_floats", true);

		builder.category("dynamic_lights");
		dynamicLightsMode = builder.getInt("mode", 2, 0, 3);
		dynamicLightsHeldItems = builder.getBoolean("held_items", true);

		builder.category("iris_improvements");
		irisImprovements = builder.getBoolean("enabled", true);
		softTransparencyBackfaces = builder.getBoolean("soft_transparency_backfaces", true);
		noshadingOpaqueForms = builder.getBoolean("noshading_opaque_forms", true);
		shaderShadowDither = builder.getBoolean("shader_shadow_dither", true);
		softSortPieces = builder.getInt("soft_sort_pieces", 1024, 0, 8192);
		softTransparencyBrightness = builder.getInt("soft_transparency_brightness", 0, 0, 100);
		softTransparencyBrightnessPeak = builder.getInt("soft_transparency_brightness_peak", 250, 150, 1000);
		mobFaceSorting = builder.getBoolean("mob_face_sorting", true);
		mobPieceSorting = builder.getBoolean("mob_piece_sorting", true);
		particleMaskAdditivePass = builder.getBoolean("particle_mask_additive_pass", true);

		builder.category("audio");
		audioWaveformVisibleInPreview = builder.getBoolean("waveform_visible_preview", true);
		audioWaveformVisibleInKeyframes = builder.getBoolean("waveform_visible_keyframes", true);
		audioWaveformDensity = builder.getInt("waveform_density", 20, 10, 100);
		audioWaveformWidth = builder.getFloat("waveform_width", 0.8F, 0F, 1F);
		audioWaveformHeight = builder.getInt("waveform_height", 24, 10, 40);
		audioWaveformFilename = builder.getBoolean("waveform_filename", false);
		audioWaveformTime = builder.getBoolean("waveform_time", false);
		audioWaveformPreviewCombined = builder.getBoolean("waveform_preview_combined", false);

		builder.category("cdn");
		cdnUrl = builder.getString("url", "");
		cdnToken = builder.getString("token", "");
		assetSyncDownload = builder.getBoolean("download", true);
		assetSyncUpload = builder.getBoolean("upload", true);
		assetSyncReceive = builder.getBoolean("receive", true);
		assetSyncProgressBar = builder.getBoolean("progress_bar", true);
		assetSyncProgressBarAlways = builder.getBoolean("progress_bar_always", false);

		builder.category("server");
		assetAutoSync = builder.getBoolean("auto_sync", true);
		assetAutoSyncCooldownSec = builder.getInt("auto_sync_cooldown_sec", 20, 5, 300);
		assetSendIntervalMs = builder.getInt("asset_send_interval_ms", 10, 0, 5000);
		assetSendBatchKb = builder.getInt("asset_send_batch_kb", 1024, 30, 8192);
		assetEgressKbps = builder.getInt("asset_egress_kbps", 0, 0, 1000000);
		assetUploadIntervalMs = builder.getInt("asset_upload_interval_ms", 10, 0, 5000);
		assetUploadBatchKb = builder.getInt("asset_upload_batch_kb", 4096, 30, 8192);
		assetUploadKbps = builder.getInt("asset_upload_kbps", 0, 0, 1000000);
		assetSyncMaxMb = builder.getInt("asset_sync_max_mb", 256, 0, 4096);

		builder.category("behaviors");
		behaviorLogLimit = builder.getInt("behavior_log_limit", 1000, 100, 50000);

		builder.category("coop");
		coopInviteSeconds = builder.getInt("coop_invite_seconds", 60, 10, 600);

		/* Off until the player asks for it: it lets other programs of the computer use the editors */
		builder.category("mcp");
		mcpEnabled = builder.getBoolean("enabled", false);
		mcpPort = builder.getInt("port", 25585, 1024, 65535);
		mcpEdit = builder.getBoolean("edit", true);
		mcpFiles = builder.getBoolean("files", false);
		mcpFilesAuto = builder.getBoolean("files_auto", false);
		mcpExport = builder.getBoolean("export", false);
		mcpWorld = builder.getBoolean("world", false);
		mcpWorldAuto = builder.getBoolean("world_auto", false);
		mcpProtectedFilms = builder.getString("protected_films", "");
		mcpAssetFolders = builder.getString("asset_folders", "");
		mcpCommands = builder.getString("commands", "");

		builder.category("developer");
		devMode = builder.getBoolean("dev_mode", false);
		postCompositeDepth = builder.getBoolean("post_composite_depth", true);
		glintAlphaMaskWithPack = builder.getBoolean("glint_alpha_mask_with_pack", true);
	}

	private static final int DEFAULT_SECONDARY_COLOR = 0x171b22;
	private static final float SURFACE_STEP = 0.022F;
	private static final float DIVIDER_STEP = 0.054F;

	private static final int SURFACE_SUNKEN = 0;
	private static final int SURFACE_DEEP = 1;
	private static final int SURFACE_CHROME = 2;
	private static final int SURFACE_BASE = 3;
	private static final int SURFACE_RAISED = 4;
	private static final int SURFACE_DIVIDER = 5;

	private static final float[] SURFACE_OFFSETS = {-SURFACE_STEP * 3F, -SURFACE_STEP * 2F, -SURFACE_STEP, 0F, SURFACE_STEP, DIVIDER_STEP};
	private static final float LIGHT_SURFACE_LIGHTNESS = 0.5F;

	private static final Oklab SURFACE_OKLAB = new Oklab();
	private static final int[] SURFACES = new int[SURFACE_OFFSETS.length];

	private static int surfaceSource = -1;
	private static boolean lightSurfaces;
	public static boolean lightInputs = false;

	private static void buildSurfaces()
	{
		int color = secondaryColor == null ? DEFAULT_SECONDARY_COLOR : secondaryColor.get() & Colors.RGB;

		if (color == surfaceSource)
		{
			return;
		}

		SURFACE_OKLAB.set(color);

		for (int i = 0; i < SURFACES.length; i++)
		{
			SURFACES[i] = SURFACE_OKLAB.toRGB(SURFACE_OKLAB.l + SURFACE_OFFSETS[i]);
		}

		lightSurfaces = SURFACE_OKLAB.l > LIGHT_SURFACE_LIGHTNESS;
		surfaceSource = color;
	}

	private static int surface(int level)
	{
		buildSurfaces();

		return SURFACES[level];
	}

	public static boolean lightSurfaces()
	{
		buildSurfaces();

		return lightSurfaces;
	}

	public static int chromeSurface()
	{
		return applyBackgroundBrightness(surface(SURFACE_CHROME));
	}

	public static int baseSurface()
	{
		return applyBackgroundBrightness(surface(SURFACE_BASE));
	}

	public static int raisedSurface()
	{
		return applyBackgroundBrightness(surface(SURFACE_RAISED));
	}

	public static int deepSurface()
	{
		return applyBackgroundBrightness(surface(SURFACE_DEEP));
	}

	public static int sunkenSurface()
	{
		return applyBackgroundBrightness(surface(SURFACE_SUNKEN));
	}

	public static int dividerColor()
	{
		return surface(SURFACE_DIVIDER);
	}

	public static int inputSurface()
	{
		return lightInputs ? raisedSurface() : deepSurface();
	}

}
