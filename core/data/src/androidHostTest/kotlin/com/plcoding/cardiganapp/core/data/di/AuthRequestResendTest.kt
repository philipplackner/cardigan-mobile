package com.plcoding.cardiganapp.core.data.di

import assertk.assertAll
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import com.plcoding.cardiganapp.core.data.networking.HttpClientFactory
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.dsl.koinApplication
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

/**
 * What the app's real engine does when the server received a request on a kept-alive connection and closes the
 * connection without an answer. `MockEngine` can't show this, because the engine itself sends the request again.
 */
class AuthRequestResendTest {
    // why: a resent refresh uses a refresh token twice, which ends the session.
    @Test
    fun `auth requests are sent once and fail when the connection is lost`() =
        runTest {
            val exchanges =
                listOf("/auth/register", "/auth/login", "/auth/refresh", "/auth/logout")
                    .associateWith { postWithLostAnswer(it) }

            assertAll {
                exchanges.forEach { (route, exchange) ->
                    assertThat(exchange.arrivals, "arrivals of $route").isEqualTo(1)
                    assertThat(exchange.failure, "failure of $route").isNotNull()
                }
            }
        }

    @Test
    fun `a boards request is sent again and succeeds when the connection is lost`() =
        runTest {
            val exchange = postWithLostAnswer("/boards")

            assertAll {
                assertThat(exchange.arrivals, "arrivals").isEqualTo(2)
                assertThat(exchange.status, "status").isEqualTo(HttpStatusCode.NoContent)
            }
        }

    private class Exchange(
        val arrivals: Int,
        val status: HttpStatusCode? = null,
        val failure: IOException? = null,
    )

    private suspend fun postWithLostAnswer(route: String): Exchange {
        val koinApp = koinApplication { modules(coreDataPlatformModule) }
        val engine = koinApp.koin.get<HttpClientEngine>()
        val client = HttpClientFactory.create(engine)
        val path = "/api/v1$route"
        val server = AnswerLosingServer()

        // why: on the test dispatcher the limit would run in virtual time and pass at once.
        suspend fun send(): HttpStatusCode =
            withContext(Dispatchers.IO) {
                withTimeout(WAIT_LIMIT) {
                    client
                        .post("${server.origin}$path") { setBody(TextContent("{}", ContentType.Application.Json)) }
                        .status
                }
            }

        fun arrivalsAfterFirst(): Int =
            server.receivedPaths
                .drop(1)
                .count { it == path }

        return try {
            // why: the request under test needs an open connection to reuse.
            assertThat(send(), "answer that opens the connection").isEqualTo(HttpStatusCode.NoContent)
            server.loseNextAnswer()
            try {
                val status = send()
                Exchange(arrivalsAfterFirst(), status = status)
            } catch (e: IOException) {
                Exchange(arrivalsAfterFirst(), failure = e)
            }
        } finally {
            client.close()
            engine.close()
            koinApp.close()
            server.close()
        }
    }

    /** Answers every request with 204 and keeps the connection open, except after [loseNextAnswer]. */
    private class AnswerLosingServer : AutoCloseable {
        private val serverSocket = ServerSocket(0, BACKLOG, InetAddress.getByName(LOOPBACK))
        private val connections = CopyOnWriteArrayList<Socket>()
        private val losesNextAnswer = AtomicBoolean(false)

        val origin = "http://$LOOPBACK:${serverSocket.localPort}"

        /** The paths of the completely received requests, in order. */
        val receivedPaths = CopyOnWriteArrayList<String>()

        init {
            serverSocket.soTimeout = WAIT_LIMIT.inWholeMilliseconds.toInt()
            thread(isDaemon = true) { untilClosed { accept() } }
        }

        fun loseNextAnswer() {
            losesNextAnswer.set(true)
        }

        override fun close() {
            serverSocket.close()
            connections.forEach { it.close() }
        }

        private fun accept() {
            while (true) {
                val connection = serverSocket.accept()
                connections += connection
                connection.soTimeout = WAIT_LIMIT.inWholeMilliseconds.toInt()
                thread(isDaemon = true) { untilClosed { connection.use(::serve) } }
            }
        }

        private fun serve(connection: Socket) {
            val input = connection.getInputStream().buffered()
            while (true) {
                receivedPaths += input.readRequestPath()
                if (losesNextAnswer.getAndSet(false)) return
                connection.getOutputStream().write("HTTP/1.1 204 No Content\r\n\r\n".toByteArray())
            }
        }

        private fun BufferedInputStream.readRequestPath(): String {
            val requestLine = readHeaderLine()
            val headers = generateSequence { readHeaderLine().ifEmpty { null } }.toList()
            val contentLength =
                headers
                    .first { it.startsWith("Content-Length:", ignoreCase = true) }
                    .substringAfter(':')
                    .trim()
                    .toInt()
            repeat(contentLength) { readByteOrThrow() }
            return requestLine.split(' ')[1]
        }

        private fun BufferedInputStream.readHeaderLine(): String =
            generateSequence { readByteOrThrow().toChar().takeIf { it != '\n' } }
                .joinToString("")
                .trimEnd('\r')

        private fun BufferedInputStream.readByteOrThrow(): Int {
            val byte = read()
            if (byte == -1) throw EOFException("The client closed the connection")
            return byte
        }

        private fun untilClosed(block: () -> Unit) {
            try {
                block()
            } catch (_: IOException) {
                return
            }
        }
    }

    private companion object {
        const val LOOPBACK = "127.0.0.1"
        const val BACKLOG = 50
        val WAIT_LIMIT = 10.seconds
    }
}
