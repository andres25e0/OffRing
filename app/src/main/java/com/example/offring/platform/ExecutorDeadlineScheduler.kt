package com.example.offring.platform

import com.example.offring.domain.Cancellable
import com.example.offring.domain.DeadlineScheduler
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Hilo propio para la salida de contingencia: no depende del hilo principal ni del grupo de
 * corrutinas que lee las reglas, así que dispara aunque ese trabajo se bloquee.
 */
class ExecutorDeadlineScheduler(
    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "offring-deadline").apply { isDaemon = true }
    },
) : DeadlineScheduler {
    override fun schedule(delayMillis: Long, action: () -> Unit): Cancellable {
        val future = executor.schedule(Runnable { action() }, delayMillis, TimeUnit.MILLISECONDS)
        return Cancellable { future.cancel(false) }
    }
}
