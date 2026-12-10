package com.devxrohan.smusic.playback

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

@UnstableApi
abstract class BypassableAudioProcessor : BaseAudioProcessor() {
    private var forwardedOutput = AudioProcessor.EMPTY_BUFFER

    protected fun forwardInput(input: ByteBuffer) {
        // Retain the input position until the downstream processor or sink consumes it.
        forwardedOutput = input
    }

    final override fun getOutput(): ByteBuffer {
        if (!forwardedOutput.hasRemaining()) return super.getOutput()
        val output = forwardedOutput
        forwardedOutput = AudioProcessor.EMPTY_BUFFER
        return output
    }

    final override fun isEnded(): Boolean =
        !forwardedOutput.hasRemaining() && super.isEnded()

    final override fun onFlush() {
        forwardedOutput = AudioProcessor.EMPTY_BUFFER
        resetEffectState()
    }

    final override fun onReset() {
        forwardedOutput = AudioProcessor.EMPTY_BUFFER
        resetEffectState()
    }

    protected open fun resetEffectState() = Unit
}
