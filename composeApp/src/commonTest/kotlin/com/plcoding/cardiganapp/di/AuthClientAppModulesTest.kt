package com.plcoding.cardiganapp.di

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionStarter
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.fakes.FakeAuthBackend
import com.plcoding.cardiganapp.fakes.FakeSessionStorage
import com.plcoding.cardiganapp.fakes.ReceivedRequest
import com.plcoding.cardiganapp.fakes.problem
import com.plcoding.cardiganapp.feature.auth.domain.AuthError
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test

/** The HTTP client the auth repository gets from [appModules]. */
class AuthClientAppModulesTest {
    private val backend = FakeAuthBackend()
    private val app: KoinApplication =
        koinApplication {
            modules(
                appModules() +
                    module {
                        single<HttpClientEngine> { backend.engine }
                        single<SessionStorage> { FakeSessionStorage() }
                    },
            )
        }

    @AfterTest
    fun tearDown() {
        app.close()
    }

    // tests.md: mob-auth-connect C39
    @Test
    fun a_rejected_login_while_signed_in_carries_no_token_and_keeps_the_session() =
        runTest {
            backend.answer("POST /auth/login", problem(HttpStatusCode.Unauthorized, "INVALID_CREDENTIALS"))
            val started =
                app.koin
                    .get<SessionStarter>()
                    .start(NewSession("AT1", "RT1", "ann@example.com"))
            assertThat(started).isEqualTo(Result.Success(Unit))

            val result =
                app.koin
                    .get<AuthRepository>()
                    .login("bob@example.com", "x")

            assertThat(result).isEqualTo(Result.Error(AuthError.InvalidCredentials))
            assertThat(backend.requests).containsExactly(
                ReceivedRequest("POST /auth/login", authorization = null, refreshToken = null),
            )
            assertThat(
                app.koin
                    .get<SessionManager>()
                    .state.value,
            ).isEqualTo(SessionState.SignedIn("ann@example.com"))
        }
}
