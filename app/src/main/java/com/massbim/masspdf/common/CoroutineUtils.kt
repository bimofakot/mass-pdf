package com.massbim.masspdf.common

import kotlinx.coroutines.CancellationException

/**
 * Runs [block] and rethrows [CancellationException] so structured coroutine cancellation is never swallowed.
 */
@Suppress("TooGenericExceptionCaught")
suspend inline fun <T> suspendRunCatching(crossinline block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}
