package id.dagara.app.data.remote

import id.dagara.app.data.repository.RepositoryResult
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUnavailabilityClassifierTest {
    @Test
    fun transportAndGateway502To504AreClassifiedAsServerUnavailable() {
        val unavailableCodes = listOf(
            "CONNECTION_FAILED",
            "CONNECT_TIMEOUT",
            "CONNECTION_INTERRUPTED",
            "NETWORK_UNAVAILABLE",
            "NETWORK_TIMEOUT",
            "HTTP_502",
            "HTTP_503",
            "HTTP_504",
            "BAD_GATEWAY",
            "SERVICE_UNAVAILABLE",
            "GATEWAY_TIMEOUT",
            " connection_failed ",
        )

        unavailableCodes.forEach { code ->
            val result = RepositoryResult.Error(code = code, message = "error")
            assertTrue("Expected $code to be server-unavailable", ServerUnavailabilityClassifier.isServerUnavailable(result))
        }

        assertTrue(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(IOException("boom"))))
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(502))
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(503))
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(504))
    }

    @Test
    fun http500And4xxAndSuccessAreNeverClassifiedAsServerUnavailable() {
        val serverAliveCodes = listOf(
            "HTTP_500",
            "INTERNAL_SERVER_ERROR",
            "HTTP_400",
            "HTTP_401",
            "HTTP_403",
            "HTTP_404",
            "HTTP_409",
            "HTTP_422",
            "HTTP_423",
            "HTTP_429",
            "CREDIT_LIMIT_EXCEEDED",
            "EMPTY_BODY",
            "INVALID_RESPONSE",
            "UNAUTHORIZED",
            "FORBIDDEN",
        )

        serverAliveCodes.forEach { code ->
            val result = RepositoryResult.Error(code = code, message = "error")
            assertFalse("Expected $code NOT to be server-unavailable", ServerUnavailabilityClassifier.isServerUnavailable(result))
        }

        assertFalse(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Success(Unit)))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(500))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(401))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(403))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(422))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailableHttpStatus(423))
    }

    @Test
    fun definitelyUnprocessedServerUnavailable_excludesAmbiguousTimeoutsAnd504() {
        listOf(
            "CONNECTION_FAILED",
            "CONNECT_TIMEOUT",
            "NETWORK_UNAVAILABLE",
            "HTTP_502",
            "HTTP_503",
            "BAD_GATEWAY",
            "SERVICE_UNAVAILABLE",
        ).forEach { code ->
            assertTrue(
                "Expected $code to be definitely unprocessed",
                ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                    RepositoryResult.Error(code = code, message = "err")
                )
            )
        }

        listOf(
            "NETWORK_TIMEOUT",
            "CONNECTION_INTERRUPTED",
            "HTTP_504",
            "GATEWAY_TIMEOUT",
            "HTTP_500",
            "HTTP_400",
        ).forEach { code ->
            assertFalse(
                "Expected $code NOT to be definitely unprocessed",
                ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                    RepositoryResult.Error(code = code, message = "err")
                )
            )
        }

        assertTrue(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(ConnectException("refused"))
            )
        )
        assertTrue(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(UnknownHostException("offline"))
            )
        )
        assertTrue(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(NoRouteToHostException("no route"))
            )
        )
        assertTrue(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(PreDispatchIOException(SocketTimeoutException("connect timed out")))
            )
        )
        assertTrue(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(PreDispatchIOException(EOFException("dropped before headers")))
            )
        )
        assertFalse(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(SocketTimeoutException("timeout"))
            )
        )
        assertFalse(
            ServerUnavailabilityClassifier.isDefinitelyUnprocessedServerUnavailable(
                RepositoryResult.Exception(IOException("reset after send"))
            )
        )
    }

    @Test
    fun repositoryResultException_isServerUnavailableOnlyForIoExceptionCauses() {
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(IOException("io"))))
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(SocketTimeoutException("timeout"))))
        assertTrue(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(ConnectException("refused"))))
        assertTrue(
            ServerUnavailabilityClassifier.isServerUnavailable(
                RepositoryResult.Exception(RuntimeException("wrapped", IOException("nested io")))
            )
        )

        assertFalse(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(IllegalStateException("local state"))))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(SecurityException("perm"))))
        assertFalse(ServerUnavailabilityClassifier.isServerUnavailable(RepositoryResult.Exception(SerializationException("json"))))
        assertFalse(
            ServerUnavailabilityClassifier.isServerUnavailable(
                RepositoryResult.Exception(RuntimeException("wrapped", IllegalStateException("nested local")))
            )
        )
    }
}
