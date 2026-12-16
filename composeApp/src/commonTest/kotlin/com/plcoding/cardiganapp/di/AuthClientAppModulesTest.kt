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
import com.plcoding.cardiganapp.fakes.SentRequest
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

/** Which HTTP client the auth repository of [appModules] gets. */
class AuthClientAppModulesTest {
    private val backend =
        FakeAuthBackend(
            FakeAuthBackend.LOGIN to { problem(HttpStatusCode.Unauthorized, "INVALID_CREDENTIALS") },
        )
    private val app: KoinApplication =
        koinApplication {
            modules(
                appModules(isDebug = false) +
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
    fun a_wrong_password_while_signed_in_carries_no_token_and_causes_no_refresh() =
        runTest {
            val koin = app.koin
            val started = koin.get<SessionStarter>().start(NewSession("AT1", "RT1", "ann@example.com"))
            assertThat(started, name = "sign-in").isEqualTo(Result.Success(Unit))

            val result = koin.get<AuthRepository>().login("bob@example.com", "x")

            assertThat(result).isEqualTo(Result.Error(AuthError.InvalidCredentials))
            assertThat(backend.requests)
                .containsExactly(SentRequest(FakeAuthBackend.LOGIN, authorization = null, refreshToken = null))
            assertThat(
                koin
                    .get<SessionManager>()
                    .state.value,
            ).isEqualTo(SessionState.SignedIn("ann@example.com"))
        }
}
