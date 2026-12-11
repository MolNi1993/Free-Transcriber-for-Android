package app.transcriber

/** Growable primitive float buffer (no autoboxing). */
class FloatList(initial: Int = 1 shl 16) {
    private var buf = FloatArray(initial)
    var size = 0
        private set

    fun add(v: Float) {
        if (size == buf.size) buf = buf.copyOf(buf.size * 2)
        buf[size++] = v
    }

    operator fun get(i: Int): Float = buf[i]

    fun toArray(): FloatArray = buf.copyOf(size)
}
