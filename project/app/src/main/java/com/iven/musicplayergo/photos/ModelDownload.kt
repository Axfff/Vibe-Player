package com.iven.musicplayergo.photos

import java.io.Closeable
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Transport only. PhotoModelStore verifies the exact length/hash before activation. */
internal class ModelDownload(private val checkNetwork: () -> Unit = {}) : Closeable {
    private val closed = AtomicBoolean(false)
    private val connection = AtomicReference<HttpURLConnection?>()

    fun open(address: String): InputStream {
        var url = URL(address)
        repeat(6) {
            require(url.protocol == "https" && url.userInfo == null) { "模型下载地址必须使用 HTTPS。" }
            check(!closed.get()) { "下载已取消。" }
            checkNetwork()
            val current = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Accept-Encoding", "identity")
            }
            connection.set(current)
            try {
                check(!closed.get()) { "下载已取消。" }
                when (val code = current.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        val location = current.getHeaderField("Location") ?: error("下载地址不可用，请重试。")
                        url = URL(url, location)
                        current.disconnect()
                    }
                    200 -> return object : FilterInputStream(current.inputStream) {
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            check(!closed.get()) { "下载已取消。" }
                            checkNetwork()
                            return super.read(b, off, len)
                        }
                        override fun close() { try { super.close() } finally { current.disconnect(); connection.compareAndSet(current, null) } }
                    }
                    else -> error("下载服务暂不可用（$code），请稍后重试。")
                }
            } catch (e: Exception) { current.disconnect(); throw e }
        }
        error("下载地址跳转过多，请稍后重试。")
    }

    override fun close() { closed.set(true); connection.getAndSet(null)?.disconnect() }
}
