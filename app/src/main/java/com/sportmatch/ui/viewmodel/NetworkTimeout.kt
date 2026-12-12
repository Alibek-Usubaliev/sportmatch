package com.sportmatch.ui.viewmodel

import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

internal suspend fun <T> networkRequest(block: suspend () -> T): T {
    val result = withTimeoutOrNull(30_000L) { Pair(Unit, block()) }
        ?: throw IOException(
            "Сервер не ответил вовремя. Результат операции может быть неизвестен; проверьте данные перед повтором."
        )
    return result.second
}
