package com.example

import com.example.model.DefaultTemplateFactory
import com.example.model.MediaKind
import com.example.model.SceneLayoutType
import com.example.model.SrtParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun defaultTemplate_mirrorsReferenceVideoStructure() {
        val template = DefaultTemplateFactory.createDefaultTemplate(asTemplate = true)
        assertEquals(8, template.scenes.size)
        assertEquals(40_000L, template.totalDurationMs)
        assertEquals(SceneLayoutType.HOST_INSET, template.scenes[0].layoutType)
        assertEquals(listOf("host_video", "inset_video"), template.scenes[0].slots.map { it.slotKey })
        assertEquals(SceneLayoutType.FULLSCREEN_CLIP, template.scenes[1].layoutType)
        assertEquals(listOf("main_clip"), template.scenes[1].slots.map { it.slotKey })
        for (i in 2..7) {
            assertEquals(SceneLayoutType.PHONE_MOCKUP, template.scenes[i].layoutType)
            assertEquals(listOf("screen_recording"), template.scenes[i].slots.map { it.slotKey })
        }
        assertFalse(template.scenes.flatMap { it.slots }.any { it.hasMedia })
    }

    @Test
    fun cloneWithEmptySlots_clearsMediaButPreservesStructure() {
        val original = DefaultTemplateFactory.createDefaultTemplate(asTemplate = false)
        val populated = original.copy(
            scenes = original.scenes.mapIndexed { idx, scene ->
                if (idx == 0) {
                    scene.copy(slots = scene.slots.map { it.copy(mediaPath = "/tmp/test.mp4", mediaType = MediaKind.VIDEO) })
                } else scene
            }
        )
        val cloned = DefaultTemplateFactory.cloneWithEmptySlots(populated, "Fresh Reel")
        assertEquals("Fresh Reel", cloned.name)
        assertEquals(populated.scenes.size, cloned.scenes.size)
        assertNull(cloned.scenes[0].slots[0].mediaPath)
        assertFalse(cloned.scenes[0].slots[0].hasMedia)
    }

    @Test
    fun sceneAt_resolvesCorrectSceneAndLocalOffset() {
        val project = DefaultTemplateFactory.createDefaultTemplate()
        val at2s = project.sceneAt(2000L)
        assertNotNull(at2s)
        assertEquals(0, at2s!!.first)
        assertEquals(2000L, at2s.second)

        val at5s = project.sceneAt(5000L)
        assertNotNull(at5s)
        assertEquals(1, at5s!!.first)
        assertEquals(1000L, at5s.second)

        val at13s = project.sceneAt(13000L)
        assertNotNull(at13s)
        assertEquals(2, at13s!!.first)
        assertEquals(1000L, at13s.second)
    }

    @Test
    fun srtParser_parsesHindiAndEnglishCues() {
        val srt = """
            1
            00:00:00,200 --> 00:00:02,400
            पहले ये वीडियो देखो

            2
            00:00:02,500 --> 00:00:05,000
            Then learn how to create it!
        """.trimIndent()

        val cues = SrtParser.parse(srt)
        assertEquals(2, cues.size)
        assertEquals(200L, cues[0].startMs)
        assertEquals(2400L, cues[0].endMs)
        assertEquals("पहले ये वीडियो देखो", cues[0].text)
        assertEquals("Then learn how to create it!", cues[1].text)
    }

    @Test
    fun sceneBackgroundAndSlotTransforms_haveValidDefaultsAndPersistAcrossClone() {
        val base = DefaultTemplateFactory.createDefaultTemplate(asTemplate = false)
        val customized = base.copy(
            scenes = base.scenes.mapIndexed { idx, scene ->
                if (idx == 0) {
                    scene.copy(
                        background = scene.background.copy(
                            texturePattern = com.example.model.TexturePattern.DOTS,
                            textureOpacity = 0.35f,
                            textureScale = 1.6f
                        ),
                        slots = scene.slots.map {
                            it.copy(frameScale = 0.78f, frameOffsetX = 0.12f, frameOffsetY = -0.08f)
                        }
                    )
                } else scene
            }
        )
        val cloned = DefaultTemplateFactory.cloneWithEmptySlots(customized, "Cloned Styled")
        assertEquals(com.example.model.TexturePattern.DOTS, cloned.scenes[0].background.texturePattern)
        assertEquals(0.35f, cloned.scenes[0].background.textureOpacity, 0.001f)
        assertEquals(1.6f, cloned.scenes[0].background.textureScale, 0.001f)
        assertEquals(0.78f, cloned.scenes[0].slots[0].frameScale, 0.001f)
        assertEquals(0.12f, cloned.scenes[0].slots[0].frameOffsetX, 0.001f)
        assertEquals(-0.08f, cloned.scenes[0].slots[0].frameOffsetY, 0.001f)
    }
}
