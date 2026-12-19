/*
[INPUT]: 依赖 java.io.InputStream、java.net.HttpURLConnection/URL 与 Kotlin 标准库
[OUTPUT]: 导出 UpdateHttpRequest（url、headers、连接/读取超时）、UpdateHttpResponse（最终 url、statusCode、header、contentLength、inputStream、disconnect）、UpdateHttpTransport（execute）与默认实现 HttpUrlConnectionTransport
[POS]: update 包的下载 HTTP 抽象层。UpdateDownloader 只依赖 UpdateHttpTransport 发起 GET 与读取响应，默认实现包装 HttpURLConnection（关闭自动跳转、固定 User-Agent/Accept/Accept-Encoding），单测可注入假传输层验证 Range/If-Range 头与 206/200/416/412 响应处理而不访问真实网络。
[PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */

package com.liyifan.oneframe.update

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

internal data class UpdateHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val connectTimeoutMs: Int,
    val readTimeoutMs: Int,
)

internal interface UpdateHttpResponse {
    val url: String?
    val statusCode: Int
    fun header(name: String): String?
    val contentLength: Long
    fun inputStream(): InputStream
    fun disconnect()
}

internal fun interface UpdateHttpTransport {
    fun execute(request: UpdateHttpRequest): UpdateHttpResponse
}

internal class HttpUrlConnectionTransport : UpdateHttpTransport {
    override fun execute(request: UpdateHttpRequest): UpdateHttpResponse {
        val connection = (URL(request.url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = request.connectTimeoutMs
            readTimeout = request.readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("Accept-Encoding", "identity")
            request.headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        runCatching { connection.connect() }
            .onFailure { connection.disconnect() }
            .getOrThrow()
        return HttpUrlConnectionResponse(connection)
    }

    private class HttpUrlConnectionResponse(
        private val connection: HttpURLConnection,
    ) : UpdateHttpResponse {
        override val url: String? get() = connection.url?.toString()

        override val statusCode: Int get() = connection.responseCode

        override fun header(name: String): String? = connection.getHeaderField(name)

        override val contentLength: Long get() = connection.contentLengthLong

        override fun inputStream(): InputStream = connection.inputStream

        override fun disconnect() {
            connection.disconnect()
        }
    }

    private companion object {
        const val USER_AGENT = "oneframe-player-updater"
    }
}
