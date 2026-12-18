package com.plcoding.cardiganapp.feature.cards.presentation.detail

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.plcoding.cardiganapp.core.domain.text.MultiLineTextError
import com.plcoding.cardiganapp.core.domain.text.NameError
import com.plcoding.cardiganapp.core.domain.util.DataError
import com.plcoding.cardiganapp.core.domain.util.Result
import com.plcoding.cardiganapp.feature.cards.domain.CardSaveError
import com.plcoding.cardiganapp.feature.cards.domain.CardUpdate
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.DescriptionChange
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.SaveClick
import com.plcoding.cardiganapp.feature.cards.presentation.detail.CardDetailAction.TitleChange
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.SAMPLE_TITLE
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.api
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bug
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.bugUpper
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.frontend
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCard
import com.plcoding.cardiganapp.feature.cards.presentation.fakes.sampleCardId
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

/*
 * Break vectors:
 * - isChanged: a sticky "edited" flag, raw instead of normalized text, the description normalized as
 *   single-line, NFD vs NFC, CRLF vs LF, labels compared as an ordered list, toggling back and forth
 * - validation: shown before the first Save, not live after it, only the title gating the save
 * - Save: whitespace-only edits sent, raw text sent, the field replaced with normalized text
 * - results: isSaving left on, known field errors also toasting, the client max instead of the
 *   server's, hasUnknownRule ignored, NotFound treated as a failure
 * - saving guard: second Save, edits, picker, delete, close and leave during the request
 * - server errors: one edit clearing both, or kept until the next Save
 */
class CardDetailViewModelFormTest : CardDetailViewModelTestBase() {
    private val saveFailedToast = "Couldn't save CRD-109. Check your connection and try again."

    // tests.md: mob-card-detail-ui C16
    @Test
    fun editThenRevertIsUnchanged() =
        runTest {
            val viewModel = loaded()
            viewModel.onAction(TitleChange(SAMPLE_TITLE + "x"))
            assertThat(viewModel.now.isChanged).isTrue()

            viewModel.onAction(TitleChange(SAMPLE_TITLE))
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun surroundingSpacesInTheTitleAreUnchanged() =
        runTest {
            val viewModel = loaded()
            viewModel.onAction(TitleChange(SAMPLE_TITLE + "   "))
            assertThat(viewModel.now.isChanged).isFalse()

            viewModel.onAction(TitleChange("  " + SAMPLE_TITLE))
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun decomposedTitleEqualsTheComposedOne() =
        runTest {
            val viewModel = loaded(sampleCard(title = "Café"))
            viewModel.onAction(TitleChange("Café"))
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun descriptionIsComparedAfterMultiLineNormalization() =
        runTest {
            val viewModel = loaded(sampleCard(description = "Line 1\nLine 2"))
            viewModel.onAction(DescriptionChange("Line 1\r\nLine 2"))
            assertThat(viewModel.now.isChanged).isFalse()

            viewModel.onAction(DescriptionChange("Line 1\nLine 2\n\n"))
            assertThat(viewModel.now.isChanged).isFalse()

            viewModel.onAction(DescriptionChange("Line 1\nLine 2 x"))
            assertThat(viewModel.now.isChanged).isTrue()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun whitespaceOnlyDescriptionEqualsAnEmptyOne() =
        runTest {
            val viewModel = loaded(sampleCard(description = ""))
            viewModel.onAction(DescriptionChange("   "))
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun togglingALabelOnAndOffAgain() =
        runTest {
            labelSource.labels = listOf(api, bugUpper, frontend, bug)
            val viewModel = loaded()
            viewModel.onAction(CardDetailAction.EditLabelsClick)

            viewModel.onAction(CardDetailAction.PickerToggle(bug.id))
            assertThat(viewModel.now.isChanged).isTrue()

            viewModel.onAction(CardDetailAction.PickerToggle(bug.id))
            assertThat(viewModel.now.isChanged).isFalse()
        }

    // tests.md: mob-card-detail-ui C16
    @Test
    fun removingALoadedLabelIsChanged() =
        runTest {
            labelSource.labels = listOf(api, bugUpper, frontend)
            val viewModel = loaded()
            viewModel.onAction(CardDetailAction.EditLabelsClick)

            viewModel.onAction(CardDetailAction.PickerToggle(api.id))

            assertThat(viewModel.now.isChanged).isTrue()
        }

    // tests.md: mob-card-detail-ui C17
    @Test
    fun errorsAreHiddenUntilTheFirstSaveThenLive() =
        runTest {
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.onAction(TitleChange(""))
            assertThat(viewModel.now.titleError).isNull()

            viewModel.onAction(SaveClick)
            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")
            assertThat(repository.updateCalls).isEmpty()
            assertThat(events).isEmpty()

            viewModel.onAction(TitleChange("a"))
            assertThat(viewModel.now.titleError).isNull()

            viewModel.onAction(TitleChange(""))
            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")

            viewModel.onAction(SaveClick)
            assertThat(repository.updateCalls).isEmpty()
            assertThat(events).isEmpty()
        }

    // tests.md: mob-card-detail-ui C18
    @Test
    fun bothFieldsMustBeFixedBeforeTheSave() =
        runTest {
            val viewModel = loaded()
            viewModel.act(TitleChange(""), DescriptionChange("a\u0000"), SaveClick)
            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")
            assertThat(viewModel.now.descriptionError.text).isEqualTo("Remove control characters.")
            assertThat(repository.updateCalls).isEmpty()

            viewModel.act(TitleChange("Fixed"), SaveClick)
            assertThat(viewModel.now.titleError).isNull()
            assertThat(viewModel.now.descriptionError).isNotNull()
            assertThat(repository.updateCalls).isEmpty()

            viewModel.onAction(DescriptionChange("ok"))
            assertThat(viewModel.now.titleError).isNull()
            assertThat(viewModel.now.descriptionError).isNull()

            viewModel.onAction(SaveClick)
            assertThat(repository.updateCalls.size).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui C21
    @Test
    fun unchangedSaveClosesWithoutARequest() =
        runTest {
            val viewModel = loaded()
            val events = events(viewModel)
            val states = states(viewModel)

            viewModel.act(TitleChange(SAMPLE_TITLE + "  "), SaveClick)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(repository.updateCalls).isEmpty()
            assertThat(states.map { it.isSaving }).doesNotContain(true)
        }

    // tests.md: mob-card-detail-ui C22
    @Test
    fun changedSaveSendsNormalizedValuesOnceAndCloses() =
        runTest {
            labelSource.labels = listOf(api, bugUpper, frontend, bug)
            val gate = repository.gateUpdate()
            val viewModel = loaded()
            val events = events(viewModel)
            val rawTitle = "  New Café "

            viewModel.act(
                TitleChange(rawTitle),
                DescriptionChange("a\r\nb  "),
                CardDetailAction.EditLabelsClick,
                CardDetailAction.PickerToggle(bug.id),
                CardDetailAction.PickerClose,
                SaveClick,
            )

            assertThat(repository.updateCalls).containsExactly(
                sampleCardId to CardUpdate("New Café", "a\nb", setOf(api.id, bugUpper.id, frontend.id, bug.id)),
            )
            assertThat(viewModel.now.isSaving).isTrue()
            assertThat(viewModel.now.title).isEqualTo(rawTitle)

            gate.complete(Unit)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(toasts.messages).isEmpty()
            assertThat(viewModel.now.isSaving).isFalse()
        }

    private fun saveWith(result: Result.Error<CardSaveError>): CardDetailViewModel {
        repository.updateResults += result
        return loaded().also { it.act(TitleChange("New title"), SaveClick) }
    }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun saveNotFoundReportsTheMissingCard() =
        runTest {
            repository.updateResults += Result.Error(CardSaveError.NotFound)
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(TitleChange("New title"), SaveClick)

            assertThat(toastTexts).containsExactly("This card no longer exists.")
            assertThat(events).containsExactly(CardDetailEvent.CardMissing(sampleCardId.toString()))
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun serverRequiredTitleShowsUnderTheTitle() =
        runTest {
            repository.updateResults +=
                Result.Error(CardSaveError.InvalidFields(title = NameError.Required, description = null))
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(TitleChange("New title"), SaveClick)

            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")
            assertThat(viewModel.now.descriptionError).isNull()
            assertThat(toasts.messages).isEmpty()
            assertThat(events).isEmpty()
            assertThat(viewModel.now.isSaving).isFalse()
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun serverDescriptionLengthUsesTheGroupedMax() =
        runTest {
            val viewModel =
                saveWith(
                    Result.Error(
                        CardSaveError.InvalidFields(title = null, description = MultiLineTextError.TooLong(10_000)),
                    ),
                )

            assertThat(viewModel.now.descriptionError.text).isEqualTo("Use at most 10,000 characters.")
            assertThat(toasts.messages).isEmpty()
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun serverTitleLengthUsesTheServerMax() =
        runTest {
            val viewModel =
                saveWith(Result.Error(CardSaveError.InvalidFields(title = NameError.TooLong(150), description = null)))

            assertThat(viewModel.now.titleError.text).isEqualTo("Use at most 150 characters.")
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun serverDescriptionLengthUsesTheServerMax() =
        runTest {
            val viewModel =
                saveWith(
                    Result.Error(
                        CardSaveError.InvalidFields(title = null, description = MultiLineTextError.TooLong(5_000)),
                    ),
                )

            assertThat(viewModel.now.descriptionError.text).isEqualTo("Use at most 5,000 characters.")
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun unknownServerRuleShowsTheSaveToastAndKeepsTheEdits() =
        runTest {
            repository.updateResults +=
                Result.Error(CardSaveError.InvalidFields(title = null, description = null, hasUnknownRule = true))
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(TitleChange("New title"), SaveClick)

            assertThat(toastTexts).containsExactly(saveFailedToast)
            assertThat(viewModel.now.titleError).isNull()
            assertThat(viewModel.now.descriptionError).isNull()
            assertThat(viewModel.now.title).isEqualTo("New title")
            assertThat(events).isEmpty()
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun knownAndUnknownServerRulesShowTheErrorAndTheToast() =
        runTest {
            val viewModel =
                saveWith(
                    Result.Error(
                        CardSaveError.InvalidFields(
                            title = NameError.Required,
                            description = null,
                            hasUnknownRule = true,
                        ),
                    ),
                )

            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")
            assertThat(toastTexts).containsExactly(saveFailedToast)
        }

    // tests.md: mob-card-detail-ui C23
    @Test
    fun networkFailureKeepsTheFormAndShowsTheToast() =
        runTest {
            repository.updateResults += Result.Error(CardSaveError.Failed(DataError.Network.NO_INTERNET))
            val viewModel = loaded()
            val events = events(viewModel)

            viewModel.act(TitleChange("New title"), SaveClick)

            assertThat(toastTexts).containsExactly(saveFailedToast)
            assertThat(events).isEmpty()
            assertThat(viewModel.now.title).isEqualTo("New title")
            assertThat(viewModel.now.isChanged).isTrue()
            assertThat(viewModel.now.isSaving).isFalse()
        }

    // tests.md: mob-card-detail-ui C24
    @Test
    fun everythingIsIgnoredWhileSaving() =
        runTest {
            val gate = repository.gateUpdate()
            val viewModel = loaded()
            val events = events(viewModel)
            viewModel.act(TitleChange("New title"), SaveClick)
            assertThat(viewModel.now.isSaving).isTrue()

            viewModel.act(
                SaveClick,
                TitleChange("x"),
                DescriptionChange("x"),
                CardDetailAction.EditLabelsClick,
                CardDetailAction.DeleteClick,
                CardDetailAction.CloseClick,
                CardDetailAction.RequestLeave,
            )

            assertThat(viewModel.now.title).isEqualTo("New title")
            assertThat(viewModel.now.description).isEqualTo("Rotate once.")
            assertThat(viewModel.now.picker).isNull()
            assertThat(viewModel.now.dialog).isNull()
            assertThat(events).isEmpty()

            gate.complete(Unit)

            assertThat(events).containsExactly(CardDetailEvent.Close)
            assertThat(repository.updateCalls.size).isEqualTo(1)
        }

    // tests.md: mob-card-detail-ui C51
    @Test
    fun serverErrorsClearOnTheNextEditOfTheirOwnField() =
        runTest {
            val viewModel =
                saveWith(
                    Result.Error(
                        CardSaveError.InvalidFields(
                            title = NameError.TooLong(150),
                            description = MultiLineTextError.InvalidCharacter,
                        ),
                    ),
                )
            assertThat(viewModel.now.titleError.text).isEqualTo("Use at most 150 characters.")
            assertThat(viewModel.now.descriptionError.text).isEqualTo("Remove control characters.")

            viewModel.onAction(DescriptionChange("ok"))
            assertThat(viewModel.now.descriptionError).isNull()
            assertThat(viewModel.now.titleError.text).isEqualTo("Use at most 150 characters.")

            viewModel.onAction(TitleChange("New title!"))
            assertThat(viewModel.now.titleError).isNull()

            viewModel.onAction(TitleChange(""))
            assertThat(viewModel.now.titleError.text).isEqualTo("Enter a title.")

            viewModel.act(TitleChange("Fine"), SaveClick)
            assertThat(repository.updateCalls.size).isEqualTo(2)
        }
}
