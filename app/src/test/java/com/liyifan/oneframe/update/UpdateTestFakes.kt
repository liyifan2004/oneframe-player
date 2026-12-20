/*
[INPUT]: 依赖 java.io（ByteArrayInputStream、IOException、InputStream）、java.util.concurrent（CountDownLatch、TimeUnit）与主源码 update（UpdateReleaseSource、UpdateHttpTransport、UpdateHttpRequest、UpdateHttpResponse）
[OUTPUT]: 导出测试替身 CountingReleaseSource、FakeHttpTransport、FakeHttpResponse 与 ChunkedBlockingInputStream
[POS]: test/update 的共享测试替身。为下载会话持久化、断点续传与 Worker 不重新探测等行为测试提供可注入的假 Release 源与假 HTTP 传输层，不访问真实网络。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class CountingReleaseSource(
    private val result: ReleaseInfo? = null,
) : UpdateReleaseSource {
    var calls: Int = 0
        private set

    override suspend fun fetchLatest(): ReleaseInfo? {
        calls++
        return result
    }
}

internal class FakeHttpTransport(
    responses: List<UpdateHttpResponse>,
) : UpdateHttpTransport {
    private val queue = ArrayDeque(responses)
    val requests: MutableList<UpdateHttpRequest> = mutableListOf()

    override fun execute(request: UpdateHttpRequest): UpdateHttpResponse {
        requests += request
        return queue.removeFirstOrNull() ?: error("没有更多假响应")
    }
}

internal class FakeHttpResponse(
    override val url: String?,
    override val statusCode: Int,
    private val headers: Map<String, String> = emptyMap(),
    private val body: ByteArray = ByteArray(0),
    private val declaredContentLength: Long? = null,
    private val inputStreamFactory: (() -> InputStream)? = null,
) : UpdateHttpResponse {
    var disconnected: Boolean = false
        private set

    override fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    override val contentLength: Long
        get() = declaredContentLength ?: body.size.toLong()

    override fun inputStream(): InputStream = inputStreamFactory?.invoke() ?: ByteArrayInputStream(body)

    override fun disconnect() {
        disconnected = true
    }
}

internal class ChunkedBlockingInputStream(
    private val prefix: ByteArray,
) : InputStream() {
    val reachedBlock: CountDownLatch = CountDownLatch(1)
    private val closedLatch = CountDownLatch(1)
    private var offset = 0

    override fun read(): Int {
        val single = ByteArray(1)
        val read = read(single, 0, 1)
        return if (read < 0) -1 else single[0].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, off: Int, len: Int): Int {
        if (offset < prefix.size) {
            val count = minOf(len, prefix.size - offset)
            prefix.copyInto(buffer, off, offset, offset + count)
            offset += count
            return count
        }
        reachedBlock.countDown()
        closedLatch.await(5, TimeUnit.SECONDS)
        throw IOException("stream closed")
    }

    override fun close() {
        closedLatch.countDown()
    }
}
