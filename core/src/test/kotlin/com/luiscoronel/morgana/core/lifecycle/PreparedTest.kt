package com.luiscoronel.morgana.core.lifecycle

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PreparedTest {
    private class Resource : AutoCloseable {
        var closed = false

        override fun close() {
            closed = true
        }
    }

    /** Fábrica controlada por el test: cada creación espera a que se complete su [gate]. */
    private class Factory {
        val created = mutableListOf<Resource>()
        var gate = CompletableDeferred<Unit>()
        var failWith: Exception? = null

        suspend fun create(): Resource {
            gate.await()
            failWith?.let { throw it }
            return Resource().also { created += it }
        }
    }

    private fun TestScope.prepared(factory: Factory) = Prepared(this) { factory.create() }

    @Test
    fun `abrir la pantalla prepara y queda listo`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)

            prepared.screenOpened()
            assertEquals(Prepared.State.Preparing, prepared.state.value)
            factory.gate.complete(Unit)
            runCurrent()

            assertEquals(Prepared.State.Ready, prepared.state.value)
            assertEquals(1, factory.created.size)
        }

    @Test
    fun `preparar dos veces no crea dos veces`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)

            prepared.screenOpened()
            prepared.prepare()
            factory.gate.complete(Unit)
            runCurrent()
            prepared.screenOpened()
            runCurrent()

            assertEquals(1, factory.created.size)
        }

    @Test
    fun `si falla queda en Failed y se puede reintentar`() =
        runTest {
            val factory = Factory()
            val error = IllegalStateException("sin modelo")
            factory.failWith = error
            val prepared = prepared(factory)

            prepared.screenOpened()
            factory.gate.complete(Unit)
            runCurrent()
            assertEquals(Prepared.State.Failed(error), prepared.state.value)

            factory.failWith = null
            prepared.prepare()
            runCurrent()
            assertEquals(Prepared.State.Ready, prepared.state.value)
        }

    @Test
    fun `cerrar la pantalla sin servicio lo libera`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)
            prepared.screenOpened()
            factory.gate.complete(Unit)
            runCurrent()

            prepared.screenClosed()
            assertEquals(Prepared.State.Idle, prepared.state.value)
            // El cierre corre aparte (en la app, fuera del hilo principal).
            assertFalse(factory.created.single().closed)
            runCurrent()

            assertTrue(factory.created.single().closed)
        }

    @Test
    fun `cerrar la pantalla mientras prepara cierra lo que se termina de crear`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)
            prepared.screenOpened()

            prepared.screenClosed()
            factory.gate.complete(Unit)
            runCurrent()

            assertTrue(factory.created.single().closed)
            assertEquals(Prepared.State.Idle, prepared.state.value)
        }

    @Test
    fun `el servicio toma lo preparado y al devolverlo con la pantalla abierta se conserva`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)
            prepared.screenOpened()
            factory.gate.complete(Unit)
            runCurrent()

            val taken = prepared.acquire()
            prepared.release()

            assertSame(factory.created.single(), taken)
            assertFalse(taken.closed)
            assertEquals(Prepared.State.Ready, prepared.state.value)
        }

    @Test
    fun `con el servicio corriendo cerrar la pantalla no libera hasta que el servicio lo devuelve`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)
            prepared.screenOpened()
            factory.gate.complete(Unit)
            runCurrent()
            val taken = prepared.acquire()

            prepared.screenClosed()
            assertFalse(taken.closed)

            prepared.release()
            runCurrent()
            assertTrue(taken.closed)
            assertEquals(Prepared.State.Idle, prepared.state.value)
        }

    @Test
    fun `reservado para el servicio cerrar la pantalla antes del acquire no lo libera`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)
            prepared.screenOpened()
            factory.gate.complete(Unit)
            runCurrent()

            prepared.reserveForService()
            prepared.screenClosed()
            assertFalse(factory.created.single().closed)

            val taken = prepared.acquire()
            assertSame(factory.created.single(), taken)
            assertEquals(1, factory.created.size)

            prepared.release()
            runCurrent()
            assertTrue(taken.closed)
        }

    @Test
    fun `el servicio sin pantalla espera la preparacion`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)

            val taken = async { prepared.acquire() }
            runCurrent()
            assertEquals(Prepared.State.Preparing, prepared.state.value)
            factory.gate.complete(Unit)
            val resource = taken.await()

            assertSame(factory.created.single(), resource)
        }

    @Test
    fun `si el servicio se cancela mientras espera cuenta como devuelto`() =
        runTest {
            val factory = Factory()
            val prepared = prepared(factory)

            val taken = async { prepared.acquire() }
            runCurrent()
            taken.cancel()
            runCurrent()
            factory.gate.complete(Unit)
            runCurrent()

            assertTrue(factory.created.single().closed)
            assertEquals(Prepared.State.Idle, prepared.state.value)
        }

    @Test
    fun `si la preparacion falla el servicio recibe el error`() =
        runTest {
            val factory = Factory()
            val error = IllegalStateException("sin voz")
            factory.failWith = error
            factory.gate.complete(Unit)
            val prepared = prepared(factory)

            val thrown = runCatching { prepared.acquire() }.exceptionOrNull()

            assertSame(error, thrown)
        }
}
