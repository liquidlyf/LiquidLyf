package io.github.liquidlyf.feature.account

import androidx.annotation.StringRes
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.liquidlyf.R
import io.github.liquidlyf.core.data.session.SessionState
import io.github.liquidlyf.core.designsystem.LiquidLyfTheme
import io.github.liquidlyf.core.util.AppError
import io.github.liquidlyf.testing.FakeAccountDeleter
import io.github.liquidlyf.testing.FakeAuthRepository
import io.github.liquidlyf.testing.FakeSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A51 on the phone: "Couldn't finish deleting your account" says how to finish when Firebase wants a
 * fresh sign-in, with no Retry (it can't help): Google-only with Google, a password account with the
 * password. The way out is "Sign out" on both (the maintainer, 21 Nov). Any other error keeps Retry.
 */
@RunWith(AndroidJUnit4::class)
class DeletingPageTest {

    @get:Rule
    val compose = createComposeRule()

    private fun str(@StringRes id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(failWith: AppError, google: Boolean) {
        val auth = FakeAuthRepository().apply {
            if (google) {
                runBlocking { signInWithGoogle("nusrat") }
            } else {
                accounts["nusrat@example.test"] = FakeAuthRepository.Account("me", "secret123", "Nusrat", verified = true)
                runBlocking { signInEmail("nusrat@example.test", "secret123") }
            }
        }
        val vm = DeletingAccountViewModel(
            auth, FakeAccountDeleter().apply { this.failWith = failWith }, FakeSessionManager(SessionState.DeletingAccount(auth.authState.value!!)),
        )
        compose.setContent { LiquidLyfTheme { DeletingAccountRoute(viewModel = vm) } }
        compose.waitUntil(5_000) { compose.onAllNodesWithText(str(R.string.deleting_failed_title)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun count(@StringRes text: Int) = compose.onAllNodes(hasText(str(text)) and hasClickAction()).fetchSemanticsNodes().size

    private fun shown(@StringRes text: Int) = compose.onAllNodesWithText(str(text)).fetchSemanticsNodes().size

    @Test
    fun aPasswordAccount_finishesWithItsPassword_signOutAsTheWayOut() {
        show(AppError.RecentLoginRequired, google = false)
        assertEquals(1, shown(R.string.deleting_finish_password))
        assertEquals(1, count(R.string.action_delete_account))
        assertEquals(1, count(R.string.action_sign_out))
        assertEquals(0, count(R.string.action_forgot_password))
        assertEquals(0, count(R.string.action_retry))
    }

    @Test
    fun aGoogleOnlyAccount_finishesWithGoogle_signOutAsTheWayOut() {
        show(AppError.RecentLoginRequired, google = true)
        assertEquals(1, shown(R.string.deleting_finish_google))
        assertEquals(1, count(R.string.action_continue_with_google))
        assertEquals(1, count(R.string.action_sign_out))
        assertEquals(0, count(R.string.action_retry))
    }

    @Test
    fun anyOtherError_keepsRetry() {
        show(AppError.Network, google = false)
        assertEquals(1, count(R.string.action_retry))
        assertEquals(1, count(R.string.action_sign_out))
        assertEquals(0, shown(R.string.deleting_finish_password))
    }
}
