package com.example.core.common

import com.example.domain.model.DownloadErrorType
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class ClassifiedError(
    val type: DownloadErrorType,
    val detail: String? = null
)

object DownloadErrorClassifier {
    fun classifyThrowable(throwable: Throwable): ClassifiedError {
        val msg = throwable.message?.lowercase().orEmpty()
        return when {
            throwable is UnknownHostException -> ClassifiedError(DownloadErrorType.DNS_FAILURE, throwable.message)
            throwable is SocketTimeoutException -> ClassifiedError(DownloadErrorType.TIMEOUT, throwable.message)
            throwable is ConnectException || throwable is NoRouteToHostException ->
                ClassifiedError(DownloadErrorType.NO_INTERNET, throwable.message)
            throwable is SSLException -> ClassifiedError(DownloadErrorType.HTTP_ERROR, "TLS/SSL: ${throwable.message}")
            msg.contains("enospc") || msg.contains("no space left") || msg.contains("insufficient storage") ->
                ClassifiedError(DownloadErrorType.INSUFFICIENT_STORAGE, throwable.message)
            throwable is SecurityException -> ClassifiedError(DownloadErrorType.FILE_WRITE_ERROR, throwable.message)
            throwable is IOException && (msg.contains("permission denied") || msg.contains("eacces")) ->
                ClassifiedError(DownloadErrorType.FILE_WRITE_ERROR, throwable.message)
            else -> ClassifiedError(DownloadErrorType.UNKNOWN, throwable.message?.take(120))
        }
    }

    fun classifyHttpCode(code: Int): DownloadErrorType = when (code) {
        401, 403 -> DownloadErrorType.UNAUTHORIZED
        404, 410 -> DownloadErrorType.HTTP_ERROR
        416 -> DownloadErrorType.RANGE_NOT_SUPPORTED
        408, 504 -> DownloadErrorType.TIMEOUT
        else -> DownloadErrorType.HTTP_ERROR
    }
}
