package java.nio.channels

/** 열린 파일의 크기만 안다. */
class FileChannel internal constructor(private val length: () -> Long) {
    fun size(): Long = length()
}
