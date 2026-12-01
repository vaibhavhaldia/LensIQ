package com.lensiq.app.feature.scene

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GeminiRequestSession(
    parentScope: CoroutineScope
) {
    private val sessionJob = SupervisorJob(
        parentScope.coroutineContext[Job]
    )

    private val scope = CoroutineScope(
        parentScope.coroutineContext + sessionJob
    )

    val isActive: Boolean
        get() = sessionJob.isActive

    fun launchRequest(
        block: suspend CoroutineScope.() -> Unit
    ): Job {
        return scope.launch(block = block)
    }

    fun close() {
        sessionJob.cancel()
    }
}