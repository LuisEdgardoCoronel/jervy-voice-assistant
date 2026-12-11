package com.luiscoronel.morgana.core.lifecycle

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Recurso caro de crear (p. ej. TTS y modelo de la palabra clave) que se prepara por adelantado y lo
 * comparten la pantalla y el servicio. Es el único dueño: lo cierra cuando no lo usa ninguno de los dos.
 *
 * - La pantalla avisa con [screenOpened] (arranca la preparación) y [screenClosed].
 * - El servicio lo toma con [acquire] y lo devuelve con [release]. La pantalla lo reserva a nombre del
 *   servicio con [reserveForService] antes de arrancarlo, así nunca queda sin dueño en el medio.
 *
 * La creación no se cancela: si al terminar ya nadie lo usa, se cierra ahí (así no queda memoria
 * nativa sin cerrar si se cierra la pantalla en medio de la preparación). El cierre corre aparte, en
 * [closeContext] (p. ej. fuera del hilo principal): el estado pasa a [State.Idle] enseguida.
 *
 * No es thread-safe: todas las llamadas tienen que venir del mismo hilo (el principal), igual que
 * la coroutine de [scope].
 */
class Prepared<T : AutoCloseable>(
    private val scope: CoroutineScope,
    private val closeContext: CoroutineContext = EmptyCoroutineContext,
    private val create: suspend () -> T,
) {
    sealed interface State {
        /** No preparado (nunca, o se liberó). */
        data object Idle : State

        data object Preparing : State

        data object Ready : State

        data class Failed(
            val error: Exception,
        ) : State
    }

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    private var value: T? = null
    private var screenOpen = false
    private var inService = false

    fun screenOpened() {
        screenOpen = true
        prepare()
    }

    fun screenClosed() {
        screenOpen = false
        releaseIfUnused()
    }

    /** Prepara si no está listo ni preparándose. Después de [State.Failed] reintenta. */
    fun prepare() {
        val current = mutableState.value
        if (current == State.Preparing || current == State.Ready) return
        mutableState.value = State.Preparing
        scope.launch {
            val created =
                try {
                    create()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutableState.value = State.Failed(e)
                    return@launch
                }
            if (inUse()) {
                value = created
                mutableState.value = State.Ready
            } else {
                mutableState.value = State.Idle
                closeLater(created)
            }
        }
    }

    /**
     * La pantalla lo reserva a nombre del servicio justo antes de arrancarlo: si se cierra la pantalla
     * antes de que el servicio llegue a [acquire], no se libera. Lo devuelve [release].
     */
    fun reserveForService() {
        inService = true
    }

    /**
     * Lo toma el servicio: espera a que esté listo (lo prepara si hace falta). Falla con el error de la
     * preparación. Si se cancela mientras espera, cuenta como devuelto.
     */
    suspend fun acquire(): T {
        inService = true
        try {
            prepare()
            val ready = mutableState.first { it == State.Ready || it is State.Failed }
            if (ready is State.Failed) {
                inService = false
                throw ready.error
            }
            return checkNotNull(value)
        } catch (e: CancellationException) {
            release()
            throw e
        }
    }

    /** El servicio lo devuelve. Se cierra si la pantalla tampoco está abierta. */
    fun release() {
        inService = false
        releaseIfUnused()
    }

    private fun inUse() = screenOpen || inService

    private fun releaseIfUnused() {
        // Si se está preparando, se decide al terminar la creación.
        if (inUse() || mutableState.value != State.Ready) return
        val resource = value ?: return
        value = null
        mutableState.value = State.Idle
        closeLater(resource)
    }

    private fun closeLater(resource: T) {
        scope.launch(closeContext) { resource.close() }
    }
}
