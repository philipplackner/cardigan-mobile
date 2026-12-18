package com.plcoding.cardiganapp.di

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import com.plcoding.cardiganapp.core.domain.label.LabelSource
import com.plcoding.cardiganapp.core.domain.session.NewSession
import com.plcoding.cardiganapp.core.domain.session.SessionManager
import com.plcoding.cardiganapp.core.domain.session.SessionState
import com.plcoding.cardiganapp.core.domain.session.SessionStorage
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.fakes.FakeRemoteBoardDataSource
import com.plcoding.cardiganapp.fakes.FakeSessionStorage
import com.plcoding.cardiganapp.fakes.summary
import com.plcoding.cardiganapp.feature.auth.data.KtorAuthRepository
import com.plcoding.cardiganapp.feature.auth.domain.AuthRepository
import com.plcoding.cardiganapp.feature.boards.domain.BoardRepository
import com.plcoding.cardiganapp.feature.boards.domain.RemoteBoardDataSource
import com.plcoding.cardiganapp.feature.labels.data.NotConnectedLabelRepository
import com.plcoding.cardiganapp.feature.labels.data.RepositoryLabelSource
import com.plcoding.cardiganapp.feature.labels.domain.LabelRepository
import com.plcoding.cardiganapp.feature.transfer.domain.BoardKeyOwnerLookup
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test

/** Which session, auth and label definitions [appModules] binds, and what the key owner lookup reads. */
class AppModulesTest {
    // Module definitions cache their singles until the app closes, so every test closes its own.
    private val apps = mutableListOf<KoinApplication>()

    private fun koin(): Koin = koinApplication { modules(appModules() + testBoards) }.also { apps += it }.koin

    @AfterTest
    fun tearDown() {
        apps.forEach { it.close() }
    }

    private val testBoards =
        module {
            single<RemoteBoardDataSource> {
                FakeRemoteBoardDataSource(listOf(summary("0b5c8a6e-1f00-4a3c-9a43-6f5e0e3c1d2a", "Cardigan v1", "CRD")))
            }
        }

    // tests.md: mob-auth-connect C38
    @Test
    fun debugAndReleaseBuildsBindTheRealSession() =
        runTest {
            listOf(true, false).forEach { isDebug ->
                val koin =
                    koinApplication {
                        modules(
                            appModules(isDebug = isDebug) + module { single<SessionStorage> { FakeSessionStorage() } },
                        )
                    }.also { apps += it }.koin

                val sessionManager = koin.get<SessionManager>()
                val started = sessionManager.start(NewSession("AT1", "RT1", "ann@example.com"))
                assertThat(started, name = "start, debug $isDebug").isEqualTo(Result.Success(Unit))
                assertThat(sessionManager.state.value, name = "state, debug $isDebug")
                    .isEqualTo(SessionState.SignedIn("ann@example.com"))
                assertThat(koin.get<AuthRepository>(), name = "repository, debug $isDebug")
                    .isInstanceOf<KtorAuthRepository>()
            }
        }

    @Test
    fun keyOwnerLookupReadsTheLoadedBoards() =
        runTest {
            val koin = koin()
            val lookup = koin.get<BoardKeyOwnerLookup>()
            assertThat(lookup.boardNameForKey("CRD")).isNull()

            koin.get<BoardRepository>().refresh()

            assertThat(lookup.boardNameForKey("CRD")).isEqualTo("Cardigan v1")
            assertThat(lookup.boardNameForKey("NOPE")).isNull()
        }

    // tests.md: add-labels-ui C13
    @Test
    fun theLabelsFeatureBindsTheOnlyLabelSource() {
        val koin = koinApplication { modules(appModules()) }.also { apps += it }.koin

        val sources = koin.getAll<LabelSource>()
        assertThat(sources).hasSize(1)
        assertThat(sources.single()).isInstanceOf<RepositoryLabelSource>()
        assertThat(koin.get<LabelSource>()).isInstanceOf<RepositoryLabelSource>()
        assertThat(koin.get<LabelRepository>()).isInstanceOf<NotConnectedLabelRepository>()
    }
}
