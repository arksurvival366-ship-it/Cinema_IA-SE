package javax.sound.sampled

/**
 * Lightweight Android-compatible AudioFormat stub required by pure-Java jump3r LameEncoder.
 */
class AudioFormat(
    val encoding: Encoding,
    val sampleRate: Float,
    val sampleSizeInBits: Int,
    val channels: Int,
    val frameSize: Int,
    val frameRate: Float,
    val isBigEndian: Boolean
) {
    constructor(
        sampleRate: Float,
        sampleSizeInBits: Int,
        channels: Int,
        signed: Boolean,
        bigEndian: Boolean
    ) : this(
        encoding = if (signed) Encoding.PCM_SIGNED else Encoding.PCM_UNSIGNED,
        sampleRate = sampleRate,
        sampleSizeInBits = sampleSizeInBits,
        channels = channels,
        frameSize = ((sampleSizeInBits + 7) / 8) * channels,
        frameRate = sampleRate,
        isBigEndian = bigEndian
    )

    class Encoding(private val name: String) {
        override fun toString(): String = name
        override fun equals(other: Any?): Boolean = other is Encoding && other.name == name
        override fun hashCode(): Int = name.hashCode()

        companion object {
            @JvmField val PCM_SIGNED = Encoding("PCM_SIGNED")
            @JvmField val PCM_UNSIGNED = Encoding("PCM_UNSIGNED")
            @JvmField val PCM_FLOAT = Encoding("PCM_FLOAT")
            @JvmField val ULAW = Encoding("ULAW")
            @JvmField val ALAW = Encoding("ALAW")
        }
    }
}
