package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SceneLayoutType
import com.example.model.SceneSpec
import com.example.model.VideoProject
import com.example.ui.theme.AmberTemplate
import com.example.ui.theme.CapCutCyan
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.CapCutInspectorSheet
import com.example.viewmodel.CapCutMenuCategory

@Composable
fun CapCutBottomToolbar(
    project: VideoProject,
    activeMenu: CapCutMenuCategory,
    activeScene: SceneSpec?,
    selectedOverlayId: String?,
    onSelectMenu: (CapCutMenuCategory) -> Unit,
    onBackToRoot: () -> Unit,
    onOpenInspector: (CapCutInspectorSheet) -> Unit,
    onSplitClip: () -> Unit,
    onTrimActiveSlot: () -> Unit,
    onReplaceActiveSlot: () -> Unit,
    onDuplicateScene: () -> Unit,
    onDeleteScene: () -> Unit,
    onExtractAudio: () -> Unit,
    onUploadVoiceover: () -> Unit,
    onUploadMusic: () -> Unit,
    onToggleAudioMute: () -> Unit,
    onAddTextPrompt: () -> Unit,
    onAddCaptionPrompt: () -> Unit,
    onAddImageOverlay: () -> Unit,
    onAddEmojiOverlay: (String) -> Unit,
    onAddArrowOverlay: () -> Unit,
    onDeleteSelectedOverlay: () -> Unit,
    onAddSceneWithPicker: (SceneLayoutType) -> Unit,
    onOpenSaveTemplate: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .border(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeMenu != CapCutMenuCategory.ROOT) {
                // Iconic CapCut '<' back square on the left
                Surface(
                    color = StudioCard,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(width = 36.dp, height = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onBackToRoot() }
                        .testTag("toolbar_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (activeMenu) {
                    CapCutMenuCategory.ROOT -> {
                        ToolbarToolButton("Edit", Icons.Rounded.ContentCut, onClick = { onSelectMenu(CapCutMenuCategory.EDIT) }, tag = "tool_root_edit")
                        ToolbarToolButton("Audio", Icons.Rounded.MusicNote, onClick = { onSelectMenu(CapCutMenuCategory.AUDIO) }, tag = "tool_root_audio")
                        ToolbarToolButton("Text", Icons.Rounded.TextFields, onClick = { onSelectMenu(CapCutMenuCategory.TEXT) }, tag = "tool_root_text")
                        ToolbarToolButton("Overlay", Icons.Rounded.Layers, onClick = { onSelectMenu(CapCutMenuCategory.OVERLAY) }, tag = "tool_root_overlay")
                        ToolbarToolButton("Template", Icons.Rounded.AutoAwesome, onClick = { onSelectMenu(CapCutMenuCategory.TEMPLATE_BG) }, tag = "tool_root_template")
                        ToolbarToolButton(
                            label = "Save",
                            icon = Icons.Rounded.BookmarkAdd,
                            tint = AmberTemplate,
                            onClick = onOpenSaveTemplate,
                            tag = "tool_root_save"
                        )
                        ToolbarToolButton(
                            label = "Admin",
                            icon = Icons.Rounded.AdminPanelSettings,
                            tint = CapCutCyan,
                            onClick = onOpenAdminPanel,
                            tag = "tool_root_admin"
                        )
                    }

                    CapCutMenuCategory.EDIT -> {
                        ToolbarToolButton("Split", Icons.Rounded.ContentCut, tint = CapCutCyan, onClick = onSplitClip, tag = "tool_split")
                        ToolbarToolButton("Speed", Icons.Rounded.Speed, onClick = { onOpenInspector(CapCutInspectorSheet.SPEED) }, tag = "tool_speed")
                        ToolbarToolButton("Volume", Icons.Rounded.VolumeUp, onClick = { onOpenInspector(CapCutInspectorSheet.VOLUME) }, tag = "tool_volume")
                        ToolbarToolButton("Trim", Icons.Rounded.Tune, onClick = onTrimActiveSlot, tag = "tool_trim")
                        ToolbarToolButton("Replace", Icons.Rounded.SwapHoriz, tint = CapCutCyan, onClick = onReplaceActiveSlot, tag = "tool_replace")
                        ToolbarToolButton("Fit/Crop", Icons.Rounded.AspectRatio, onClick = { onOpenInspector(CapCutInspectorSheet.FIT_POSITION) }, tag = "tool_fit")
                        ToolbarToolButton("Layout", Icons.Rounded.FormatColorFill, onClick = { onOpenInspector(CapCutInspectorSheet.LAYOUT_BG) }, tag = "tool_layout")
                        if (activeScene?.layoutType == SceneLayoutType.HOST_INSET) {
                            ToolbarToolButton("Inset PiP", Icons.Rounded.PictureInPictureAlt, onClick = { onOpenInspector(CapCutInspectorSheet.INSET_PIP_ADJUST) })
                        }
                        if (activeScene?.layoutType == SceneLayoutType.PHONE_MOCKUP) {
                            ToolbarToolButton("Mockup", Icons.Rounded.PhoneAndroid, onClick = { onOpenInspector(CapCutInspectorSheet.MOCKUP_SETTINGS) })
                        }
                        ToolbarToolButton("Duplicate", Icons.Rounded.ContentCopy, onClick = onDuplicateScene)
                        if (project.scenes.size > 1) {
                            ToolbarToolButton("Delete", Icons.Rounded.DeleteOutline, tint = CoralAccent, onClick = onDeleteScene)
                        }
                    }

                    CapCutMenuCategory.AUDIO -> {
                        ToolbarToolButton("Extract", Icons.Rounded.LibraryMusic, tint = CapCutCyan, onClick = onExtractAudio, tag = "tool_extract_audio")
                        ToolbarToolButton("Voiceover", Icons.Rounded.Mic, onClick = onUploadVoiceover, tag = "tool_voiceover")
                        ToolbarToolButton("Music", Icons.Rounded.MusicNote, onClick = onUploadMusic, tag = "tool_music")
                        ToolbarToolButton("Volume", Icons.Rounded.VolumeUp, onClick = { onOpenInspector(CapCutInspectorSheet.VOLUME) }, tag = "tool_audio_volume")
                        ToolbarToolButton("Mute", Icons.Rounded.Audiotrack, onClick = onToggleAudioMute)
                    }

                    CapCutMenuCategory.TEXT -> {
                        ToolbarToolButton("Add Text", Icons.Rounded.TextFields, tint = CapCutCyan, onClick = onAddTextPrompt, tag = "tool_add_text")
                        ToolbarToolButton("Text Style", Icons.Rounded.Tune, onClick = { onOpenInspector(CapCutInspectorSheet.TEXT_OVERLAY_STYLE) })
                        ToolbarToolButton("Caption", Icons.Rounded.Subtitles, tint = AmberTemplate, onClick = onAddCaptionPrompt)
                        ToolbarToolButton("Captions/SRT", Icons.Rounded.AutoAwesome, onClick = { onOpenInspector(CapCutInspectorSheet.CAPTION_MANAGER) }, tag = "tool_captions")
                    }

                    CapCutMenuCategory.OVERLAY -> {
                        ToolbarToolButton("Photo/Sticker", Icons.Rounded.Image, tint = CapCutCyan, onClick = onAddImageOverlay, tag = "tool_add_image_overlay")
                        ToolbarToolButton("Emoji 🔥", Icons.Rounded.EmojiEmotions, onClick = { onAddEmojiOverlay("🔥") })
                        ToolbarToolButton("Emoji 😂", Icons.Rounded.EmojiEmotions, onClick = { onAddEmojiOverlay("😂") })
                        ToolbarToolButton("Red Arrow", Icons.Rounded.NearMe, tint = CoralAccent, onClick = onAddArrowOverlay)
                        if (activeScene?.layoutType == SceneLayoutType.HOST_INSET) {
                            ToolbarToolButton("Inset PiP", Icons.Rounded.PictureInPictureAlt, onClick = { onOpenInspector(CapCutInspectorSheet.INSET_PIP_ADJUST) })
                        }
                        if (selectedOverlayId != null) {
                            ToolbarToolButton("Style/Time", Icons.Rounded.Tune, onClick = { onOpenInspector(CapCutInspectorSheet.TEXT_OVERLAY_STYLE) })
                            ToolbarToolButton("Delete", Icons.Rounded.DeleteOutline, tint = CoralAccent, onClick = onDeleteSelectedOverlay)
                        }
                    }

                    CapCutMenuCategory.TEMPLATE_BG -> {
                        ToolbarToolButton("+ Clip", Icons.Rounded.Videocam, tint = CapCutCyan, onClick = { onAddSceneWithPicker(SceneLayoutType.FULLSCREEN_CLIP) })
                        ToolbarToolButton("+ Phone", Icons.Rounded.PhoneAndroid, tint = CapCutCyan, onClick = { onAddSceneWithPicker(SceneLayoutType.PHONE_MOCKUP) })
                        ToolbarToolButton("+ Host+PiP", Icons.Rounded.PictureInPictureAlt, onClick = { onAddSceneWithPicker(SceneLayoutType.HOST_INSET) })
                        ToolbarToolButton("Background", Icons.Rounded.FormatColorFill, onClick = { onOpenInspector(CapCutInspectorSheet.LAYOUT_BG) })
                        ToolbarToolButton("Mockup", Icons.Rounded.PhoneAndroid, onClick = { onOpenInspector(CapCutInspectorSheet.MOCKUP_SETTINGS) })
                        ToolbarToolButton("Save Admin", Icons.Rounded.BookmarkAdd, tint = AmberTemplate, onClick = onOpenSaveTemplate)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarToolButton(
    label: String,
    icon: ImageVector,
    tint: Color = TextPrimary,
    onClick: () -> Unit,
    tag: String? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxHeight()
            .width(66.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .let { if (tag != null) it.testTag(tag) else it }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = if (tint == TextPrimary) TextSecondary else tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
