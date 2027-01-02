package eu.tintera.plume.core.telegram

/** Kolik z nahrávaného souboru už server má. [totalBytes] je nula, dokud TDLib velikost nezná. */
data class UploadProgress(val uploadedBytes: Long, val totalBytes: Long) {
    /** Podíl 0f–1f; bez známé velikosti nula. */
    val fraction: Float
        get() = if (totalBytes > 0) (uploadedBytes.toDouble() / totalBytes).toFloat().coerceIn(0f, 1f) else 0f
}
