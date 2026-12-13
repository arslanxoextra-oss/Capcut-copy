package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.MediaStorageHelper
import com.example.data.ProjectRepository
import com.example.data.SavedProjectSummary
import com.example.engine.AudioPreviewController
import com.example.engine.ExportProgress
import com.example.engine.Mp4Exporter
import com.example.engine.SceneCanvasRenderer
import com.example.media.AudioWaveformExtractor
import com.example.media.VideoFrameSampler
import com.example.model.BackgroundType
import com.example.model.CanvasSelectionTarget
import com.example.model.CaptionCue
import com.example.model.CaptionStyle
import com.example.model.DefaultTemplateFactory
import com.example.model.EmojiBadgeSpec
import com.example.model.ExportResolution
import com.example.model.FitMode
import com.example.model.MediaKind
import com.example.model.OverlayItem
import com.example.model.OverlayType
import com.example.model.PhoneMockupConfig
import com.example.model.SceneBackground
import com.example.model.SceneLayoutType
import com.example.model.SceneSpec
import com.example.model.ShortClipBehavior
import com.example.model.SrtParser
import com.example.model.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class AppRoute {
    PROJECTS_HOME,
    WORKSPACE
}

enum class EditorWorkspaceMode {
    CAPCUT_EDITOR,
    ADMIN_PANEL
}

enum class CapCutMenuCategory {
    ROOT,
    EDIT,
    AUDIO,
    TEXT,
    OVERLAY,
    TEMPLATE_BG
}

enum class TimelineSelectionKind {
    NONE,
    SCENE_CLIP,
    VOICEOVER,
    MUSIC,
    OVERLAY,
    CAPTION
}

enum class CapCutInspectorSheet {
    SPEED,
    VOLUME,
    FIT_POSITION,
    LAYOUT_BG,
    MOCKUP_SETTINGS,
    TEXT_OVERLAY_STYLE,
    CAPTION_MANAGER,
    INSET_PIP_ADJUST
}

sealed interface TrimTarget {
    data class Slot(val sceneId: String, val slotId: String, val slotLabel: String) : TrimTarget
    data class Audio(val isVoiceover: Boolean, val label: String) : TrimTarget
}

data class PendingTrimDraft(
    val target: TrimTarget,
    val mediaPath: String,
    val mediaKind: MediaKind,
    val displayName: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val showDurationMs: Long,
    val loopIfShorter: Boolean = true,
    val fitMode: FitMode = FitMode.COVER,
    val isMuted: Boolean = false
)

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(val progress: ExportProgress) : ExportUiState
    data class Success(val file: File, val savedGalleryUri: String?) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class EditorUiState(
    val currentRoute: AppRoute = AppRoute.PROJECTS_HOME,
    val project: VideoProject? = null,
    val isLoading: Boolean = true,
    val workspaceMode: EditorWorkspaceMode = EditorWorkspaceMode.CAPCUT_EDITOR,
    val currentTimeMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isFullscreenPreview: Boolean = false,
    val timelineZoom: Float = 1.0f,
    val selectedSceneId: String? = null,
    val selectedSlotId: String? = null,
    val selectedOverlayId: String? = null,
    val selectedCaptionId: String? = null,
    val activeCanvasTarget: CanvasSelectionTarget = CanvasSelectionTarget.CLIP_FRAME,
    val selectionKind: TimelineSelectionKind = TimelineSelectionKind.NONE,
    val activeMenuCategory: CapCutMenuCategory = CapCutMenuCategory.ROOT,
    val activeInspectorSheet: CapCutInspectorSheet? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isImportingMedia: Boolean = false,
    val pendingTrimDraft: PendingTrimDraft? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastAutosaveLabel: String = "Saved",
    val exportResolution: ExportResolution = ExportResolution.HD_720P,
    val exportState: ExportUiState = ExportUiState.Idle
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val mediaStorage = MediaStorageHelper(application)
    private val repository = ProjectRepository(application, db.projectDao(), mediaStorage)
    val frameSampler = VideoFrameSampler(application)
    val waveformExtractor = AudioWaveformExtractor()
    val canvasRenderer = SceneCanvasRenderer(application, frameSampler)
    private val audioPreview = AudioPreviewController(application)
    private val mp4Exporter = Mp4Exporter(application, frameSampler)

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val savedProjects: StateFlow<List<SavedProjectSummary>> = repository.savedItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()

    private var playbackJob: Job? = null
    private var autosaveJob: Job? = null
    private var exportJob: Job? = null
    private var lastPreloadedSceneId: String? = null

    init {
        viewModelScope.launch {
            val initial = repository.ensureSeededAndLoadInitial()
            setActiveProject(initial, EditorWorkspaceMode.CAPCUT_EDITOR)
        }
    }

    private fun setActiveProject(
        project: VideoProject,
        mode: EditorWorkspaceMode = EditorWorkspaceMode.CAPCUT_EDITOR,
        openWorkspace: Boolean = false
    ) {
        stopPlayback()
        undoStack.clear()
        redoStack.clear()
        val firstScene = project.scenes.firstOrNull()
        _uiState.update {
            it.copy(
                currentRoute = if (openWorkspace) AppRoute.WORKSPACE else it.currentRoute,
                project = project,
                isLoading = false,
                workspaceMode = mode,
                currentTimeMs = 0L,
                selectedSceneId = firstScene?.id,
                selectedSlotId = firstScene?.slots?.firstOrNull()?.id,
                selectedOverlayId = null,
                selectedCaptionId = null,
                activeCanvasTarget = CanvasSelectionTarget.CLIP_FRAME,
                selectionKind = TimelineSelectionKind.NONE,
                activeMenuCategory = CapCutMenuCategory.ROOT,
                activeInspectorSheet = null,
                canUndo = false,
                canRedo = false,
                pendingTrimDraft = null,
                lastAutosaveLabel = "Saved"
            )
        }
        preloadAroundTime(project, 0L)
    }

    fun openProjectsHome() {
        stopPlayback()
        val proj = _uiState.value.project
        if (proj != null) {
            viewModelScope.launch {
                val thumb = renderThumbnailBitmap(proj)
                repository.saveProject(proj, thumb)
                thumb?.recycle()
            }
        }
        _uiState.update {
            it.copy(
                currentRoute = AppRoute.PROJECTS_HOME,
                isFullscreenPreview = false,
                activeInspectorSheet = null
            )
        }
    }

    fun setWorkspaceMode(mode: EditorWorkspaceMode) {
        _uiState.update { it.copy(workspaceMode = mode, currentRoute = AppRoute.WORKSPACE, activeInspectorSheet = null) }
    }

    fun selectCanvasTarget(target: CanvasSelectionTarget) {
        _uiState.update { it.copy(activeCanvasTarget = target) }
    }

    fun toggleFullscreenPreview() {
        _uiState.update { it.copy(isFullscreenPreview = !it.isFullscreenPreview) }
    }

    fun setTimelineZoom(zoom: Float) {
        _uiState.update { it.copy(timelineZoom = zoom.coerceIn(0.6f, 2.5f)) }
    }

    fun openMenuCategory(category: CapCutMenuCategory) {
        _uiState.update {
            it.copy(
                activeMenuCategory = category,
                activeInspectorSheet = null
            )
        }
    }

    fun clearSelectionToRoot() {
        _uiState.update {
            it.copy(
                selectionKind = TimelineSelectionKind.NONE,
                selectedOverlayId = null,
                selectedCaptionId = null,
                activeMenuCategory = CapCutMenuCategory.ROOT,
                activeInspectorSheet = null
            )
        }
    }

    fun openInspectorSheet(sheet: CapCutInspectorSheet?) {
        _uiState.update { it.copy(activeInspectorSheet = sheet) }
    }

    fun openTargetInspector(target: CanvasSelectionTarget) {
        val sheet = when (target) {
            CanvasSelectionTarget.CLIP_FRAME -> CapCutInspectorSheet.FIT_POSITION
            CanvasSelectionTarget.INSET_PIP -> CapCutInspectorSheet.INSET_PIP_ADJUST
            CanvasSelectionTarget.PHONE_FRAME,
            CanvasSelectionTarget.MOCKUP_ARROW,
            CanvasSelectionTarget.MOCKUP_HIGHLIGHT,
            CanvasSelectionTarget.MOCKUP_LABEL -> CapCutInspectorSheet.MOCKUP_SETTINGS
            CanvasSelectionTarget.OVERLAY -> CapCutInspectorSheet.TEXT_OVERLAY_STYLE
            CanvasSelectionTarget.CAPTION -> CapCutInspectorSheet.CAPTION_MANAGER
            CanvasSelectionTarget.EMOJI_BADGE,
            CanvasSelectionTarget.BACKGROUND_TEXTURE -> CapCutInspectorSheet.LAYOUT_BG
        }
        _uiState.update {
            it.copy(
                workspaceMode = EditorWorkspaceMode.CAPCUT_EDITOR,
                activeInspectorSheet = sheet
            )
        }
    }

    private fun mutateProject(
        recordHistory: Boolean = true,
        autosave: Boolean = true,
        transform: (VideoProject) -> VideoProject
    ) {
        _uiState.update { state ->
            val current = state.project ?: return@update state
            val updated = transform(current).copy(updatedAtMs = System.currentTimeMillis())
            if (updated == current) return@update state

            if (recordHistory) {
                if (undoStack.size >= 25) undoStack.removeFirst()
                undoStack.addLast(current)
                redoStack.clear()
            }

            val validSceneId = updated.scenes.find { it.id == state.selectedSceneId }?.id
                ?: updated.scenes.firstOrNull()?.id
            val validScene = updated.scenes.find { it.id == validSceneId }
            val validSlotId = validScene?.slots?.find { it.id == state.selectedSlotId }?.id
                ?: validScene?.slots?.firstOrNull()?.id
            val validOverlayId = updated.overlays.find { it.id == state.selectedOverlayId }?.id
            val validCaptionId = updated.captions.find { it.id == state.selectedCaptionId }?.id

            state.copy(
                project = updated,
                currentTimeMs = state.currentTimeMs.coerceIn(0L, updated.totalDurationMs),
                selectedSceneId = validSceneId,
                selectedSlotId = validSlotId,
                selectedOverlayId = validOverlayId,
                selectedCaptionId = validCaptionId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        if (autosave) scheduleAutosave()
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _uiState.value.project?.let { current ->
            if (redoStack.size >= 25) redoStack.removeFirst()
            redoStack.addLast(current)
        }
        _uiState.update {
            it.copy(
                project = prev,
                currentTimeMs = it.currentTimeMs.coerceIn(0L, prev.totalDurationMs),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Undone"
            )
        }
        scheduleAutosave()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        _uiState.value.project?.let { current ->
            if (undoStack.size >= 25) undoStack.removeFirst()
            undoStack.addLast(current)
        }
        _uiState.update {
            it.copy(
                project = next,
                currentTimeMs = it.currentTimeMs.coerceIn(0L, next.totalDurationMs),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Redone"
            )
        }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            _uiState.update { it.copy(lastAutosaveLabel = "Saving...") }
            delay(1600L)
            val proj = _uiState.value.project ?: return@launch
            val thumb = renderThumbnailBitmap(proj)
            repository.saveProject(proj, thumb)
            thumb?.recycle()
            _uiState.update { it.copy(lastAutosaveLabel = "Saved") }
        }
    }

    private suspend fun renderThumbnailBitmap(project: VideoProject): Bitmap? = withContext(Dispatchers.Default) {
        try {
            val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvasRenderer.renderFrame(canvas, 270, 480, project, 0L, exactVideoSeek = false)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    // Playback & Scrubbing
    fun togglePlayPause() {
        if (_uiState.value.isPlaying) stopPlayback() else startPlayback()
    }

    fun startPlayback() {
        val project = _uiState.value.project ?: return
        if (_uiState.value.isPlaying) return
        if (_uiState.value.currentTimeMs >= project.totalDurationMs - 40L) {
            _uiState.update { it.copy(currentTimeMs = 0L) }
        }
        _uiState.update { it.copy(isPlaying = true) }

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (isActive && _uiState.value.isPlaying) {
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceIn(1L, 100L)
                lastTick = now

                val state = _uiState.value
                val proj = state.project ?: break
                val nextTime = state.currentTimeMs + delta
                if (nextTime >= proj.totalDurationMs) {
                    _uiState.update { it.copy(currentTimeMs = 0L) }
                    audioPreview.syncPlayState(proj, 0L, true)
                } else {
                    val scenePair = proj.sceneAt(nextTime)
                    val sceneId = scenePair?.let { proj.scenes[it.first].id }
                    _uiState.update {
                        it.copy(
                            currentTimeMs = nextTime,
                            selectedSceneId = sceneId ?: it.selectedSceneId
                        )
                    }
                    audioPreview.syncPlayState(proj, nextTime, true)
                    if (sceneId != null && sceneId != lastPreloadedSceneId) {
                        lastPreloadedSceneId = sceneId
                        preloadAroundTime(proj, nextTime)
                    }
                }
                delay(33L)
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioPreview.pauseAll()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun seekTo(timeMs: Long) {
        val proj = _uiState.value.project ?: return
        val clamped = timeMs.coerceIn(0L, proj.totalDurationMs)
        val scene = proj.sceneAt(clamped)?.first?.let { proj.scenes[it] }
        _uiState.update {
            it.copy(
                currentTimeMs = clamped,
                selectedSceneId = scene?.id ?: it.selectedSceneId
            )
        }
        audioPreview.syncPlayState(proj, clamped, _uiState.value.isPlaying)
        preloadAroundTime(proj, clamped)
    }

    fun selectSceneClipOnTimeline(sceneId: String, jumpToStart: Boolean = false) {
        val proj = _uiState.value.project ?: return
        val idx = proj.scenes.indexOfFirst { it.id == sceneId }
        if (idx < 0) return
        val range = proj.sceneTimeRange(idx)
        val targetTime = if (jumpToStart || _uiState.value.currentTimeMs !in range) range.first else _uiState.value.currentTimeMs
        _uiState.update {
            it.copy(
                selectedSceneId = sceneId,
                selectedSlotId = proj.scenes[idx].slots.firstOrNull()?.id,
                selectedOverlayId = null,
                selectedCaptionId = null,
                selectionKind = TimelineSelectionKind.SCENE_CLIP,
                activeMenuCategory = CapCutMenuCategory.EDIT,
                currentTimeMs = targetTime
            )
        }
        preloadAroundTime(proj, targetTime)
    }

    fun selectSlot(sceneId: String, slotId: String) {
        _uiState.update {
            it.copy(
                selectedSceneId = sceneId,
                selectedSlotId = slotId,
                selectionKind = TimelineSelectionKind.SCENE_CLIP,
                activeMenuCategory = CapCutMenuCategory.EDIT
            )
        }
    }

    fun selectAudioTrack(isVoiceover: Boolean) {
        _uiState.update {
            it.copy(
                selectionKind = if (isVoiceover) TimelineSelectionKind.VOICEOVER else TimelineSelectionKind.MUSIC,
                selectedOverlayId = null,
                selectedCaptionId = null,
                activeMenuCategory = CapCutMenuCategory.AUDIO
            )
        }
    }

    fun selectOverlay(overlayId: String?) {
        val proj = _uiState.value.project
        val ov = proj?.overlays?.find { it.id == overlayId }
        _uiState.update {
            it.copy(
                selectedOverlayId = overlayId,
                selectedCaptionId = null,
                selectionKind = if (overlayId != null) TimelineSelectionKind.OVERLAY else TimelineSelectionKind.NONE,
                activeMenuCategory = if (overlayId != null) CapCutMenuCategory.OVERLAY else it.activeMenuCategory,
                currentTimeMs = ov?.let { item ->
                    if (it.currentTimeMs in item.startMs..item.endMs) it.currentTimeMs else item.startMs
                } ?: it.currentTimeMs
            )
        }
    }

    fun selectCaption(captionId: String?) {
        val proj = _uiState.value.project
        val cue = proj?.captions?.find { it.id == captionId }
        _uiState.update {
            it.copy(
                selectedCaptionId = captionId,
                selectedOverlayId = null,
                selectionKind = if (captionId != null) TimelineSelectionKind.CAPTION else TimelineSelectionKind.NONE,
                activeMenuCategory = if (captionId != null) CapCutMenuCategory.TEXT else it.activeMenuCategory,
                currentTimeMs = cue?.let { c ->
                    if (it.currentTimeMs in c.startMs..c.endMs) it.currentTimeMs else c.startMs
                } ?: it.currentTimeMs
            )
        }
    }

    fun jumpToScene(sceneId: String) {
        selectSceneClipOnTimeline(sceneId, jumpToStart = true)
    }

    private fun preloadAroundTime(project: VideoProject, timeMs: Long) {
        val currentIdx = project.sceneAt(timeMs)?.first ?: return
        val targets = mutableListOf<Pair<String, Long>>()
        for (idx in currentIdx..(currentIdx + 1).coerceAtMost(project.scenes.lastIndex)) {
            project.scenes[idx].slots.forEach { slot ->
                if (slot.hasMedia && slot.mediaType == MediaKind.VIDEO && slot.mediaPath != null) {
                    targets.add(slot.mediaPath to slot.trimStartMs)
                }
            }
        }
        if (targets.isNotEmpty()) {
            viewModelScope.launch { frameSampler.preloadFrames(targets) }
        }
    }

    // Core Replace -> Trim & Duration -> Done Workflow
    fun startSlotReplaceFromUri(sceneId: String, slotId: String, uri: Uri) {
        val proj = _uiState.value.project ?: return
        val scene = proj.scenes.find { it.id == sceneId } ?: return
        val slot = scene.slots.find { it.id == slotId } ?: return

        stopPlayback()
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            runCatching {
                mediaStorage.importUri(uri, expectedAudioOnly = false)
            }.onSuccess { info ->
                val defaultEnd = if (info.mediaKind == MediaKind.VIDEO) {
                    info.durationMs.coerceAtLeast(1000L)
                } else {
                    scene.durationMs
                }
                val initialShowDur = if (info.mediaKind == MediaKind.VIDEO) {
                    info.durationMs.coerceIn(1000L, 20_000L)
                } else {
                    scene.durationMs
                }
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        pendingTrimDraft = PendingTrimDraft(
                            target = TrimTarget.Slot(sceneId, slotId, slot.label),
                            mediaPath = info.localPath,
                            mediaKind = info.mediaKind,
                            displayName = info.displayName,
                            sourceDurationMs = info.durationMs,
                            trimStartMs = 0L,
                            trimEndMs = defaultEnd,
                            showDurationMs = initialShowDur,
                            loopIfShorter = slot.shortClipBehavior == ShortClipBehavior.LOOP,
                            fitMode = slot.fitMode,
                            isMuted = slot.isMuted
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        errorMessage = "Could not load clip: ${err.localizedMessage ?: "Unsupported file"}"
                    )
                }
            }
        }
    }

    fun openExistingSlotTrim(sceneId: String, slotId: String) {
        val proj = _uiState.value.project ?: return
        val scene = proj.scenes.find { it.id == sceneId } ?: return
        val slot = scene.slots.find { it.id == slotId } ?: return
        val path = slot.mediaPath ?: return

        stopPlayback()
        _uiState.update {
            it.copy(
                pendingTrimDraft = PendingTrimDraft(
                    target = TrimTarget.Slot(sceneId, slotId, slot.label),
                    mediaPath = path,
                    mediaKind = slot.mediaType,
                    displayName = File(path).name,
                    sourceDurationMs = slot.sourceDurationMs.coerceAtLeast(1000L),
                    trimStartMs = slot.trimStartMs,
                    trimEndMs = slot.effectiveTrimEndMs,
                    showDurationMs = scene.durationMs,
                    loopIfShorter = slot.shortClipBehavior == ShortClipBehavior.LOOP,
                    fitMode = slot.fitMode,
                    isMuted = slot.isMuted
                )
            )
        }
    }

    fun startAudioReplaceFromUri(isVoiceover: Boolean, uri: Uri) {
        val proj = _uiState.value.project ?: return
        val track = if (isVoiceover) proj.voiceoverTrack else proj.musicTrack

        stopPlayback()
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            runCatching {
                mediaStorage.importUri(uri, expectedAudioOnly = true)
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        pendingTrimDraft = PendingTrimDraft(
                            target = TrimTarget.Audio(isVoiceover, track.label),
                            mediaPath = info.localPath,
                            mediaKind = MediaKind.NONE,
                            displayName = info.displayName,
                            sourceDurationMs = info.durationMs.coerceAtLeast(1000L),
                            trimStartMs = 0L,
                            trimEndMs = info.durationMs.coerceAtLeast(1000L),
                            showDurationMs = proj.totalDurationMs,
                            loopIfShorter = track.loop,
                            isMuted = false
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImportingMedia = false,
                        errorMessage = "Could not load audio: ${err.localizedMessage ?: "Unsupported file"}"
                    )
                }
            }
        }
    }

    fun openExistingAudioTrim(isVoiceover: Boolean) {
        val proj = _uiState.value.project ?: return
        val track = if (isVoiceover) proj.voiceoverTrack else proj.musicTrack
        val path = track.mediaPath ?: return

        stopPlayback()
        _uiState.update {
            it.copy(
                pendingTrimDraft = PendingTrimDraft(
                    target = TrimTarget.Audio(isVoiceover, track.label),
                    mediaPath = path,
                    mediaKind = MediaKind.NONE,
                    displayName = File(path).name,
                    sourceDurationMs = track.sourceDurationMs.coerceAtLeast(1000L),
                    trimStartMs = track.trimStartMs,
                    trimEndMs = if (track.trimEndMs > track.trimStartMs) track.trimEndMs else track.sourceDurationMs.coerceAtLeast(1000L),
                    showDurationMs = proj.totalDurationMs,
                    loopIfShorter = track.loop,
                    isMuted = track.isMuted
                )
            )
        }
    }

    fun updateTrimDraft(updater: (PendingTrimDraft) -> PendingTrimDraft) {
        _uiState.update { state ->
            val current = state.pendingTrimDraft ?: return@update state
            state.copy(pendingTrimDraft = updater(current))
        }
    }

    fun confirmTrimDraft() {
        val draft = _uiState.value.pendingTrimDraft ?: return
        when (val target = draft.target) {
            is TrimTarget.Slot -> {
                mutateProject { proj ->
                    proj.copy(
                        scenes = proj.scenes.map { scene ->
                            if (scene.id != target.sceneId) scene
                            else scene.copy(
                                durationMs = draft.showDurationMs.coerceIn(500L, 60_000L),
                                slots = scene.slots.map { slot ->
                                    if (slot.id != target.slotId) slot
                                    else slot.copy(
                                        mediaPath = draft.mediaPath,
                                        mediaType = draft.mediaKind,
                                        sourceDurationMs = draft.sourceDurationMs,
                                        trimStartMs = draft.trimStartMs,
                                        trimEndMs = draft.trimEndMs,
                                        shortClipBehavior = if (draft.loopIfShorter) {
                                            ShortClipBehavior.LOOP
                                        } else {
                                            ShortClipBehavior.FREEZE_LAST_FRAME
                                        },
                                        fitMode = draft.fitMode,
                                        isMuted = draft.isMuted
                                    )
                                }
                            )
                        }
                    )
                }
                jumpToScene(target.sceneId)
            }
            is TrimTarget.Audio -> {
                mutateProject { proj ->
                    if (target.isVoiceover) {
                        proj.copy(
                            voiceoverTrack = proj.voiceoverTrack.copy(
                                mediaPath = draft.mediaPath,
                                sourceDurationMs = draft.sourceDurationMs,
                                trimStartMs = draft.trimStartMs,
                                trimEndMs = draft.trimEndMs,
                                loop = draft.loopIfShorter,
                                isMuted = draft.isMuted
                            )
                        )
                    } else {
                        proj.copy(
                            musicTrack = proj.musicTrack.copy(
                                mediaPath = draft.mediaPath,
                                sourceDurationMs = draft.sourceDurationMs,
                                trimStartMs = draft.trimStartMs,
                                trimEndMs = draft.trimEndMs,
                                loop = draft.loopIfShorter,
                                isMuted = draft.isMuted
                            )
                        )
                    }
                }
            }
        }
        _uiState.update {
            it.copy(
                pendingTrimDraft = null,
                statusMessage = "Updated ${draft.displayName.take(24)}"
            )
        }
    }

    fun dismissTrimDraft() {
        _uiState.update { it.copy(pendingTrimDraft = null) }
    }

    // CapCut Editing Actions (Split, Duration, Speed, Volume, Fit, Duplicate, Extract Audio)
    fun splitSceneAtPlayhead() {
        val proj = _uiState.value.project ?: return
        val timeMs = _uiState.value.currentTimeMs
        val pair = proj.sceneAt(timeMs) ?: return
        val (sceneIdx, localMs) = pair
        val scene = proj.scenes[sceneIdx]

        if (localMs < 400L || scene.durationMs - localMs < 400L) {
            _uiState.update { it.copy(statusMessage = "Move playhead away from clip edge to split") }
            return
        }

        val leftDur = localMs
        val rightDur = scene.durationMs - localMs

        val leftScene = scene.copy(
            title = "${scene.title.substringBefore(" (")} (A)",
            durationMs = leftDur,
            slots = scene.slots.map { slot ->
                if (!slot.hasMedia || slot.mediaType != MediaKind.VIDEO) slot
                else {
                    val splitSourceAt = (slot.trimStartMs + (leftDur * slot.playbackSpeed).toLong())
                        .coerceIn(slot.trimStartMs + 250L, slot.effectiveTrimEndMs)
                    slot.copy(trimEndMs = splitSourceAt)
                }
            }
        )
        val rightScene = scene.copy(
            id = UUID.randomUUID().toString(),
            title = "${scene.title.substringBefore(" (")} (B)",
            durationMs = rightDur,
            slots = scene.slots.map { slot ->
                val newId = UUID.randomUUID().toString()
                if (!slot.hasMedia || slot.mediaType != MediaKind.VIDEO) slot.copy(id = newId)
                else {
                    val origEnd = slot.effectiveTrimEndMs
                    val splitSourceAt = (slot.trimStartMs + (leftDur * slot.playbackSpeed).toLong())
                        .coerceIn(slot.trimStartMs, (origEnd - 250L).coerceAtLeast(slot.trimStartMs))
                    slot.copy(id = newId, trimStartMs = splitSourceAt, trimEndMs = origEnd)
                }
            }
        )

        mutateProject { p ->
            val list = p.scenes.toMutableList()
            list[sceneIdx] = leftScene
            list.add(sceneIdx + 1, rightScene)
            p.copy(scenes = list)
        }
        _uiState.update {
            it.copy(
                selectedSceneId = rightScene.id,
                selectedSlotId = rightScene.slots.firstOrNull()?.id,
                statusMessage = "Clip split into two parts"
            )
        }
    }

    fun duplicateScene(sceneId: String) {
        mutateProject { proj ->
            val idx = proj.scenes.indexOfFirst { it.id == sceneId }
            if (idx < 0) return@mutateProject proj
            val src = proj.scenes[idx]
            val clone = src.copy(
                id = UUID.randomUUID().toString(),
                title = "${src.title} Copy",
                slots = src.slots.map { it.copy(id = UUID.randomUUID().toString()) }
            )
            val list = proj.scenes.toMutableList()
            list.add(idx + 1, clone)
            proj.copy(scenes = list)
        }
    }

    fun updateSceneDuration(sceneId: String, durationMs: Long, recordHistory: Boolean = true) {
        val clamped = durationMs.coerceIn(500L, 60_000L)
        mutateProject(recordHistory = recordHistory) { proj ->
            proj.copy(scenes = proj.scenes.map { if (it.id == sceneId) it.copy(durationMs = clamped) else it })
        }
    }

    fun setSceneLayout(sceneId: String, layoutType: SceneLayoutType) {
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.mapIndexed { index, scene ->
                    if (scene.id != sceneId) scene
                    else {
                        val template = DefaultTemplateFactory.createSceneForLayout(layoutType, index + 1)
                        val existingFirst = scene.slots.firstOrNull()
                        val mergedSlots = template.slots.mapIndexed { sIdx, targetSlot ->
                            if (sIdx == 0 && existingFirst != null && existingFirst.hasMedia) {
                                targetSlot.copy(
                                    mediaPath = existingFirst.mediaPath,
                                    mediaType = existingFirst.mediaType,
                                    sourceDurationMs = existingFirst.sourceDurationMs,
                                    trimStartMs = existingFirst.trimStartMs,
                                    trimEndMs = existingFirst.trimEndMs,
                                    playbackSpeed = existingFirst.playbackSpeed,
                                    volume = existingFirst.volume,
                                    isMuted = existingFirst.isMuted
                                )
                            } else targetSlot
                        }
                        scene.copy(
                            layoutType = layoutType,
                            background = template.background,
                            slots = mergedSlots,
                            phoneMockupConfig = if (layoutType == SceneLayoutType.PHONE_MOCKUP) template.phoneMockupConfig else scene.phoneMockupConfig,
                            emojiBadge = if (layoutType == SceneLayoutType.FULLSCREEN_CLIP) template.emojiBadge else scene.emojiBadge
                        )
                    }
                }
            )
        }
    }

    fun setSlotSpeed(sceneId: String, slotId: String, speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { sc ->
                    if (sc.id != sceneId) sc
                    else sc.copy(slots = sc.slots.map { sl -> if (sl.id == slotId) sl.copy(playbackSpeed = clamped) else sl })
                }
            )
        }
    }

    fun setSlotVolume(sceneId: String, slotId: String, volume: Float, isMuted: Boolean? = null) {
        val clamped = volume.coerceIn(0f, 1.5f)
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { sc ->
                    if (sc.id != sceneId) sc
                    else sc.copy(
                        slots = sc.slots.map { sl ->
                            if (sl.id == slotId) sl.copy(volume = clamped, isMuted = isMuted ?: (clamped <= 0.01f))
                            else sl
                        }
                    )
                }
            )
        }
    }

    fun setSlotFitAndZoom(
        sceneId: String,
        slotId: String,
        fitMode: FitMode? = null,
        zoom: Float? = null,
        offsetX: Float? = null,
        offsetY: Float? = null
    ) {
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { sc ->
                    if (sc.id != sceneId) sc
                    else sc.copy(
                        slots = sc.slots.map { sl ->
                            if (sl.id != slotId) sl else sl.copy(
                                fitMode = fitMode ?: sl.fitMode,
                                zoom = zoom?.coerceIn(0.6f, 2.5f) ?: sl.zoom,
                                offsetX = offsetX?.coerceIn(-1f, 1f) ?: sl.offsetX,
                                offsetY = offsetY?.coerceIn(-1f, 1f) ?: sl.offsetY
                            )
                        }
                    )
                }
            )
        }
    }

    fun setSlotFrameGeometry(
        sceneId: String,
        slotId: String,
        frameScale: Float? = null,
        frameOffsetX: Float? = null,
        frameOffsetY: Float? = null
    ) {
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { sc ->
                    if (sc.id != sceneId) sc
                    else sc.copy(
                        slots = sc.slots.map { sl ->
                            if (sl.id != slotId) sl else sl.copy(
                                frameScale = frameScale?.coerceIn(0.28f, 2.2f) ?: sl.frameScale,
                                frameOffsetX = frameOffsetX?.coerceIn(-0.75f, 0.75f) ?: sl.frameOffsetX,
                                frameOffsetY = frameOffsetY?.coerceIn(-0.75f, 0.75f) ?: sl.frameOffsetY
                            )
                        }
                    )
                }
            )
        }
    }

    fun setSlotInsetGeometry(
        sceneId: String,
        slotId: String,
        scale: Float? = null,
        anchorX: Float? = null,
        anchorY: Float? = null,
        cornerRadiusDp: Float? = null
    ) {
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { sc ->
                    if (sc.id != sceneId) sc
                    else sc.copy(
                        slots = sc.slots.map { sl ->
                            if (sl.id != slotId) sl else sl.copy(
                                insetScale = scale?.coerceIn(0.22f, 0.72f) ?: sl.insetScale,
                                insetAnchorX = anchorX?.coerceIn(0.18f, 0.82f) ?: sl.insetAnchorX,
                                insetAnchorY = anchorY?.coerceIn(0.25f, 0.86f) ?: sl.insetAnchorY,
                                insetCornerRadiusDp = cornerRadiusDp?.coerceIn(0f, 48f) ?: sl.insetCornerRadiusDp
                            )
                        }
                    )
                }
            )
        }
    }

    fun toggleAllClipsMute() {
        val proj = _uiState.value.project ?: return
        val anyUnmuted = proj.scenes.any { sc -> sc.slots.any { it.hasMedia && !it.isMuted } }
        mutateProject { p ->
            p.copy(
                scenes = p.scenes.map { sc ->
                    sc.copy(slots = sc.slots.map { sl -> sl.copy(isMuted = anyUnmuted) })
                }
            )
        }
        _uiState.update {
            it.copy(statusMessage = if (anyUnmuted) "Clip audio muted" else "Clip audio unmuted")
        }
    }

    fun extractAudioFromActiveClip() {
        val proj = _uiState.value.project ?: return
        val scene = proj.scenes.find { it.id == _uiState.value.selectedSceneId } ?: proj.scenes.firstOrNull() ?: return
        val slot = scene.slots.firstOrNull { it.hasMedia && it.mediaType == MediaKind.VIDEO }
        if (slot == null || slot.mediaPath == null) {
            _uiState.update { it.copy(statusMessage = "Select a video clip with media to extract audio") }
            return
        }
        mutateProject { p ->
            p.copy(
                voiceoverTrack = p.voiceoverTrack.copy(
                    mediaPath = slot.mediaPath,
                    sourceDurationMs = slot.sourceDurationMs.coerceAtLeast(scene.durationMs),
                    trimStartMs = slot.trimStartMs,
                    trimEndMs = slot.effectiveTrimEndMs,
                    isMuted = false,
                    volume = 1.0f
                ),
                scenes = p.scenes.map { sc ->
                    if (sc.id != scene.id) sc
                    else sc.copy(slots = sc.slots.map { sl -> if (sl.id == slot.id) sl.copy(isMuted = true) else sl })
                }
            )
        }
        _uiState.update {
            it.copy(
                selectionKind = TimelineSelectionKind.VOICEOVER,
                activeMenuCategory = CapCutMenuCategory.AUDIO,
                statusMessage = "Extracted clip audio to Voiceover track"
            )
        }
    }

    fun clearSlotMedia(sceneId: String, slotId: String) {
        mutateProject { proj ->
            proj.copy(
                scenes = proj.scenes.map { scene ->
                    if (scene.id != sceneId) scene
                    else scene.copy(
                        slots = scene.slots.map { slot ->
                            if (slot.id != slotId) slot
                            else slot.copy(mediaPath = null, mediaType = MediaKind.NONE, sourceDurationMs = 0L, trimStartMs = 0L, trimEndMs = 0L)
                        }
                    )
                }
            )
        }
    }

    fun clearAudioTrack(isVoiceover: Boolean) {
        mutateProject { proj ->
            if (isVoiceover) {
                proj.copy(voiceoverTrack = proj.voiceoverTrack.copy(mediaPath = null, sourceDurationMs = 0L))
            } else {
                proj.copy(musicTrack = proj.musicTrack.copy(mediaPath = null, sourceDurationMs = 0L))
            }
        }
    }

    fun toggleAudioMute(isVoiceover: Boolean) {
        mutateProject { proj ->
            if (isVoiceover) {
                proj.copy(voiceoverTrack = proj.voiceoverTrack.copy(isMuted = !proj.voiceoverTrack.isMuted))
            } else {
                proj.copy(musicTrack = proj.musicTrack.copy(isMuted = !proj.musicTrack.isMuted))
            }
        }
    }

    fun setAudioVolume(isVoiceover: Boolean, volume: Float) {
        val clamped = volume.coerceIn(0f, 1.5f)
        mutateProject { proj ->
            if (isVoiceover) {
                proj.copy(voiceoverTrack = proj.voiceoverTrack.copy(volume = clamped, isMuted = clamped <= 0.01f))
            } else {
                proj.copy(musicTrack = proj.musicTrack.copy(volume = clamped, isMuted = clamped <= 0.01f))
            }
        }
    }

    fun setAudioStartMs(isVoiceover: Boolean, startMs: Long) {
        val clamped = startMs.coerceAtLeast(0L)
        mutateProject { proj ->
            if (isVoiceover) {
                proj.copy(voiceoverTrack = proj.voiceoverTrack.copy(startAtMs = clamped))
            } else {
                proj.copy(musicTrack = proj.musicTrack.copy(startAtMs = clamped))
            }
        }
    }

    fun toggleAudioLoop(isVoiceover: Boolean) {
        mutateProject { proj ->
            if (isVoiceover) {
                proj.copy(voiceoverTrack = proj.voiceoverTrack.copy(loop = !proj.voiceoverTrack.loop))
            } else {
                proj.copy(musicTrack = proj.musicTrack.copy(loop = !proj.musicTrack.loop))
            }
        }
    }

    // Scene Management, Backgrounds & Phone Mockup
    fun renameProject(newName: String) {
        val clean = newName.trim().take(40)
        if (clean.isEmpty()) return
        mutateProject { it.copy(name = clean) }
    }

    fun addSceneAndStartReplace(layoutType: SceneLayoutType, uri: Uri) {
        val current = _uiState.value.project ?: return
        val newScene = DefaultTemplateFactory.createSceneForLayout(layoutType, current.scenes.size + 1)
        mutateProject { proj ->
            proj.copy(scenes = proj.scenes + newScene)
        }
        val firstSlot = newScene.slots.firstOrNull() ?: return
        jumpToScene(newScene.id)
        startSlotReplaceFromUri(newScene.id, firstSlot.id, uri)
    }

    fun addScene(layoutType: SceneLayoutType) {
        val current = _uiState.value.project ?: return
        val next = DefaultTemplateFactory.createSceneForLayout(layoutType, current.scenes.size + 1)
        mutateProject { proj ->
            proj.copy(scenes = proj.scenes + next)
        }
        jumpToScene(next.id)
    }

    fun deleteScene(sceneId: String) {
        mutateProject { proj ->
            if (proj.scenes.size <= 1) return@mutateProject proj
            proj.copy(scenes = proj.scenes.filterNot { it.id == sceneId })
        }
    }

    fun moveScene(sceneId: String, delta: Int) {
        mutateProject { proj ->
            val idx = proj.scenes.indexOfFirst { it.id == sceneId }
            val target = idx + delta
            if (idx < 0 || target !in proj.scenes.indices) return@mutateProject proj
            val list = proj.scenes.toMutableList()
            val item = list.removeAt(idx)
            list.add(target, item)
            proj.copy(scenes = list)
        }
    }

    fun updateScene(sceneId: String, updater: (SceneSpec) -> SceneSpec) {
        mutateProject { proj ->
            proj.copy(scenes = proj.scenes.map { if (it.id == sceneId) updater(it) else it })
        }
    }

    fun updateSceneBackgroundPreset(sceneId: String, primaryHex: Long, secondaryHex: Long, showGrid: Boolean) {
        updateScene(sceneId) { scene ->
            scene.copy(
                background = scene.background.copy(
                    type = BackgroundType.GRADIENT,
                    primaryColorHex = primaryHex,
                    secondaryColorHex = secondaryHex,
                    showGrid = showGrid,
                    showGlowVignette = true
                )
            )
        }
    }

    fun updateSceneBackground(sceneId: String, updater: (SceneBackground) -> SceneBackground) {
        updateScene(sceneId) { scene ->
            scene.copy(background = updater(scene.background))
        }
    }

    fun transformCanvasTarget(
        target: CanvasSelectionTarget,
        dxNorm: Float,
        dyNorm: Float,
        zoomFactor: Float,
        rotateDeltaDeg: Float = 0f
    ) {
        val state = _uiState.value
        val proj = state.project ?: return
        val activeScene = proj.scenes.find { it.id == state.selectedSceneId }
            ?: proj.sceneAt(state.currentTimeMs)?.first?.let { proj.scenes[it] }
            ?: return

        when (target) {
            CanvasSelectionTarget.OVERLAY -> {
                val ovId = state.selectedOverlayId ?: return
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        overlays = p.overlays.map { ov ->
                            if (ov.id != ovId) ov
                            else ov.copy(
                                xNormalized = (ov.xNormalized + dxNorm).coerceIn(0.05f, 0.95f),
                                yNormalized = (ov.yNormalized + dyNorm).coerceIn(0.05f, 0.95f),
                                scale = (ov.scale * zoomFactor).coerceIn(0.35f, 2.8f),
                                rotationDeg = ov.rotationDeg + rotateDeltaDeg
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.INSET_PIP -> {
                val insetSlot = activeScene.slots.getOrNull(1) ?: return
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                slots = sc.slots.map { sl ->
                                    if (sl.id != insetSlot.id) sl else sl.copy(
                                        insetAnchorX = (sl.insetAnchorX + dxNorm).coerceIn(0.18f, 0.82f),
                                        insetAnchorY = (sl.insetAnchorY + dyNorm).coerceIn(0.20f, 0.88f),
                                        insetScale = (sl.insetScale * zoomFactor).coerceIn(0.22f, 0.72f)
                                    )
                                }
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.CLIP_FRAME -> {
                val targetSlot = activeScene.slots.find { it.id == state.selectedSlotId }
                    ?: activeScene.slots.firstOrNull() ?: return
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                slots = sc.slots.map { sl ->
                                    if (sl.id != targetSlot.id) sl else sl.copy(
                                        frameOffsetX = (sl.frameOffsetX + dxNorm).coerceIn(-0.75f, 0.75f),
                                        frameOffsetY = (sl.frameOffsetY + dyNorm).coerceIn(-0.75f, 0.75f),
                                        frameScale = (sl.frameScale * zoomFactor).coerceIn(0.28f, 2.2f)
                                    )
                                }
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.PHONE_FRAME -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                phoneMockupConfig = sc.phoneMockupConfig.copy(
                                    frameOffsetX = (sc.phoneMockupConfig.frameOffsetX + dxNorm).coerceIn(-0.6f, 0.6f),
                                    frameOffsetY = (sc.phoneMockupConfig.frameOffsetY + dyNorm).coerceIn(-0.6f, 0.6f),
                                    frameScale = (sc.phoneMockupConfig.frameScale * zoomFactor).coerceIn(0.40f, 1.25f)
                                )
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.MOCKUP_ARROW -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                phoneMockupConfig = sc.phoneMockupConfig.copy(
                                    arrowX = (sc.phoneMockupConfig.arrowX + dxNorm).coerceIn(0.08f, 0.92f),
                                    arrowY = (sc.phoneMockupConfig.arrowY + dyNorm).coerceIn(0.08f, 0.92f),
                                    arrowScale = (sc.phoneMockupConfig.arrowScale * zoomFactor).coerceIn(0.45f, 2.4f),
                                    arrowRotation = sc.phoneMockupConfig.arrowRotation + rotateDeltaDeg
                                )
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.MOCKUP_HIGHLIGHT -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                phoneMockupConfig = sc.phoneMockupConfig.copy(
                                    highlightX = (sc.phoneMockupConfig.highlightX + dxNorm).coerceIn(0.10f, 0.90f),
                                    highlightY = (sc.phoneMockupConfig.highlightY + dyNorm).coerceIn(0.10f, 0.90f),
                                    highlightW = (sc.phoneMockupConfig.highlightW * zoomFactor).coerceIn(0.16f, 0.90f),
                                    highlightH = (sc.phoneMockupConfig.highlightH * zoomFactor).coerceIn(0.04f, 0.45f)
                                )
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.MOCKUP_LABEL -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                phoneMockupConfig = sc.phoneMockupConfig.copy(
                                    labelX = (sc.phoneMockupConfig.labelX + dxNorm).coerceIn(0.12f, 0.88f),
                                    labelY = (sc.phoneMockupConfig.labelY + dyNorm).coerceIn(0.10f, 0.90f),
                                    labelScale = (sc.phoneMockupConfig.labelScale * zoomFactor).coerceIn(0.45f, 2.2f)
                                )
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.EMOJI_BADGE -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                emojiBadge = sc.emojiBadge.copy(
                                    xNormalized = (sc.emojiBadge.xNormalized + dxNorm).coerceIn(0.08f, 0.92f),
                                    yNormalized = (sc.emojiBadge.yNormalized + dyNorm).coerceIn(0.10f, 0.94f),
                                    sizeSp = (sc.emojiBadge.sizeSp * zoomFactor).coerceIn(20f, 96f)
                                )
                            )
                        }
                    )
                }
            }
            CanvasSelectionTarget.CAPTION -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        captionStyle = p.captionStyle.copy(
                            xNormalized = (p.captionStyle.xNormalized + dxNorm).coerceIn(0.15f, 0.85f),
                            yNormalized = (p.captionStyle.yNormalized + dyNorm).coerceIn(0.12f, 0.92f),
                            fontSizeSp = (p.captionStyle.fontSizeSp * zoomFactor).coerceIn(18f, 58f)
                        )
                    )
                }
            }
            CanvasSelectionTarget.BACKGROUND_TEXTURE -> {
                mutateProject(recordHistory = false) { p ->
                    p.copy(
                        scenes = p.scenes.map { sc ->
                            if (sc.id != activeScene.id) sc
                            else sc.copy(
                                background = sc.background.copy(
                                    bgOffsetX = (sc.background.bgOffsetX + dxNorm).coerceIn(-1f, 1f),
                                    bgOffsetY = (sc.background.bgOffsetY + dyNorm).coerceIn(-1f, 1f),
                                    bgZoom = (sc.background.bgZoom * zoomFactor).coerceIn(0.6f, 2.5f),
                                    textureScale = (sc.background.textureScale * zoomFactor).coerceIn(0.45f, 2.5f)
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    fun resetActiveCanvasTransform() {
        val state = _uiState.value
        val activeScene = state.project?.scenes?.find { it.id == state.selectedSceneId } ?: return
        when (state.activeCanvasTarget) {
            CanvasSelectionTarget.CLIP_FRAME -> {
                val targetSlot = activeScene.slots.find { it.id == state.selectedSlotId } ?: activeScene.slots.firstOrNull() ?: return
                mutateProject { p ->
                    p.copy(scenes = p.scenes.map { sc ->
                        if (sc.id != activeScene.id) sc
                        else sc.copy(slots = sc.slots.map { sl ->
                            if (sl.id != targetSlot.id) sl else sl.copy(frameOffsetX = 0f, frameOffsetY = 0f, frameScale = 1f)
                        })
                    })
                }
            }
            CanvasSelectionTarget.PHONE_FRAME -> updatePhoneMockupConfig(activeScene.id) {
                it.copy(frameOffsetX = 0f, frameOffsetY = 0f, frameScale = 0.84f)
            }
            CanvasSelectionTarget.INSET_PIP -> {
                val inset = activeScene.slots.getOrNull(1) ?: return
                setSlotInsetGeometry(activeScene.id, inset.id, scale = 0.44f, anchorX = 0.28f, anchorY = 0.73f)
            }
            CanvasSelectionTarget.BACKGROUND_TEXTURE -> updateSceneBackground(activeScene.id) {
                it.copy(bgOffsetX = 0f, bgOffsetY = 0f, bgZoom = 1f, textureScale = 1f)
            }
            CanvasSelectionTarget.CAPTION -> updateCaptionStyle {
                it.copy(xNormalized = 0.5f, yNormalized = 0.83f, fontSizeSp = 32f)
            }
            else -> {}
        }
    }

    fun setSceneBackgroundMedia(sceneId: String, uri: Uri, isVideo: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true) }
            runCatching {
                mediaStorage.importUri(uri, expectedAudioOnly = false)
            }.onSuccess { info ->
                updateScene(sceneId) { sc ->
                    sc.copy(
                        background = sc.background.copy(
                            type = if (isVideo && info.mediaKind == MediaKind.VIDEO) BackgroundType.VIDEO else BackgroundType.IMAGE,
                            mediaPath = info.localPath
                        )
                    )
                }
                _uiState.update { it.copy(isImportingMedia = false, statusMessage = "Background media updated") }
            }.onFailure { err ->
                _uiState.update { it.copy(isImportingMedia = false, errorMessage = err.localizedMessage) }
            }
        }
    }

    fun updatePhoneMockupConfig(sceneId: String, updater: (PhoneMockupConfig) -> PhoneMockupConfig) {
        updateScene(sceneId) { sc -> sc.copy(phoneMockupConfig = updater(sc.phoneMockupConfig)) }
    }

    fun setCustomPhoneFrame(sceneId: String, uri: Uri) {
        viewModelScope.launch {
            runCatching { mediaStorage.importUri(uri, expectedAudioOnly = false) }
                .onSuccess { info ->
                    updatePhoneMockupConfig(sceneId) { it.copy(customFrameImagePath = info.localPath) }
                    _uiState.update { it.copy(statusMessage = "Custom phone frame updated") }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun updateEmojiBadge(sceneId: String, updater: (EmojiBadgeSpec) -> EmojiBadgeSpec) {
        updateScene(sceneId) { sc -> sc.copy(emojiBadge = updater(sc.emojiBadge)) }
    }

    // Overlays (Text, Emoji, Arrow, Image Sticker)
    fun addTextOverlay(text: String) {
        val proj = _uiState.value.project ?: return
        val start = _uiState.value.currentTimeMs
        val end = (start + 3500L).coerceAtMost(proj.totalDurationMs)
        val item = OverlayItem(
            type = OverlayType.TEXT,
            text = text.ifBlank { "New Text" },
            startMs = start,
            endMs = end
        )
        mutateProject { it.copy(overlays = it.overlays + item) }
        selectOverlay(item.id)
    }

    fun addEmojiOverlay(emoji: String = "🔥") {
        val proj = _uiState.value.project ?: return
        val start = _uiState.value.currentTimeMs
        val end = (start + 3500L).coerceAtMost(proj.totalDurationMs)
        val item = OverlayItem(
            type = OverlayType.EMOJI,
            text = emoji,
            fontSizeSp = 46f,
            xNormalized = 0.8f,
            yNormalized = 0.78f,
            startMs = start,
            endMs = end
        )
        mutateProject { it.copy(overlays = it.overlays + item) }
        selectOverlay(item.id)
    }

    fun addArrowOverlay() {
        val proj = _uiState.value.project ?: return
        val start = _uiState.value.currentTimeMs
        val end = (start + 3500L).coerceAtMost(proj.totalDurationMs)
        val item = OverlayItem(
            type = OverlayType.ARROW,
            text = "Arrow",
            xNormalized = 0.65f,
            yNormalized = 0.45f,
            rotationDeg = -30f,
            pulse = true,
            startMs = start,
            endMs = end
        )
        mutateProject { it.copy(overlays = it.overlays + item) }
        selectOverlay(item.id)
    }

    fun addImageOverlayFromUri(uri: Uri) {
        val proj = _uiState.value.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true) }
            runCatching {
                mediaStorage.importUri(uri, expectedAudioOnly = false)
            }.onSuccess { info ->
                val start = _uiState.value.currentTimeMs
                val end = (start + 4000L).coerceAtMost(proj.totalDurationMs)
                val item = OverlayItem(
                    type = OverlayType.IMAGE,
                    text = info.displayName,
                    imagePath = info.localPath,
                    xNormalized = 0.5f,
                    yNormalized = 0.5f,
                    startMs = start,
                    endMs = end
                )
                mutateProject { it.copy(overlays = it.overlays + item) }
                _uiState.update { it.copy(isImportingMedia = false) }
                selectOverlay(item.id)
            }.onFailure { err ->
                _uiState.update { it.copy(isImportingMedia = false, errorMessage = err.localizedMessage) }
            }
        }
    }

    fun updateOverlay(overlayId: String, updater: (OverlayItem) -> OverlayItem) {
        mutateProject { proj ->
            proj.copy(overlays = proj.overlays.map { if (it.id == overlayId) updater(it) else it })
        }
    }

    fun dragOverlay(overlayId: String, dxNorm: Float, dyNorm: Float) {
        mutateProject(recordHistory = false) { proj ->
            proj.copy(
                overlays = proj.overlays.map { ov ->
                    if (ov.id != overlayId) ov
                    else ov.copy(
                        xNormalized = (ov.xNormalized + dxNorm).coerceIn(0.05f, 0.95f),
                        yNormalized = (ov.yNormalized + dyNorm).coerceIn(0.05f, 0.95f)
                    )
                }
            )
        }
    }

    fun deleteOverlay(overlayId: String) {
        mutateProject { proj ->
            proj.copy(overlays = proj.overlays.filterNot { it.id == overlayId })
        }
        clearSelectionToRoot()
    }

    // Captions (Add / Edit / Timing / Style / Import SRT)
    fun addCaptionCue(text: String = "पहले ये वीडियो देखो") {
        val start = _uiState.value.currentTimeMs
        val total = _uiState.value.project?.totalDurationMs ?: 40000L
        val end = (start + 2500L).coerceAtMost(total)
        val cue = CaptionCue(startMs = start, endMs = end, text = text)
        mutateProject { proj ->
            proj.copy(captions = (proj.captions + cue).sortedBy { it.startMs })
        }
        selectCaption(cue.id)
    }

    fun updateCaptionCue(cueId: String, newText: String) {
        mutateProject { proj ->
            proj.copy(captions = proj.captions.map { if (it.id == cueId) it.copy(text = newText) else it })
        }
    }

    fun updateCaptionTiming(cueId: String, startMs: Long, endMs: Long) {
        mutateProject { proj ->
            proj.copy(
                captions = proj.captions.map {
                    if (it.id == cueId) it.copy(startMs = startMs.coerceAtLeast(0L), endMs = endMs.coerceAtLeast(startMs + 300L))
                    else it
                }.sortedBy { it.startMs }
            )
        }
    }

    fun updateCaptionStyle(updater: (CaptionStyle) -> CaptionStyle) {
        mutateProject { it.copy(captionStyle = updater(it.captionStyle)) }
    }

    fun deleteCaptionCue(cueId: String) {
        mutateProject { proj ->
            proj.copy(captions = proj.captions.filterNot { it.id == cueId })
        }
    }

    fun importSrtCaptions(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Cannot open SRT file")
                }
            }.onSuccess { text ->
                val cues = SrtParser.parse(text)
                if (cues.isEmpty()) {
                    _uiState.update { it.copy(errorMessage = "No valid captions found in SRT") }
                } else {
                    mutateProject { it.copy(captions = cues) }
                    _uiState.update { it.copy(statusMessage = "Loaded ${cues.size} captions") }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = "SRT failed: ${err.localizedMessage}") }
            }
        }
    }

    // Saved Videos & Templates + Admin Panel switching
    fun openSavedItem(id: String, targetMode: EditorWorkspaceMode? = null) {
        viewModelScope.launch {
            val loaded = repository.loadProject(id)
            if (loaded != null) {
                setActiveProject(loaded, targetMode ?: _uiState.value.workspaceMode, openWorkspace = true)
            }
        }
    }

    fun createNewVideoFromTemplate(templateId: String) {
        viewModelScope.launch {
            val fresh = repository.createNewVideoFromTemplate(templateId)
            if (fresh != null) {
                setActiveProject(fresh, EditorWorkspaceMode.ADMIN_PANEL, openWorkspace = true)
                _uiState.update { it.copy(statusMessage = "Admin Panel ready — replace any clip or audio") }
            }
        }
    }

    fun createBlankManualVideo() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val blank = VideoProject(
                id = UUID.randomUUID().toString(),
                name = "New Video Project",
                isTemplate = false,
                scenes = listOf(DefaultTemplateFactory.createSceneForLayout(SceneLayoutType.FULLSCREEN_CLIP, 1)),
                createdAtMs = now,
                updatedAtMs = now
            )
            repository.saveProject(blank, null)
            setActiveProject(blank, EditorWorkspaceMode.CAPCUT_EDITOR, openWorkspace = true)
            _uiState.update { it.copy(statusMessage = "New CapCut project ready") }
        }
    }

    fun saveCurrentAsTemplate(templateName: String) {
        val current = _uiState.value.project ?: return
        viewModelScope.launch {
            val saved = repository.saveProjectAsTemplate(current, templateName.ifBlank { "${current.name} Template" })
            val thumb = renderThumbnailBitmap(current)
            repository.saveProject(current, thumb)
            thumb?.recycle()
            _uiState.update {
                it.copy(
                    currentRoute = AppRoute.WORKSPACE,
                    workspaceMode = EditorWorkspaceMode.ADMIN_PANEL,
                    statusMessage = "Saved \"${saved.name}\" — Admin Panel ready"
                )
            }
        }
    }

    fun duplicateSavedItem(id: String) {
        viewModelScope.launch {
            repository.duplicateItem(id)
        }
    }

    fun deleteSavedItem(id: String) {
        viewModelScope.launch {
            repository.deleteItem(id)
            if (_uiState.value.project?.id == id) {
                val fallback = DefaultTemplateFactory.createDefaultTemplate(asTemplate = false)
                repository.saveProject(fallback, null)
                setActiveProject(fallback, EditorWorkspaceMode.CAPCUT_EDITOR)
            }
        }
    }

    // MP4 Export
    fun setExportResolution(res: ExportResolution) {
        _uiState.update { it.copy(exportResolution = res) }
    }

    fun startMp4Export() {
        val proj = _uiState.value.project ?: return
        stopPlayback()
        val res = _uiState.value.exportResolution
        val outFile = File(mediaStorage.exportsDir, "ReelForge_${System.currentTimeMillis()}.mp4")
        _uiState.update { it.copy(exportState = ExportUiState.Running(ExportProgress(0.01f, "Starting export..."))) }

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            runCatching {
                val file = mp4Exporter.exportProject(
                    project = proj,
                    resolution = res,
                    outputFile = outFile,
                    onProgress = { progress ->
                        _uiState.update { it.copy(exportState = ExportUiState.Running(progress)) }
                    }
                )
                val galleryUri = withContext(Dispatchers.IO) { mp4Exporter.saveToPublicGallery(file) }
                file to galleryUri
            }.onSuccess { (file, galleryUri) ->
                _uiState.update { it.copy(exportState = ExportUiState.Success(file, galleryUri)) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        exportState = ExportUiState.Error(
                            err.localizedMessage ?: "Export failed on this device"
                        )
                    )
                }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
    }

    fun resetExportState() {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        autosaveJob?.cancel()
        exportJob?.cancel()
        audioPreview.release()
        frameSampler.release()
    }
}
