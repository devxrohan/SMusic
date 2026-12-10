package com.devxrohan.smusic

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.devxrohan.smusic.playback.DjAudioProcessor
import com.devxrohan.smusic.playback.EightDAudioProcessor
import com.devxrohan.smusic.playback.SpatialAudioProcessor
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectsBypassTest {
    private val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
    private val spatial = SpatialAudioProcessor()
    private val pipeline = AudioProcessingPipeline(
        ImmutableList.of(DjAudioProcessor(), spatial, EightDAudioProcessor()),
    ).apply {
        configure(format)
        flush()
    }

    @Test
    fun disabledEffectsForwardTheOriginalBufferUntilItIsConsumed() {
        val input = stereoFrames()
        pipeline.queueInput(input)
        val output = pipeline.output
        assertSame(input, output)
        assertEquals(1000, output.short.toInt())
        assertEquals(2, input.position())

        pipeline.queueInput(input)
        assertSame(output, pipeline.output)
        assertEquals(-1000, output.short.toInt())
        assertEquals(2000, output.short.toInt())
        assertEquals(-2000, output.short.toInt())
        assertFalse(input.hasRemaining())

        pipeline.queueEndOfStream()
        assertFalse(pipeline.output.hasRemaining())
        assertTrue(pipeline.isEnded)
    }

    @Test
    fun liveSpatialToggleProcessesOnlyWhileEnabled() {
        spatial.enabled = true
        val wetInput = stereoFrames()
        pipeline.queueInput(wetInput)
        val wetOutput = pipeline.output
        assertNotSame(wetInput, wetOutput)
        assertFalse(wetInput.hasRemaining())
        wetOutput.position(wetOutput.limit())

        spatial.enabled = false
        val dryInput = stereoFrames()
        pipeline.queueInput(dryInput)
        assertSame(dryInput, pipeline.output)
        pipeline.flush()
        assertFalse(pipeline.output.hasRemaining())
    }

    private fun stereoFrames(): ByteBuffer =
        ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).apply {
            putShort(1000)
            putShort(-1000)
            putShort(2000)
            putShort(-2000)
            flip()
        }
}
