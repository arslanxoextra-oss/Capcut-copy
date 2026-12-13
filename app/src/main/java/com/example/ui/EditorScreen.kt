package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ExportResolution
import com.example.model.SceneLayoutType
import com.example.ui.components.AdminPanelView
import com.example.ui.components.CapCutBottomToolbar
import com.example.ui.components.CapCutInspectorSheetHost
import com.example.ui.components.CapCutTimeline
import com.example.ui.components.ExportMp4Dialog
import com.example.ui.components.PreviewCanvasPlayer
import com.example.ui.components.ProjectsHomeScreen
import com.example.ui.components.TemplatesLibraryDialog
import com.example.ui.components.TrimDurationDialog
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AppRoute
import com.example.viewmodel.CapCutInspectorSheet
import com.example.viewmodel.CapCutMenuCategory
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.EditorWorkspaceMode
import com.example.viewmodel.TimelineSelectionKind
import java.io.File

private enum class PickerAction {
    SLOT_MEDIA,
    ADD_NEW_SCENE_CLIP,
    IMAGE_OVERLAY,
    BG_IMAGE,
    BG_VIDEO,
    CUSTOM_PHONE_FRAME,
    VOICEOVER_AUDIO,
    MUSIC_AUDIO,
    SRT_FILE
}

@Composable
fun EditorScreen(viewModel: EditorViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedProjects.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var showAddCaptionDialog by remember { mutableStateOf(false) }

    var pendingAction by remember { mutableStateOf<PickerAction?>(null) }
    var pendingSceneId by remember { mutableStateOf<String?>(null) }
    var pendingSlotId by remember { mutableStateOf<String?>(null) }
    var pendingAddLayout by remember { mutableStateOf(SceneLayoutType.FULLSCREEN_CLIP) }

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (pendingAction) {
            PickerAction.SLOT_MEDIA -> {
                val sId = pendingSceneId ?: state.selectedSceneId
                val slId = pendingSlotId ?: state.selectedSlotId
                if (sId != null && slId != null) {
                    viewModel.startSlotReplaceFromUri(sId, slId, uri)
                }
            }
            PickerAction.ADD_NEW_SCENE_CLIP -> {
                viewModel.addSceneAndStartReplace(pendingAddLayout, uri)
            }
            PickerAction.IMAGE_OVERLAY -> viewModel.addImageOverlayFromUri(uri)
            PickerAction.BG_IMAGE -> pendingSceneId?.let { viewModel.setSceneBackgroundMedia(it, uri, isVideo = false) }
            PickerAction.BG_VIDEO -> pendingSceneId?.let { viewModel.setSceneBackgroundMedia(it, uri, isVideo = true) }
            PickerAction.CUSTOM_PHONE_FRAME -> pendingSceneId?.let { viewModel.setCustomPhoneFrame(it, uri) }
            else -> {}
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        when (pendingAction) {
            PickerAction.VOICEOVER_AUDIO -> viewModel.startAudioReplaceFromUri(true, uri)
            PickerAction.MUSIC_AUDIO -> viewModel.startAudioReplaceFromUri(false, uri)
            PickerAction.SRT_FILE -> viewModel.importSrtCaptions(uri)
            else -> {}
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    if (state.currentRoute == AppRoute.PROJECTS_HOME) {
        ProjectsHomeScreen(
            savedItems = savedItems,
            activeProjectId = state.project?.id,
            onCreateNewProject = { viewModel.createBlankManualVideo() },
            onOpenInEditor = { id -> viewModel.openSavedItem(id, EditorWorkspaceMode.CAPCUT_EDITOR) },
            onOpenInAdminPanel = { id -> viewModel.openSavedItem(id, EditorWorkspaceMode.ADMIN_PANEL) },
            onUseTemplate = { id -> viewModel.createNewVideoFromTemplate(id) },
            onDuplicateItem = { id -> viewModel.duplicateSavedItem(id) },
            onDeleteItem = { id -> viewModel.deleteSavedItem(id) }
        )
        return
    }

    BackHandler(enabled = state.currentRoute == AppRoute.WORKSPACE) {
        when {
            state.isFullscreenPreview -> viewModel.toggleFullscreenPreview()
            state.activeInspectorSheet != null -> viewModel.openInspectorSheet(null)
            state.workspaceMode == EditorWorkspaceMode.ADMIN_PANEL -> viewModel.setWorkspaceMode(EditorWorkspaceMode.CAPCUT_EDITOR)
            state.activeMenuCategory != CapCutMenuCategory.ROOT -> viewModel.clearSelectionToRoot()
            else -> viewModel.openProjectsHome()
        }
    }

    fun launchSlotReplace(sceneId: String, slotId: String) {
        viewModel.jumpToScene(sceneId)
        pendingSceneId = sceneId
        pendingSlotId = slotId
        pendingAction = PickerAction.SLOT_MEDIA
        visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    fun launchAddClip(layoutType: SceneLayoutType) {
        pendingAddLayout = layoutType
        pendingAction = PickerAction.ADD_NEW_SCENE_CLIP
        visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    fun launchAudioReplace(isVoiceover: Boolean) {
        pendingAction = if (isVoiceover) PickerAction.VOICEOVER_AUDIO else PickerAction.MUSIC_AUDIO
        openDocLauncher.launch(arrayOf("audio/*"))
    }

    fun shareMp4(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Exported Video"))
    }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CapCutTopBar(
                projectName = state.project?.name ?: "ReelForge",
                resolution = state.exportResolution,
                workspaceMode = state.workspaceMode,
                onBackToHome = { viewModel.openProjectsHome() },
                onNewProject = { viewModel.createBlankManualVideo() },
                onRenameClick = { showRenameDialog = true },
                onToggleResolution = {
                    val next = if (state.exportResolution == ExportResolution.HD_720P) {
                        ExportResolution.FHD_1080P
                    } else {
                        ExportResolution.HD_720P
                    }
                    viewModel.setExportResolution(next)
                },
                onToggleWorkspaceMode = {
                    val next = if (state.workspaceMode == EditorWorkspaceMode.CAPCUT_EDITOR) {
                        EditorWorkspaceMode.ADMIN_PANEL
                    } else {
                        EditorWorkspaceMode.CAPCUT_EDITOR
                    }
                    viewModel.setWorkspaceMode(next)
                },
                onExportClick = {
                    viewModel.resetExportState()
                    showExportDialog = true
                }
            )
        }
    ) { innerPadding ->
        val project = state.project
        if (state.isLoading || project == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CapCutCyan)
            }
            return@Scaffold
        }

        val activeScene = project.scenes.find { it.id == state.selectedSceneId } ?: project.scenes.firstOrNull()
        val activeSlot = activeScene?.slots?.find { it.id == state.selectedSlotId } ?: activeScene?.slots?.firstOrNull()
        val selectedOverlay = project.overlays.find { it.id == state.selectedOverlayId }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = state.isImportingMedia) {
                LinearProgressIndicator(
                    color = CapCutCyan,
                    trackColor = StudioCard,
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }

            if (state.isFullscreenPreview) {
                PreviewCanvasPlayer(
                    project = project,
                    renderer = viewModel.canvasRenderer,
                    currentTimeMs = state.currentTimeMs,
                    isPlaying = state.isPlaying,
                    isFullscreen = true,
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    selectedSlotId = state.selectedSlotId,
                    selectedOverlayId = state.selectedOverlayId,
                    activeCanvasTarget = state.activeCanvasTarget,
                    onTogglePlay = { viewModel.togglePlayPause() },
                    onToggleFullscreen = { viewModel.toggleFullscreenPreview() },
                    onSplitAtPlayhead = { viewModel.splitSceneAtPlayhead() },
                    onUndo = { viewModel.undo() },
                    onRedo = { viewModel.redo() },
                    onSelectAndUploadEmptySlot = { sceneId, slotId -> launchSlotReplace(sceneId, slotId) },
                    onSelectOverlay = { viewModel.selectOverlay(it) },
                    onSelectCanvasTarget = { viewModel.selectCanvasTarget(it) },
                    onTransformCanvasTarget = { target, dx, dy, zoom, rot ->
                        viewModel.transformCanvasTarget(target, dx, dy, zoom, rot)
                    },
                    onResetActiveTransform = { viewModel.resetActiveCanvasTransform() },
                    onOpenTargetInspector = { viewModel.openTargetInspector(it) },
                    modifier = Modifier.fillMaxSize()
                )
                return@Scaffold
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWide = maxWidth >= 740.dp

                val editorBottomArea: @Composable (Modifier) -> Unit = { areaMod ->
                    Column(modifier = areaMod.background(StudioObsidian)) {
                        if (state.workspaceMode == EditorWorkspaceMode.CAPCUT_EDITOR) {
                            CapCutTimeline(
                                project = project,
                                currentTimeMs = state.currentTimeMs,
                                isPlaying = state.isPlaying,
                                timelineZoom = state.timelineZoom,
                                selectedSceneId = state.selectedSceneId,
                                selectedOverlayId = state.selectedOverlayId,
                                selectedCaptionId = state.selectedCaptionId,
                                selectionKind = state.selectionKind,
                                frameSampler = viewModel.frameSampler,
                                waveformExtractor = viewModel.waveformExtractor,
                                onSeek = { viewModel.seekTo(it) },
                                onSelectScene = { viewModel.selectSceneClipOnTimeline(it, jumpToStart = false) },
                                onResizeSceneDuration = { id, dur, rec -> viewModel.updateSceneDuration(id, dur, rec) },
                                onToggleAllClipsMute = { viewModel.toggleAllClipsMute() },
                                onAddClipQuick = { launchAddClip(SceneLayoutType.FULLSCREEN_CLIP) },
                                onSelectAudioTrack = { isVo -> viewModel.selectAudioTrack(isVo) },
                                onAddAudioQuick = { isVo -> launchAudioReplace(isVo) },
                                onSelectOverlay = { viewModel.selectOverlay(it) },
                                onSelectCaption = { viewModel.selectCaption(it) },
                                onOpenCoverOrSetup = { viewModel.openInspectorSheet(CapCutInspectorSheet.LAYOUT_BG) },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )

                            val sheet = state.activeInspectorSheet
                            if (sheet != null) {
                                CapCutInspectorSheetHost(
                                    sheet = sheet,
                                    project = project,
                                    activeScene = activeScene,
                                    activeSlot = activeSlot,
                                    selectedOverlay = selectedOverlay,
                                    onClose = { viewModel.openInspectorSheet(null) },
                                    onSetSpeed = { sId, slId, spd -> viewModel.setSlotSpeed(sId, slId, spd) },
                                    onSetSlotVolume = { sId, slId, vol -> viewModel.setSlotVolume(sId, slId, vol) },
                                    onSetAudioVolume = { isVo, vol -> viewModel.setAudioVolume(isVo, vol) },
                                    onToggleAudioLoop = { isVo -> viewModel.toggleAudioLoop(isVo) },
                                    onSetFitAndZoom = { sId, slId, f, z, ox, oy -> viewModel.setSlotFitAndZoom(sId, slId, f, z, ox, oy) },
                                    onSetSlotFrameGeometry = { sId, slId, fs, fx, fy -> viewModel.setSlotFrameGeometry(sId, slId, fs, fx, fy) },
                                    onSetInsetGeometry = { sId, slId, sc, ax, ay, cr -> viewModel.setSlotInsetGeometry(sId, slId, sc, ax, ay, cr) },
                                    onReplaceInsetSlot = { sId, slId -> launchSlotReplace(sId, slId) },
                                    onSetSceneLayout = { sId, lt -> viewModel.setSceneLayout(sId, lt) },
                                    onApplyGreenPreset = { sId, p, s, g -> viewModel.updateSceneBackgroundPreset(sId, p, s, g) },
                                    onUpdateBackground = { sId, up -> viewModel.updateSceneBackground(sId, up) },
                                    onUploadBgMedia = { sId, isVid ->
                                        pendingSceneId = sId
                                        pendingAction = if (isVid) PickerAction.BG_VIDEO else PickerAction.BG_IMAGE
                                        visualMediaLauncher.launch(
                                            PickVisualMediaRequest(
                                                if (isVid) ActivityResultContracts.PickVisualMedia.VideoOnly
                                                else ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    onUpdatePhoneMockup = { sId, up -> viewModel.updatePhoneMockupConfig(sId, up) },
                                    onUploadCustomPhoneFrame = { sId ->
                                        pendingSceneId = sId
                                        pendingAction = PickerAction.CUSTOM_PHONE_FRAME
                                        visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onUpdateOverlay = { id, up -> viewModel.updateOverlay(id, up) },
                                    onDeleteOverlay = { id -> viewModel.deleteOverlay(id) },
                                    onAddCaption = { txt -> viewModel.addCaptionCue(txt) },
                                    onUpdateCaption = { id, txt -> viewModel.updateCaptionCue(id, txt) },
                                    onDeleteCaption = { id -> viewModel.deleteCaptionCue(id) },
                                    onImportSrt = {
                                        pendingAction = PickerAction.SRT_FILE
                                        openDocLauncher.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                                    },
                                    onUpdateCaptionStyle = { up -> viewModel.updateCaptionStyle(up) }
                                )
                            }

                            CapCutBottomToolbar(
                                project = project,
                                activeMenu = state.activeMenuCategory,
                                activeScene = activeScene,
                                selectedOverlayId = state.selectedOverlayId,
                                onSelectMenu = { viewModel.openMenuCategory(it) },
                                onBackToRoot = { viewModel.clearSelectionToRoot() },
                                onOpenInspector = { viewModel.openInspectorSheet(it) },
                                onSplitClip = { viewModel.splitSceneAtPlayhead() },
                                onTrimActiveSlot = {
                                    if (activeScene != null && activeSlot != null) {
                                        if (activeSlot.hasMedia) {
                                            viewModel.openExistingSlotTrim(activeScene.id, activeSlot.id)
                                        } else {
                                            launchSlotReplace(activeScene.id, activeSlot.id)
                                        }
                                    }
                                },
                                onReplaceActiveSlot = {
                                    if (activeScene != null && activeSlot != null) {
                                        launchSlotReplace(activeScene.id, activeSlot.id)
                                    }
                                },
                                onDuplicateScene = { activeScene?.let { viewModel.duplicateScene(it.id) } },
                                onDeleteScene = { activeScene?.let { viewModel.deleteScene(it.id) } },
                                onExtractAudio = { viewModel.extractAudioFromActiveClip() },
                                onUploadVoiceover = { launchAudioReplace(true) },
                                onUploadMusic = { launchAudioReplace(false) },
                                onToggleAudioMute = {
                                    val isVo = state.selectionKind != TimelineSelectionKind.MUSIC
                                    viewModel.toggleAudioMute(isVo)
                                },
                                onAddTextPrompt = { showAddTextDialog = true },
                                onAddCaptionPrompt = { showAddCaptionDialog = true },
                                onAddImageOverlay = {
                                    pendingAction = PickerAction.IMAGE_OVERLAY
                                    visualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onAddEmojiOverlay = { emoji -> viewModel.addEmojiOverlay(emoji) },
                                onAddArrowOverlay = { viewModel.addArrowOverlay() },
                                onDeleteSelectedOverlay = { state.selectedOverlayId?.let { viewModel.deleteOverlay(it) } },
                                onAddSceneWithPicker = { layout -> launchAddClip(layout) },
                                onOpenSaveTemplate = { showSaveTemplateDialog = true },
                                onOpenAdminPanel = { viewModel.setWorkspaceMode(EditorWorkspaceMode.ADMIN_PANEL) }
                            )
                        } else {
                            AdminPanelView(
                                project = project,
                                savedItems = savedItems,
                                selectedSceneId = state.selectedSceneId,
                                frameSampler = viewModel.frameSampler,
                                onSelectPostOrTemplate = { id -> viewModel.openSavedItem(id, EditorWorkspaceMode.ADMIN_PANEL) },
                                onUseTemplateAsNewPost = { id -> viewModel.createNewVideoFromTemplate(id) },
                                onJumpToScene = { viewModel.jumpToScene(it) },
                                onUploadOrReplaceSlot = { sId, slId -> launchSlotReplace(sId, slId) },
                                onTrimExistingSlot = { sId, slId -> viewModel.openExistingSlotTrim(sId, slId) },
                                onClearSlot = { sId, slId -> viewModel.clearSlotMedia(sId, slId) },
                                onUploadOrReplaceAudio = { isVo -> launchAudioReplace(isVo) },
                                onTrimExistingAudio = { isVo -> viewModel.openExistingAudioTrim(isVo) },
                                onToggleAudioMute = { isVo -> viewModel.toggleAudioMute(isVo) },
                                onClearAudio = { isVo -> viewModel.clearAudioTrack(isVo) },
                                onUpdateOverlayText = { id, txt -> viewModel.updateOverlay(id) { it.copy(text = txt) } },
                                onDeleteOverlay = { id -> viewModel.deleteOverlay(id) },
                                onUpdateCaptionText = { id, txt -> viewModel.updateCaptionCue(id, txt) },
                                onDeleteCaption = { id -> viewModel.deleteCaptionCue(id) },
                                onEditSceneTexture = { sId ->
                                    viewModel.jumpToScene(sId)
                                    viewModel.setWorkspaceMode(EditorWorkspaceMode.CAPCUT_EDITOR)
                                    viewModel.openInspectorSheet(CapCutInspectorSheet.LAYOUT_BG)
                                },
                                onSaveTemplate = { showSaveTemplateDialog = true },
                                onBackToCapCut = { viewModel.setWorkspaceMode(EditorWorkspaceMode.CAPCUT_EDITOR) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                if (isWide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        PreviewCanvasPlayer(
                            project = project,
                            renderer = viewModel.canvasRenderer,
                            currentTimeMs = state.currentTimeMs,
                            isPlaying = state.isPlaying,
                            isFullscreen = false,
                            canUndo = state.canUndo,
                            canRedo = state.canRedo,
                            selectedSlotId = state.selectedSlotId,
                            selectedOverlayId = state.selectedOverlayId,
                            activeCanvasTarget = state.activeCanvasTarget,
                            onTogglePlay = { viewModel.togglePlayPause() },
                            onToggleFullscreen = { viewModel.toggleFullscreenPreview() },
                            onSplitAtPlayhead = { viewModel.splitSceneAtPlayhead() },
                            onUndo = { viewModel.undo() },
                            onRedo = { viewModel.redo() },
                            onSelectAndUploadEmptySlot = { sceneId, slotId -> launchSlotReplace(sceneId, slotId) },
                            onSelectOverlay = { viewModel.selectOverlay(it) },
                            onSelectCanvasTarget = { viewModel.selectCanvasTarget(it) },
                            onTransformCanvasTarget = { target, dx, dy, zoom, rot ->
                                viewModel.transformCanvasTarget(target, dx, dy, zoom, rot)
                            },
                            onResetActiveTransform = { viewModel.resetActiveCanvasTransform() },
                            onOpenTargetInspector = { viewModel.openTargetInspector(it) },
                            modifier = Modifier.weight(0.46f).fillMaxHeight()
                        )
                        editorBottomArea(
                            Modifier
                                .weight(0.54f)
                                .fillMaxHeight()
                                .border(1.dp, StudioBorder)
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PreviewCanvasPlayer(
                            project = project,
                            renderer = viewModel.canvasRenderer,
                            currentTimeMs = state.currentTimeMs,
                            isPlaying = state.isPlaying,
                            isFullscreen = false,
                            canUndo = state.canUndo,
                            canRedo = state.canRedo,
                            selectedSlotId = state.selectedSlotId,
                            selectedOverlayId = state.selectedOverlayId,
                            activeCanvasTarget = state.activeCanvasTarget,
                            onTogglePlay = { viewModel.togglePlayPause() },
                            onToggleFullscreen = { viewModel.toggleFullscreenPreview() },
                            onSplitAtPlayhead = { viewModel.splitSceneAtPlayhead() },
                            onUndo = { viewModel.undo() },
                            onRedo = { viewModel.redo() },
                            onSelectAndUploadEmptySlot = { sceneId, slotId -> launchSlotReplace(sceneId, slotId) },
                            onSelectOverlay = { viewModel.selectOverlay(it) },
                            onSelectCanvasTarget = { viewModel.selectCanvasTarget(it) },
                            onTransformCanvasTarget = { target, dx, dy, zoom, rot ->
                                viewModel.transformCanvasTarget(target, dx, dy, zoom, rot)
                            },
                            onResetActiveTransform = { viewModel.resetActiveCanvasTransform() },
                            onOpenTargetInspector = { viewModel.openTargetInspector(it) },
                            modifier = Modifier.weight(0.46f).fillMaxWidth()
                        )
                        editorBottomArea(
                            Modifier
                                .weight(0.54f)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    val trimDraft = state.pendingTrimDraft
    if (trimDraft != null) {
        TrimDurationDialog(
            draft = trimDraft,
            frameSampler = viewModel.frameSampler,
            onUpdateDraft = { updater -> viewModel.updateTrimDraft(updater) },
            onConfirmDone = { viewModel.confirmTrimDraft() },
            onCancel = { viewModel.dismissTrimDraft() }
        )
    }

    if (showTemplatesDialog) {
        TemplatesLibraryDialog(
            savedItems = savedItems,
            activeProjectId = state.project?.id,
            onDismiss = { showTemplatesDialog = false },
            onOpenItem = { viewModel.openSavedItem(it) },
            onNewFromTemplate = { viewModel.createNewVideoFromTemplate(it) },
            onCreateBlankVideo = { viewModel.createBlankManualVideo() },
            onDuplicateItem = { viewModel.duplicateSavedItem(it) },
            onDeleteItem = { viewModel.deleteSavedItem(it) }
        )
    }

    if (showExportDialog) {
        ExportMp4Dialog(
            resolution = state.exportResolution,
            exportState = state.exportState,
            onSelectResolution = { viewModel.setExportResolution(it) },
            onStartExport = { viewModel.startMp4Export() },
            onCancelExport = { viewModel.cancelExport() },
            onShareFile = { shareMp4(it) },
            onDismiss = {
                viewModel.resetExportState()
                showExportDialog = false
            }
        )
    }

    if (showRenameDialog) {
        var nameInput by remember(state.project?.name) { mutableStateOf(state.project?.name ?: "") }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = StudioSurface,
            title = { Text("Rename Project", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameProject(nameInput)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveTemplateDialog) {
        var tmplName by remember(state.project?.name) { mutableStateOf("${state.project?.name ?: "Reel"} Template") }
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            containerColor = StudioSurface,
            title = { Text("Save Template & Auto Admin Panel", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Every clip, screen recording, audio track, text and overlay in this video will automatically get a Replace / Edit control in the Admin Panel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = tmplName,
                        onValueChange = { tmplName = it },
                        label = { Text("Template / Post Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentAsTemplate(tmplName)
                        showSaveTemplateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CapCutCyan, contentColor = Color.Black)
                ) { Text("Save & Open Admin") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveTemplateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddTextDialog) {
        var txt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            containerColor = StudioSurface,
            title = { Text("Add Text (Hindi / English)", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = txt,
                    onValueChange = { txt = it },
                    label = { Text("Enter text overlay") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (txt.isNotBlank()) viewModel.addTextOverlay(txt)
                    showAddTextDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddCaptionDialog) {
        var cap by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCaptionDialog = false },
            containerColor = StudioSurface,
            title = { Text("Add Timed Caption", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cap,
                        onValueChange = { cap = it },
                        label = { Text("Caption at playhead") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            showAddCaptionDialog = false
                            pendingAction = PickerAction.SRT_FILE
                            openDocLauncher.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Import .SRT File")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (cap.isNotBlank()) viewModel.addCaptionCue(cap)
                    showAddCaptionDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCaptionDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CapCutTopBar(
    projectName: String,
    resolution: ExportResolution,
    workspaceMode: EditorWorkspaceMode,
    onBackToHome: () -> Unit,
    onNewProject: () -> Unit,
    onRenameClick: () -> Unit,
    onToggleResolution: () -> Unit,
    onToggleWorkspaceMode: () -> Unit,
    onExportClick: () -> Unit
) {
    Surface(
        color = StudioObsidian,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackToHome,
                    modifier = Modifier.size(40.dp).testTag("back_to_projects_home_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "All Projects", tint = TextPrimary, modifier = Modifier.size(21.dp))
                }
                IconButton(
                    onClick = onNewProject,
                    modifier = Modifier.size(40.dp).testTag("new_project_button")
                ) {
                    Icon(Icons.Rounded.Add, "New Project", tint = TextPrimary, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onRenameClick() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Admin Panel Quick Switcher Pill
                val isAdmin = workspaceMode == EditorWorkspaceMode.ADMIN_PANEL
                Surface(
                    color = if (isAdmin) CapCutCyan.copy(alpha = 0.2f) else StudioCard,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .border(1.dp, if (isAdmin) CapCutCyan else StudioBorder, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleWorkspaceMode() }
                        .testTag("toggle_admin_panel_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isAdmin) Icons.Rounded.MovieCreation else Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Admin Panel",
                            tint = if (isAdmin) CapCutCyan else TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isAdmin) "Editor" else "Admin",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAdmin) CapCutCyan else TextPrimary
                        )
                    }
                }

                // Resolution Pill like CapCut (720p / 1080p)
                Surface(
                    color = StudioCard,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleResolution() }
                        .testTag("resolution_pill_button")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (resolution == ExportResolution.FHD_1080P) "1080p" else "720p",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Icon(Icons.Rounded.ArrowDropDown, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                // Bright CapCut Cyan Export Button
                Button(
                    onClick = onExportClick,
                    colors = ButtonDefaults.buttonColors(containerColor = CapCutCyan, contentColor = Color(0xFF041414)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp).testTag("export_mp4_button")
                ) {
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    )
                }
            }
        }
    }
}
