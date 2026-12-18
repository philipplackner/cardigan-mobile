package com.plcoding.cardiganapp.feature.cards.presentation.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isNotEmpty
import com.plcoding.cardiganapp.core.designsystem.theme.AppTheme
import com.plcoding.cardiganapp.core.designsystem.theme.WindowClass
import kotlin.test.Test

// Break vectors: Loading rendering the empty, editable form, or the load error, on any window class.
@OptIn(ExperimentalTestApi::class)
class CardDetailScreenUiTest {
    private fun ComposeUiTest.showLoading(windowClass: WindowClass) {
        setContent {
            AppTheme(darkTheme = false, windowClass = windowClass) {
                val size = if (windowClass == WindowClass.Phone) 390.dp to 844.dp else 1440.dp to 900.dp
                Box(
                    Modifier
                        .wrapContentSize(
                            Alignment.TopStart,
                            unbounded = true,
                        ).requiredSize(size.first, size.second),
                ) {
                    CardDetailScreen(state = CardDetailState(content = CardContent.Loading), onAction = {})
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertSkeletonOnly() {
        assertThat(
            onAllNodes(hasTestTag(CardDetailTestTags.SKELETON), useUnmergedTree = true).fetchSemanticsNodes(),
        ).isNotEmpty()
        assertThat(onAllNodes(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
        assertThat(
            onAllNodes(hasText("Couldn't load this card"), useUnmergedTree = true).fetchSemanticsNodes(),
        ).isEmpty()
    }

    // tests.md: mob-card-detail-ui C45
    @Test
    fun loadingShowsTheSkeletonOnPhone() =
        runComposeUiTest {
            showLoading(WindowClass.Phone)
            assertSkeletonOnly()
        }

    // tests.md: mob-card-detail-ui C45
    @Test
    fun loadingShowsTheSkeletonOnDesktop() =
        runComposeUiTest {
            showLoading(WindowClass.Desktop)
            assertSkeletonOnly()
        }
}
