package com.example.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.SyncStatus
import com.sebasdiamont.veyra.feature.home.AccountScreen
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import com.sebasdiamont.veyra.feature.home.HomeViewModel
import com.sebasdiamont.veyra.feature.home.PendingUnownedClaim
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeAuthAndClaimFlowTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `sign in shows loading and errors, and declining claim preserves unowned data across sign out`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()

      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        repo.saveBookmarkForOwner(null, "Local Bookmark", "https://local.example")
        repo.recordVisitForOwner(null, "Local History", "https://local-history.example")
        repo.saveBookmark(
          BookmarkEntity(
            ownerUid = "uid_alpha",
            title = "Alpha Bookmark",
            url = "https://alpha.example",
            createdAtMillis = 10L,
            updatedAtMillis = 10L,
            syncState = SyncState.SYNCED,
          )
        )
        repo.saveBookmark(
          BookmarkEntity(
            ownerUid = "uid_beta",
            title = "Beta Bookmark",
            url = "https://beta.example",
            createdAtMillis = 10L,
            updatedAtMillis = 10L,
            syncState = SyncState.SYNCED,
          )
        )

        val gateway = ControllableAuthGateway()
        val viewModel =
          HomeViewModel(
            geckoRuntimeProvider = GeckoRuntimeProvider(context),
            localBrowserRepository = repo,
            authSessionProvider = gateway,
            cloudSyncGateway = gateway,
            appVersionName = "0.1.0",
            applicationId = "com.sebasdiamont.veyra",
          )

        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // 1. Auth error surfaced and dismissible while staying SignedOut
        gateway.nextSignInResult =
          CompletableDeferred(
            Result.failure(IllegalStateException("No hay cuenta de Google disponible."))
          )
        viewModel.signInWithGoogle(context)
        advanceUntilIdle()

        var state = viewModel.uiState.value
        assertFalse(state.isAuthBusy)
        assertEquals("No hay cuenta de Google disponible.", state.authErrorMessage)
        assertEquals(AuthSessionState.SignedOut, state.authSessionState)

        viewModel.dismissAuthError()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.authErrorMessage)

        // 2. Pending Google Sign-In shows loading state until completion
        val deferredSignIn = CompletableDeferred<Result<AuthSessionState.SignedIn>>()
        gateway.nextSignInResult = deferredSignIn
        viewModel.signInWithGoogle(context)
        // Run up to suspension point inside signInWithGoogle
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isAuthBusy)

        val alphaSession =
          AuthSessionState.SignedIn(
            uid = "uid_alpha",
            displayName = "Sebas Alpha",
            email = "alpha@veyra.dev",
          )
        gateway.completeSignIn(deferredSignIn, alphaSession)
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertFalse(state.isAuthBusy)
        assertEquals(alphaSession, state.authSessionState)
        assertEquals(1, state.bookmarkCount)
        assertEquals(0, state.historyCount)

        // Unowned data prompt is surfaced explicitly
        val claim = state.pendingUnownedClaim
        assertNotNull(claim)
        assertEquals("uid_alpha", claim?.ownerUid)
        assertEquals(1, claim?.unownedBookmarkCount)
        assertEquals(1, claim?.unownedHistoryCount)

        // 3. Decline claim: prompt closes, unowned data is NOT deleted, other accounts untouched
        viewModel.declineClaimUnownedData()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertNull(state.pendingUnownedClaim)
        assertTrue(state.isUnownedClaimDeclinedForSession)
        assertEquals(1, state.unownedBookmarkCount)
        assertEquals(1, state.unownedHistoryCount)
        assertEquals(1, repo.observeBookmarkCountForOwner(null).first())
        assertEquals(1, repo.observeHistoryCountForOwner(null).first())
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_beta").first())

        // 4. Sign out: returns to local unowned scope with all data intact
        viewModel.signOut()
        advanceUntilIdle()

        state = viewModel.uiState.value
        assertEquals(AuthSessionState.SignedOut, state.authSessionState)
        assertNull(state.activeOwnerUid)
        assertEquals(1, state.bookmarkCount)
        assertEquals(1, state.historyCount)
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_beta").first())

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `switching accounts prompts new account and confirms claim without mixing prior account data`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()

      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        repo.saveBookmarkForOwner(null, "Local Bookmark", "https://local.example")
        repo.recordVisitForOwner(null, "Local Visit", "https://local-visit.example")
        repo.saveBookmark(
          BookmarkEntity(
            ownerUid = "uid_alpha",
            title = "Alpha Exclusive",
            url = "https://alpha.example",
            createdAtMillis = 10L,
            updatedAtMillis = 10L,
            syncState = SyncState.SYNCED,
          )
        )

        val gateway = ControllableAuthGateway()
        val viewModel =
          HomeViewModel(
            geckoRuntimeProvider = GeckoRuntimeProvider(context),
            localBrowserRepository = repo,
            authSessionProvider = gateway,
            cloudSyncGateway = gateway,
            appVersionName = "0.1.0",
            applicationId = "com.sebasdiamont.veyra",
          )

        val collectJob = launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Account Alpha signs in and declines claiming local data
        gateway.setSignedIn(
          AuthSessionState.SignedIn("uid_alpha", "Alpha", "alpha@veyra.dev")
        )
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.pendingUnownedClaim)
        viewModel.declineClaimUnownedData()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pendingUnownedClaim)

        // Account Beta signs in directly: Beta gets its own claim prompt for unowned local rows
        gateway.setSignedIn(
          AuthSessionState.SignedIn("uid_beta", "Beta", "beta@veyra.dev")
        )
        advanceUntilIdle()
        val betaStateBeforeClaim = viewModel.uiState.value
        assertEquals("uid_beta", betaStateBeforeClaim.activeOwnerUid)
        assertEquals(0, betaStateBeforeClaim.bookmarkCount)
        assertEquals("uid_beta", betaStateBeforeClaim.pendingUnownedClaim?.ownerUid)

        // Beta confirms claim -> unowned rows move to Beta; Alpha keeps only Alpha's row
        viewModel.confirmClaimUnownedData()
        advanceUntilIdle()

        val betaStateAfterClaim = viewModel.uiState.value
        assertNull(betaStateAfterClaim.pendingUnownedClaim)
        assertEquals(0, betaStateAfterClaim.unownedBookmarkCount)
        assertEquals(0, betaStateAfterClaim.unownedHistoryCount)
        assertEquals(1, betaStateAfterClaim.bookmarkCount)
        assertEquals(1, betaStateAfterClaim.historyCount)
        assertNotNull(betaStateAfterClaim.authStatusNotice)
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `account screen renders real auth controls, account info, and claim confirmation dialog`() {
    var signInClicks = 0
    var signOutClicks = 0
    var confirmClicks = 0
    var declineClicks = 0
    var dismissErrorClicks = 0

    val uiState =
      MutableStateFlow(
        HomeUiState(
          engineVersion = "162.0",
          authSessionState = AuthSessionState.SignedOut,
          authErrorMessage = "Error de prueba de Google",
          appVersionName = "0.1.0",
          applicationId = "com.sebasdiamont.veyra",
        )
      )

    composeTestRule.setContent {
      val state by uiState.collectAsState()
      VeyraTheme(themeMode = VeyraThemeMode.LIGHT) {
        AccountScreen(
          uiState = state,
          onSignInWithGoogle = { signInClicks++ },
          onSignOut = { signOutClicks++ },
          onConfirmClaimUnownedData = { confirmClicks++ },
          onDeclineClaimUnownedData = { declineClicks++ },
          onDismissAuthError = { dismissErrorClicks++ },
        )
      }
    }

    composeTestRule.onNodeWithTag("auth_error_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("auth_error_dismiss_button").performClick()
    assertEquals(1, dismissErrorClicks)

    composeTestRule
      .onNodeWithTag("google_sign_in_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, signInClicks)

    // Switch to SignedIn with a pending unowned claim dialog
    composeTestRule.runOnUiThread {
      uiState.value =
        HomeUiState(
          engineVersion = "162.0",
          activeOwnerUid = "uid_alpha",
          isOwnerDataReady = true,
          authSessionState =
            AuthSessionState.SignedIn(
              uid = "uid_alpha",
              displayName = "Sebas Veyra",
              email = "sebas@veyra.dev",
            ),
          pendingUnownedClaim =
            PendingUnownedClaim(
              ownerUid = "uid_alpha",
              accountLabel = "sebas@veyra.dev",
              unownedBookmarkCount = 2,
              unownedHistoryCount = 3,
            ),
          appVersionName = "0.1.0",
          applicationId = "com.sebasdiamont.veyra",
        )
    }

    composeTestRule.onNodeWithTag("claim_unowned_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("claim_unowned_decline_button").performClick()
    assertEquals(1, declineClicks)
    composeTestRule.onNodeWithTag("claim_unowned_confirm_button").performClick()
    assertEquals(1, confirmClicks)

    // Dismiss dialog and verify active account info + sign-out button
    composeTestRule.runOnUiThread {
      uiState.value = uiState.value.copy(pendingUnownedClaim = null)
    }
    composeTestRule.onNodeWithText("Sebas Veyra").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("sebas@veyra.dev").performScrollTo().assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("google_sign_out_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, signOutClicks)
  }

  @Test
  fun `home screen moves sign-in and personalize cards out and opens tabs and account screens`() {
    var openAccountClicks = 0
    var openTabsClicks = 0

    composeTestRule.setContent {
      VeyraTheme(themeMode = VeyraThemeMode.LIGHT) {
        HomeScreen(
          uiState =
            HomeUiState(
              engineVersion = "162.0",
              authSessionState = AuthSessionState.SignedOut,
              appVersionName = "0.1.0",
              applicationId = "com.sebasdiamont.veyra",
            ),
          themeMode = VeyraThemeMode.LIGHT,
          onCycleThemeMode = {},
          openTabCount = 3,
          onOpenAccount = { openAccountClicks++ },
          onOpenTabs = { openTabsClicks++ },
        )
      }
    }

    assertTrue(composeTestRule.onAllNodesWithTag("status_card_firebase").fetchSemanticsNodes().isEmpty())
    assertTrue(composeTestRule.onAllNodesWithTag("home_quick_settings").fetchSemanticsNodes().isEmpty())

    composeTestRule.onNodeWithTag("home_tabs_button").assertIsDisplayed().performClick()
    assertEquals(1, openTabsClicks)
    composeTestRule.onNodeWithTag("home_view_tabs_pill").assertIsDisplayed().performClick()
    assertEquals(2, openTabsClicks)
    composeTestRule.onNodeWithTag("home_account_avatar_button").assertIsDisplayed().performClick()
    assertEquals(1, openAccountClicks)
  }
}

private class ControllableAuthGateway : AuthSessionProvider, CloudSyncGateway {
  private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.SignedOut)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  var nextSignInResult: CompletableDeferred<Result<AuthSessionState.SignedIn>> =
    CompletableDeferred(
      Result.success(AuthSessionState.SignedIn("uid_default", "User", "user@veyra.dev"))
    )

  fun setSignedIn(session: AuthSessionState.SignedIn) {
    _sessionState.value = session
  }

  fun completeSignIn(
    deferred: CompletableDeferred<Result<AuthSessionState.SignedIn>>,
    session: AuthSessionState.SignedIn,
  ) {
    _sessionState.value = session
    deferred.complete(Result.success(session))
  }

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    nextSignInResult.await().also { result ->
      result.onSuccess { _sessionState.value = it }
    }

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.SignedOut
  }

  override suspend fun requestSync(): Result<Unit> = Result.success(Unit)
}
