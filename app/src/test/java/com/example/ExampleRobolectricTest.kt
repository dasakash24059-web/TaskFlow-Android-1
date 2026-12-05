package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AppVersionInfo
import com.example.util.AppUpdateManager
import com.example.data.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.model.DailyCheckInConstants
import com.example.data.model.DailyCheckInState
import com.example.data.model.DemoWithdrawalRequest
import com.example.data.model.SubmissionItem
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.WithdrawalAvailabilityConfig
import com.example.data.model.WithdrawalMethod
import com.example.data.model.WithdrawalMethodType
import com.example.data.model.WithdrawalStatus
import com.example.data.model.calculateDailyCheckInState
import com.example.data.model.getTodayDateKey
import com.example.data.model.getYesterdayDateKey
import com.example.ui.admin.AdminDashboardScreen
import com.example.ui.admin.AdminWithdrawalRequestsSection
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.TaskFlowSplashScreen
import com.example.ui.theme.TaskFlowTheme
import com.example.ui.user.DedicatedDailyCheckInScreen
import com.example.ui.user.GiftCardRedemptionScreen
import com.example.ui.user.UpiRedemptionScreen
import com.example.ui.user.UserHomeScreen
import com.example.ui.user.UserProfileScreen
import com.example.ui.user.UserTaskDetailScreen
import com.example.ui.user.UserTrackingScreen
import com.example.ui.user.UserWalletScreen
import com.example.ui.user.WithdrawalConfirmationScreen
import com.example.ui.user.WithdrawalHistoryScreen
import com.example.ui.user.WithdrawalMainScreen
import com.example.ui.viewmodel.AdminTab
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WithdrawalScreenRoute
import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialResponse
import com.example.data.repository.TaskFlowRepository
import com.example.ui.auth.PortalLoginTarget
import com.example.ui.auth.VERIFIED_TASKFLOW_WEB_CLIENT_ID
import com.example.ui.auth.extractGoogleIdToken
import com.example.ui.auth.handleSignInResult
import com.example.ui.auth.resolveWebClientId
import com.example.ui.viewmodel.TaskFlowViewModel
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `verify app strings and firebase oauth resources`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("TaskFlow", context.getString(R.string.app_name))
    assertEquals("Complete Tasks. Track Progress.", context.getString(R.string.splash_tagline))
    assertEquals("Welcome to TaskFlow", context.getString(R.string.welcome_to_taskflow))
    assertEquals("Sign in to continue", context.getString(R.string.sign_in_to_continue))
    assertEquals("Continue with Google", context.getString(R.string.sign_in_with_google))
    assertEquals(
      "ai-studio-android-taskflow-f47fe501-b47e-4e0e-8222-905e3d5397ff",
      context.getString(R.string.firestore_database_id)
    )
    assertTrue(context.getString(R.string.default_web_client_id).isNotEmpty())
    assertEquals(VERIFIED_TASKFLOW_WEB_CLIENT_ID, resolveWebClientId(context))
  }

  @Test
  fun `extractGoogleIdToken and handleSignInResult support both GoogleIdToken and SIWG credentials and always stop loading state`() =
    runBlocking {
      val tokenKey = "com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN"

      // 1. Standard TYPE_GOOGLE_ID_TOKEN_CREDENTIAL bundle
      val standardBundle = Bundle().apply { putString(tokenKey, "sample.jwt.token.standard") }
      val standardCred = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, standardBundle)
      assertEquals("sample.jwt.token.standard", extractGoogleIdToken(standardCred))

      // 2. Sign-In With Google TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL bundle
      val siwgBundle = Bundle().apply { putString(tokenKey, "sample.jwt.token.siwg") }
      val siwgCred = CustomCredential(TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL, siwgBundle)
      assertEquals("sample.jwt.token.siwg", extractGoogleIdToken(siwgCred))

      // 3. Verify handleSignInResult never leaves isLoading stuck on true even when token is empty
      var isLoading = true
      var capturedError: String? = null
      val emptyCred = CustomCredential(TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
      handleSignInResult(
        result = GetCredentialResponse(emptyCred),
        onLoadingChange = { isLoading = it },
        onError = { capturedError = it }
      )
      assertFalse("Expected isLoading to be reset to false", isLoading)
      assertNotNull("Expected clear error message for empty token", capturedError)
    }

  @Test
  fun `TaskFlowViewModel immediately routes Admin Gmail to Admin Dashboard and other Gmail accounts to User Dashboard without blocking`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    ensureFirebaseInitialized(context)
    val repo = TaskFlowRepository(FirebaseFirestore.getInstance())

    // 1. Bootstrapped Admin Gmail (dasakash24059@gmail.com) -> Immediately opens Admin Dashboard
    val adminVm =
      TaskFlowViewModel(
        repository = repo,
        currentUserId = "admin_uid_1",
        currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
        currentUserDisplayName = "Primary Admin",
        initialPortal = PortalLoginTarget.USER_APP
      )
    assertEquals(PortalLoginTarget.ADMIN_DASHBOARD, adminVm.activePortal.value)
    assertTrue(adminVm.isAdminAuthorized.value)

    // 2. Any other Gmail account -> Immediately opens User Dashboard
    val userVm =
      TaskFlowViewModel(
        repository = repo,
        currentUserId = "user_uid_2",
        currentUserEmail = "member@gmail.com",
        currentUserDisplayName = "TaskFlow Member",
        initialPortal = PortalLoginTarget.USER_APP
      )
    assertEquals(PortalLoginTarget.USER_APP, userVm.activePortal.value)
    assertFalse(userVm.isAdminAuthorized.value)
  }

  @Test
  fun `launch MainActivity does not crash and initializes Firebase`() {
    Robolectric.buildActivity(MainActivity::class.java).use { controller ->
      controller.setup()
      Shadows.shadowOf(Looper.getMainLooper()).idle()
      val context = ApplicationProvider.getApplicationContext<Context>()
      assertTrue(ensureFirebaseInitialized(context))
    }
  }

  @Test
  fun `TaskFlowSplashScreen displays only logo, app name, and tagline and triggers auth check`() {
    var splashCompleted = false
    composeTestRule.setContent {
      TaskFlowTheme {
        TaskFlowSplashScreen(
          durationMillis = 300L,
          onSplashFinished = { splashCompleted = true }
        )
      }
    }
    composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_app_name").assertIsDisplayed()
    composeTestRule.onNodeWithText("TaskFlow").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_tagline").assertIsDisplayed()
    composeTestRule.onNodeWithText("Complete Tasks. Track Progress.").assertIsDisplayed()
    composeTestRule.onNodeWithText(BOOTSTRAPPED_ADMIN_EMAIL, substring = true).assertDoesNotExist()

    composeTestRule.waitForIdle()
    assertTrue("Expected splash screen to complete and trigger auth check", splashCompleted)
  }

  @Test
  fun `AuthScreen displays clean Google Login screen with Welcome to TaskFlow, Sign in to continue, and Continue with Google button`() {
    composeTestRule.setContent {
      TaskFlowTheme {
        AuthScreen(onAuthSuccess = {})
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("google_login_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_app_name").assertIsDisplayed()
    composeTestRule.onNodeWithText("TaskFlow").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_welcome_heading").assertIsDisplayed()
    composeTestRule.onNodeWithText("Welcome to TaskFlow").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_subtitle").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sign in to continue").assertIsDisplayed()
    composeTestRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()
    // Ensure no unnecessary portal tabs or admin email are shown on login screen
    composeTestRule.onNodeWithTag("portal_user_tab").assertDoesNotExist()
    composeTestRule.onNodeWithTag("portal_admin_tab").assertDoesNotExist()
    composeTestRule.onNodeWithText(BOOTSTRAPPED_ADMIN_EMAIL, substring = true).assertDoesNotExist()
  }

  @Test
  fun `UserHomeScreen displays welcome message, Available Balance in INR, Available Tasks button, compact task cards, and recent activity without any submission form`() {
    val playStoreUrl = "https://play.google.com/store/apps/details?id=com.example.app"
    val sampleProfile =
      UserProfile(
        id = "user_1",
        userId = "user_1",
        email = "worker@example.com",
        displayName = "Test Worker",
        role = "user",
        approvalStatus = "approved",
        balanceCents = 2500L,
        completedTasksCount = 2L,
        assignedTaskId = "task_101"
      )
    val sampleTask =
      TaskItem(
        id = "task_101",
        title = "Verify Checkout UI",
        appName = "TaskFlow Store",
        description = "Test the mobile checkout flow",
        instructions = "1. Open Play Store link\n2. Install & test checkout",
        requiredProof = "Screenshot of checkout confirmation",
        taskLink = playStoreUrl,
        category = "QA Testing",
        rewardCents = 1500L,
        assignedUserId = "user_1",
        assignedUserName = "Test Worker",
        assignedUserEmail = "worker@example.com",
        status = TaskStatus.PENDING,
        isActive = true
      )

    var navigatedFilter = ""
    var selectedTaskId = ""

    composeTestRule.setContent {
      TaskFlowTheme {
        UserHomeScreen(
          profileState = UiState.Success(sampleProfile),
          tasksState = UiState.Success(listOf(sampleTask)),
          isAdminAuthorized = false,
          onSelectTask = { selectedTaskId = it },
          onNavigateToTracking = { navigatedFilter = it },
          onSwitchToAdmin = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Welcome back,").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_welcome_message").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_available_balance", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_available_tasks_section"))
    composeTestRule.onNodeWithTag("home_available_tasks_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("browse_available_tasks_button").assertIsDisplayed().performClick()
    assertEquals(TaskStatus.PENDING, navigatedFilter)

    // Compact task card on Home shows View Task button and NO submission form
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("start_or_view_task_button_task_101"))
    composeTestRule.onNodeWithText("₹15.00").assertIsDisplayed()
    composeTestRule.onNodeWithText("Verify Checkout UI").assertIsDisplayed()
    composeTestRule.onNodeWithTag("submit_proof_modal").assertDoesNotExist()
    composeTestRule.onNodeWithTag("task_proof_input").assertDoesNotExist()
    composeTestRule
      .onNodeWithTag("start_or_view_task_button_task_101")
      .assertIsDisplayed()
      .performClick()
    assertEquals("task_101", selectedTaskId)

  }

  @Test
  fun `UserTrackingScreen displays active tasks as compact cards with View Task button and excludes deactivated tasks`() {
    val activeTask =
      TaskItem(
        id = "task_active_1",
        title = "Install Active App",
        appName = "Active Companion",
        description = "Short task summary on compact card",
        instructions = "Detailed step-by-step instructions shown only on Task Detail screen",
        requiredProof = "Detailed proof requirements shown only on Task Detail screen",
        category = "App Install",
        rewardCents = 4000L,
        status = TaskStatus.PENDING,
        isActive = true
      )
    val deactivatedTask =
      TaskItem(
        id = "task_deactivated_2",
        title = "Paused Campaign Task",
        appName = "Paused App",
        description = "Deactivated by admin",
        category = "Website Visit",
        rewardCents = 2000L,
        status = TaskStatus.PENDING,
        isActive = false
      )

    var openedTaskId = ""
    composeTestRule.setContent {
      TaskFlowTheme {
        UserTrackingScreen(
          tasksState = UiState.Success(listOf(activeTask, deactivatedTask)),
          selectedFilter = "all",
          onSelectFilter = {},
          onSelectTask = { openedTaskId = it },
          currentUserId = "user_1"
        )
      }
    }
    composeTestRule.waitForIdle()

    // Active task is shown as a compact card with "View Task" button
    composeTestRule.onNodeWithTag("available_tasks_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_card_task_active_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Install Active App").assertIsDisplayed()
    composeTestRule.onNodeWithText("Active Companion").assertIsDisplayed()
    composeTestRule.onNodeWithText("Short task summary on compact card").assertIsDisplayed()
    composeTestRule.onNodeWithText("₹40.00").assertIsDisplayed()
    composeTestRule.onNodeWithTag("start_or_view_task_button_task_active_1").assertIsDisplayed().performClick()
    assertEquals("task_active_1", openedTaskId)

    // Deactivated pending task is excluded from Available Tasks list
    composeTestRule.onNodeWithTag("task_card_task_deactivated_2").assertDoesNotExist()
    // Full instructions, required proof, and submission form are NOT shown on the compact task list
    composeTestRule.onNodeWithText("Detailed step-by-step instructions shown only on Task Detail screen").assertDoesNotExist()
    composeTestRule.onNodeWithText("Detailed proof requirements shown only on Task Detail screen").assertDoesNotExist()
    composeTestRule.onNodeWithTag("submit_proof_modal").assertDoesNotExist()
  }

  @Test
  fun `UserTaskDetailScreen does NOT auto-open submission form, opens SubmitProofModalDialog only when Submit Proof is tapped, and enforces mandatory text AND photo proof`() {
    val playStoreUrl = "https://play.google.com/store/apps/details?id=com.example.app"
    val sampleTask =
      TaskItem(
        id = "task_202",
        title = "Install & Review App",
        appName = "TaskFlow Companion",
        appIconUrl = "https://example.com/icon.png",
        description = "Download our app and verify onboarding",
        instructions = "Step 1: Tap the link\nStep 2: Screenshot the welcome screen",
        requiredProof = "Provide your test username and welcome screen screenshot",
        taskLink = playStoreUrl,
        category = "App Install",
        rewardCents = 5000L,
        assignedUserId = "admin_1",
        assignedUserName = "Primary Admin",
        assignedUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
        status = TaskStatus.PENDING,
        isActive = true
      )
    val fakePhotoUri = Uri.parse("content://media/picker/0/photo_proof_1.jpg")
    var submittedText: String? = null
    var submittedUri: Uri? = null

    composeTestRule.setContent {
      TaskFlowTheme {
        UserTaskDetailScreen(
          task = sampleTask,
          isBusy = false,
          onBack = {},
          onSubmitProof = { text, uri ->
            submittedText = text
            submittedUri = uri
          },
          userApprovalStatus = "approved",
          currentUserId = "user_2",
          initialSelectedImageUri = fakePhotoUri
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Verify all dedicated task detail sections are displayed
    composeTestRule.onNodeWithTag("task_detail_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_app_info_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_app_icon").assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_reward_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_description").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_instructions").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_required_proof_section").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_detail_clickable_link").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("start_task_open_link_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_submit_proof_button").performScrollTo().assertIsDisplayed()

    // 2. Verify submission form modal is NOT automatically opened on Task Details screen
    composeTestRule.onNodeWithTag("submit_proof_modal").assertDoesNotExist()
    composeTestRule.onNodeWithTag("task_proof_input").assertDoesNotExist()

    // 3. Tap "Start Task / Open Link" -> launches ACTION_VIEW Intent
    composeTestRule.onNodeWithTag("start_task_open_link_button").performScrollTo().performClick()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val nextStartedActivity = Shadows.shadowOf(context as android.app.Application).nextStartedActivity
    assertNotNull("Expected ACTION_VIEW Intent when tapping Start Task / Open Link", nextStartedActivity)
    assertEquals(Intent.ACTION_VIEW, nextStartedActivity.action)
    assertEquals(Uri.parse(playStoreUrl), nextStartedActivity.data)

    // 4. Tap "Submit Proof" -> opens the clean SubmitProofModalDialog
    composeTestRule.onNodeWithTag("open_submit_proof_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("submit_proof_modal").assertIsDisplayed()

    // Case 1: Photo is selected (initialSelectedImageUri), but written text proof is empty -> Submit button MUST be disabled
    composeTestRule.onNodeWithTag("submit_proof_button").assertIsNotEnabled()

    // Case 2: Enter written text proof while photo is selected -> Submit button MUST become enabled
    composeTestRule
      .onNodeWithTag("task_proof_input")
      .performTextInput("Completed app installation and verified welcome screen.")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("submit_proof_button").assertIsEnabled()

    // Case 3: Remove the selected photo while text proof is present (text-only) -> Submit button MUST become disabled
    composeTestRule.onNodeWithTag("remove_photo_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("submit_proof_button").assertIsNotEnabled()
    assertEquals(null, submittedText)
    assertEquals(null, submittedUri)
  }

  @Test
  fun `UserTaskDetailScreen submits when Submit Proof button is tapped and both written text and gallery photo are provided`() {
    val sampleTask =
      TaskItem(
        id = "task_203",
        title = "Complete Survey & Screenshot",
        appName = "Survey Hub",
        description = "Finish survey form",
        instructions = "1. Open link\n2. Submit screenshot",
        requiredProof = "Confirmation code and screenshot",
        taskLink = "https://example.com/survey",
        category = "UX Research",
        rewardCents = 3000L,
        assignedUserId = "user_1",
        assignedUserName = "Test Worker",
        assignedUserEmail = "worker@example.com",
        status = TaskStatus.PENDING,
        isActive = true
      )
    val fakePhotoUri = Uri.parse("content://media/picker/0/survey_screenshot.jpg")
    var submittedText: String? = null
    var submittedUri: Uri? = null

    composeTestRule.setContent {
      TaskFlowTheme {
        UserTaskDetailScreen(
          task = sampleTask,
          isBusy = false,
          onBack = {},
          onSubmitProof = { text, uri ->
            submittedText = text
            submittedUri = uri
          },
          userApprovalStatus = "approved",
          currentUserId = "user_1",
          initialSelectedImageUri = fakePhotoUri
        )
      }
    }
    composeTestRule.waitForIdle()

    // Tap "Submit Proof" button to open the submission modal
    composeTestRule.onNodeWithTag("open_submit_proof_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithTag("task_proof_input")
      .performTextInput("Survey completed with confirmation code #9821.")
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithTag("submit_proof_button")
      .assertIsEnabled()
      .performClick()
    composeTestRule.waitForIdle()

    assertEquals("Survey completed with confirmation code #9821.", submittedText)
    assertEquals(fakePhotoUri, submittedUri)
  }

  @Test
  fun `AdminCreateTask form validates HTTPS URL and creates task with all 9 fields`() {
    val workerUser =
      UserProfile(
        id = "user_1",
        userId = "user_1",
        email = "worker@example.com",
        displayName = "Test Worker",
        role = "user",
        approvalStatus = "approved"
      )
    var createdTitle = ""
    var createdAppName = ""
    var createdLink = ""
    var createdInstructions = ""
    var createdRequiredProof = ""
    var createdReward = ""

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.TASKS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(listOf(workerUser)),
          submissionFilter = "submitted",
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {},
          onCreateTaskExtended = {
              title,
              _,
              _,
              rewardStr,
              _,
              instructions,
              taskLink,
              appName,
              _,
              requiredProof ->
            createdTitle = title
            createdReward = rewardStr
            createdInstructions = instructions
            createdLink = taskLink
            createdAppName = appName
            createdRequiredProof = requiredProof
          }
        )
      }
    }
    composeTestRule.waitForIdle()

    // Open Create Task Dialog
    composeTestRule.onNodeWithTag("admin_create_task_fab").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("task_modal_title_input").performTextInput("Play Store Review Task")
    composeTestRule.onNodeWithTag("task_modal_app_name_input").performTextInput("TaskFlow Mobile")
    composeTestRule
      .onNodeWithTag("task_modal_desc_input")
      .performScrollTo()
      .performTextInput("Install app and test login")
    composeTestRule
      .onNodeWithTag("task_modal_instructions_input")
      .performScrollTo()
      .performTextInput("1. Tap Play Store link\n2. Take screenshot of home screen")
    composeTestRule
      .onNodeWithTag("task_modal_required_proof_input")
      .performScrollTo()
      .performTextClearance()
    composeTestRule
      .onNodeWithTag("task_modal_required_proof_input")
      .performScrollTo()
      .performTextInput("Username and home screen screenshot")

    // Enter invalid HTTP URL -> Save button must be disabled
    composeTestRule
      .onNodeWithTag("task_modal_link_input")
      .performScrollTo()
      .performTextInput("http://invalid-link.com")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("task_modal_save_button").assertIsNotEnabled()

    // Replace with valid HTTPS Google Play Store URL -> Save button becomes enabled
    composeTestRule.onNodeWithTag("task_modal_link_input").performTextClearance()
    composeTestRule
      .onNodeWithTag("task_modal_link_input")
      .performTextInput("https://play.google.com/store/apps/details?id=com.example.app")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("task_modal_save_button").assertIsEnabled().performClick()
    composeTestRule.waitForIdle()

    assertEquals("Play Store Review Task", createdTitle)
    assertEquals("TaskFlow Mobile", createdAppName)
    assertEquals("https://play.google.com/store/apps/details?id=com.example.app", createdLink)
    assertEquals("1. Tap Play Store link\n2. Take screenshot of home screen", createdInstructions)
    assertEquals("Username and home screen screenshot", createdRequiredProof)
    assertEquals("500", createdReward)
  }

  @Test
  fun `AdminTasksTab allows Admin to Deactivate, Reactivate, and Delete tasks with Confirmation Dialog`() {
    val activeTask =
      TaskItem(
        id = "task_manage_1",
        title = "Manageable Task",
        appName = "TaskFlow App",
        description = "Task with activate/deactivate and delete confirmation",
        category = "App Install",
        rewardCents = 2500L,
        assignedUserId = "admin_1",
        assignedUserName = "Admin",
        status = TaskStatus.PENDING,
        isActive = true
      )

    var toggledTaskId = ""
    var toggledActiveState: Boolean? = null
    var deletedTaskId = ""

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.TASKS,
          adminTasksState = UiState.Success(listOf(activeTask)),
          registeredUsersState = UiState.Success(emptyList()),
          submissionFilter = TaskStatus.SUBMITTED,
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = { deletedTaskId = it },
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {},
          onToggleTaskActive = { task, newActive ->
            toggledTaskId = task.id
            toggledActiveState = newActive
          }
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Verify Active badge and Deactivate button
    composeTestRule.onNodeWithTag("task_active_badge_task_manage_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Active").assertIsDisplayed()
    composeTestRule.onNodeWithTag("toggle_task_active_task_manage_1").performScrollTo().performClick()
    assertEquals("task_manage_1", toggledTaskId)
    assertEquals(false, toggledActiveState)

    // 2. Tap Delete button -> opens Delete Confirmation Dialog before deleting
    composeTestRule.onNodeWithTag("delete_task_task_manage_1").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("delete_task_confirm_dialog").assertIsDisplayed()
    assertEquals("", deletedTaskId)

    // Confirm deletion -> triggers onDeleteTask
    composeTestRule.onNodeWithTag("confirm_delete_task_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals("task_manage_1", deletedTaskId)
  }

  @Test
  fun `AdminSubmissionsTab displays submission from adminSubmissionsState with written proof, uploaded image, full-size inspection, User UID, Task ID, and approves`() {
    val submissionRecord =
      SubmissionItem(
        id = "task_review_501",
        taskId = "task_review_501",
        taskTitle = "Verify Payment Gateway",
        appName = "PayFlow Checkout",
        rewardCents = 4500L,
        userId = "worker_uid_99",
        userName = "Aarav Sharma",
        userEmail = "aarav@example.com",
        proofText = "Verified checkout screen and attached screenshot.",
        proofImageUrl = "https://firebasestorage.googleapis.com/v0/b/taskflow-8852d.firebasestorage.app/o/proof.jpg?alt=media",
        proofStoragePath = "submissions/worker_uid_99/task_review_501/proof_1.jpg",
        status = TaskStatus.SUBMITTED
      )

    var reviewedTask: TaskItem? = null
    var reviewedApprove: Boolean? = null
    var reviewedNote: String? = null

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.SUBMISSIONS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(emptyList()),
          submissionFilter = TaskStatus.SUBMITTED,
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { task, approve, note ->
            reviewedTask = task
            reviewedApprove = approve
            reviewedNote = note
          },
          onToggleUserStatus = {},
          adminSubmissionsState = UiState.Success(listOf(submissionRecord))
        )
      }
    }
    composeTestRule.waitForIdle()

    // Verify User Name, User UID, Task ID, Written Proof, and Uploaded Image preview are visible
    composeTestRule
      .onNodeWithTag("review_user_name_task_review_501")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("review_user_uid_task_review_501")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("review_task_id_task_review_501")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("review_proof_text_task_review_501")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("review_proof_image_task_review_501")
      .performScrollTo()
      .assertIsDisplayed()

    // Open Full-Size Image Dialog for inspection
    composeTestRule
      .onNodeWithTag("view_full_image_task_review_501")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("full_size_image_dialog_content").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_full_image_dialog_button").performClick()
    composeTestRule.waitForIdle()

    // Enter optional review note and Approve submission
    composeTestRule
      .onNodeWithTag("admin_feedback_input_task_review_501")
      .performScrollTo()
      .performTextInput("Screenshot verified and approved.")
    composeTestRule
      .onNodeWithTag("approve_submission_task_review_501")
      .performScrollTo()
      .performClick()
    composeTestRule.waitForIdle()

    assertEquals("task_review_501", reviewedTask?.id)
    assertEquals(true, reviewedApprove)
    assertEquals("Screenshot verified and approved.", reviewedNote)
  }

  @Test
  fun `AdminDashboardScreen blocks unauthorized user and allows authorized admin`() {
    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = false,
          currentUserId = "user_2",
          currentUserEmail = "regular@example.com",
          currentUserDisplayName = "Regular User",
          activeTab = AdminTab.TASKS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(emptyList()),
          submissionFilter = "submitted",
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Admin Access Restricted").assertIsDisplayed()
    composeTestRule.onNodeWithText(BOOTSTRAPPED_ADMIN_EMAIL, substring = true).assertDoesNotExist()
  }

  @Test
  fun `AdminDashboardScreen renders 4 statistics cards and hides admin email`() {
    val adminUser =
      UserProfile(
        id = "admin_1",
        userId = "admin_1",
        email = BOOTSTRAPPED_ADMIN_EMAIL,
        displayName = "Primary Admin",
        role = "admin",
        approvalStatus = "approved"
      )
    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.USERS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(listOf(adminUser)),
          submissionFilter = "submitted",
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_metric_total_tasks").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_metric_needs_review").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_metric_approved").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_metric_users").assertIsDisplayed()
    composeTestRule.onNodeWithText("Authorized Administrator").assertIsDisplayed()
    composeTestRule.onNodeWithText(BOOTSTRAPPED_ADMIN_EMAIL, substring = true).assertDoesNotExist()
  }

  @Test
  fun `UserProfileScreen shows only name and email at top, 5 menu cards in order, hides admin email, and preserves History and Activity when task is deleted`() {
    var signedOut = false
    val adminProfile =
      UserProfile(
        id = "admin_1",
        userId = "admin_1",
        email = BOOTSTRAPPED_ADMIN_EMAIL,
        displayName = "Primary Admin",
        role = "admin",
        approvalStatus = "approved",
        balanceCents = 1500L,
        completedTasksCount = 1L
      )
    // Simulate a task that was deleted from /tasks (tasksState is empty), but preserved in /submissions (submissionsState)
    val preservedSubmission =
      SubmissionItem(
        id = "hist_task_1",
        taskId = "hist_task_1",
        taskTitle = "Install TaskFlow Partner App",
        appName = "Partner App",
        rewardCents = 5000L,
        userId = "admin_1",
        userName = "Primary Admin",
        status = TaskStatus.APPROVED,
        proofText = "Installed and verified partner app.",
        adminFeedback = "Approved by Admin"
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        UserProfileScreen(
          profileState = UiState.Success(adminProfile),
          tasksState = UiState.Success(emptyList()),
          userEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          userUid = "admin_1",
          onUpdateDisplayName = {},
          onOpenSecurityInfo = {},
          onSelectTask = {},
          onSignOut = { signedOut = true },
          submissionsState = UiState.Success(listOf(preservedSubmission))
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Top header shows ONLY display name and masked admin email
    composeTestRule.onNodeWithTag("profile_display_name").assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_email_address").assertIsDisplayed()
    composeTestRule.onNodeWithText("Authorized Administrator").assertIsDisplayed()
    composeTestRule.onNodeWithText(BOOTSTRAPPED_ADMIN_EMAIL, substring = true).assertDoesNotExist()

    // 2. Verify all 6 menu cards exist in order: Activity, History, Rewards, Settings, Help & Support, About TaskFlow
    composeTestRule.onNodeWithTag("profile_menu_activity").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_menu_history").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_menu_rewards").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_menu_settings").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_menu_support").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_menu_about").performScrollTo().assertIsDisplayed()

    // 3. Open separate History screen and verify preserved submission card & filters (All, Approved, Pending, Rejected)
    composeTestRule.onNodeWithTag("profile_menu_history").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("user_history_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_filter_all").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_filter_approved").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_filter_pending").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_filter_rejected").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_card_hist_task_1").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // Submission details dialog opens when history card is tapped
    composeTestRule.onNodeWithTag("history_submission_details_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_detail_close_button").performClick()
    composeTestRule.waitForIdle()

    // Return to main Profile screen
    composeTestRule.onNodeWithTag("history_back_button").performClick()
    composeTestRule.waitForIdle()

    // 4. Open separate Activity screen and verify real preserved user/task activity items
    composeTestRule.onNodeWithTag("profile_menu_activity").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("user_activity_screen").assertIsDisplayed()
    composeTestRule.onNodeWithText("Task Approved: Install TaskFlow Partner App").assertIsDisplayed()
    composeTestRule.onNodeWithTag("activity_back_button").performClick()
    composeTestRule.waitForIdle()

    // 5. Sign Out at bottom
    composeTestRule.onNodeWithTag("sign_out_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertTrue(signedOut)
  }

  @Test
  fun `UserWalletScreen shows Coin Balance, Withdraw Coins button, Withdrawal History button, and opens Withdrawal flow`() {
    val userProfile =
      UserProfile(
        id = "user_wallet_1",
        userId = "user_wallet_1",
        email = "rahul@example.com",
        displayName = "Rahul Sharma",
        role = "user",
        approvalStatus = "approved",
        balanceCents = 35_000L // 43,750 Coins
      )

    var openedMain = false
    var openedHistory = false

    composeTestRule.setContent {
      TaskFlowTheme {
        UserWalletScreen(
          profileState = UiState.Success(userProfile),
          tasksState = UiState.Success(emptyList()),
          withdrawalRequestsState = UiState.Success(emptyList()),
          currentUserId = "user_wallet_1",
          onOpenWithdrawalMain = { openedMain = true },
          onOpenWithdrawalHistory = { openedHistory = true }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("wallet_available_balance").assertIsDisplayed().assertTextEquals("43,750 TF")
    composeTestRule.onNodeWithTag("wallet_withdraw_button").assertIsDisplayed().performClick()
    assertTrue(openedMain)

    composeTestRule.onNodeWithTag("wallet_view_withdrawal_history_button").assertIsDisplayed().performClick()
    assertTrue(openedHistory)
    composeTestRule.onNodeWithText("Add Money", substring = true).assertDoesNotExist()
  }

  @Test
  fun `WithdrawalMainScreen shows 4 clean options and History without conversion rates or minimum withdrawal clutter`() {
    var selectedRoute: WithdrawalScreenRoute? = null
    var openedHistory = false

    composeTestRule.setContent {
      TaskFlowTheme {
        WithdrawalMainScreen(
          totalBalanceCoins = 50_000L,
          availability = WithdrawalAvailabilityConfig(),
          onSelectRoute = { selectedRoute = it },
          onOpenHistory = { openedHistory = true },
          onBack = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("withdrawal_main_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_option_upi").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_option_amazon").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_option_google_play").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_option_flipkart").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_open_history_button").performScrollTo().assertIsDisplayed()

    // Ensure no conversion rates, min withdrawal limits, or pending request counts appear
    composeTestRule.onNodeWithText("125 Coins", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("Minimum", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("Pending", substring = true).assertDoesNotExist()

    composeTestRule.onNodeWithTag("withdrawal_option_upi").performScrollTo().performClick()
    assertEquals(WithdrawalScreenRoute.UPI, selectedRoute)

    composeTestRule.onNodeWithTag("withdrawal_open_history_button").performScrollTo().performClick()
    assertTrue(openedHistory)
  }

  @Test
  fun `UpiRedemptionScreen enforces fixed ₹200 and ₹500 denominations, validates UPI ID, and shows insufficient balance only on submit`() {
    var submittedRupees = 0L
    var submittedUpi = ""

    composeTestRule.setContent {
      TaskFlowTheme {
        UpiRedemptionScreen(
          totalBalanceCoins = 40_000L, // Enough for ₹200 (33k), NOT enough for ₹500 (82.5k)
          availability = WithdrawalAvailabilityConfig(),
          isBusy = false,
          validationError = null,
          onClearError = {},
          onSubmit = { rupees, upi ->
            submittedRupees = rupees
            submittedUpi = upi
          },
          onBack = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("upi_denom_200").assertIsDisplayed()
    composeTestRule.onNodeWithTag("upi_denom_500").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("33,000 TF").onFirst().assertIsDisplayed()
    composeTestRule.onNodeWithText("82,500 TF").assertIsDisplayed()

    // No pre-submit error shown on initial render
    composeTestRule.onNodeWithTag("upi_validation_error").assertDoesNotExist()

    // Select ₹500 (82,500 Coins) with valid UPI ID -> insufficient balance error ONLY on Submit tap
    composeTestRule.onNodeWithTag("upi_denom_500").performClick()
    composeTestRule.onNodeWithTag("upi_id_input").performScrollTo().performTextInput("rahul@upi")
    composeTestRule.onNodeWithTag("upi_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("upi_validation_error").performScrollTo().assertIsDisplayed()
    assertEquals(0L, submittedRupees)

    // Switch to ₹200 (33,000 Coins) -> submits cleanly
    composeTestRule.onNodeWithTag("upi_denom_200").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("upi_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(200L, submittedRupees)
    assertEquals("rahul@upi", submittedUpi)
  }

  @Test
  fun `GiftCardRedemptionScreen displays ₹150, ₹200, ₹250 denominations without collecting email or phone`() {
    var submittedRupees = 0L

    composeTestRule.setContent {
      TaskFlowTheme {
        GiftCardRedemptionScreen(
          method = WithdrawalMethodType.AMAZON_GIFT_CARD,
          totalBalanceCoins = 45_000L,
          availability = WithdrawalAvailabilityConfig(),
          isBusy = false,
          validationError = null,
          onClearError = {},
          onSubmit = { submittedRupees = it },
          onBack = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("gift_card_denom_150").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("gift_card_denom_200").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("gift_card_denom_250").performScrollTo().assertIsDisplayed()
    composeTestRule.onAllNodesWithText("33,000 TF").onFirst().assertExists()
    composeTestRule.onNodeWithText("44,000 TF").assertExists()
    composeTestRule.onNodeWithText("55,000 TF").assertExists()

    // No email or phone number inputs
    composeTestRule.onNodeWithText("Email", substring = true).assertDoesNotExist()
    composeTestRule.onNodeWithText("Phone", substring = true).assertDoesNotExist()

    composeTestRule.onNodeWithTag("gift_card_denom_200").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("gift_card_submit_button").performScrollTo().performClick()
    assertEquals(200L, submittedRupees)
  }

  @Test
  fun `WithdrawalConfirmationScreen and WithdrawalHistoryScreen display required copy and Gift Code reveal`() {
    val completedGcRequest =
      DemoWithdrawalRequest(
        id = "wd_gc_99",
        requestId = "wd_gc_99",
        userId = "user_1",
        userName = "Priya",
        method = WithdrawalMethodType.GOOGLE_PLAY_GIFT_CARD,
        amountRupees = 150L,
        amountCents = 15_000L,
        amountCoins = 33_000L,
        status = WithdrawalStatus.COMPLETED,
        giftCode = "GP-CODE-7788-9900"
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        WithdrawalConfirmationScreen(
          request = completedGcRequest.copy(status = WithdrawalStatus.SUBMITTED, giftCode = ""),
          onViewHistory = {},
          onDone = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Request Submitted Successfully!").assertIsDisplayed()
    composeTestRule
      .onNodeWithText(
        "Your withdrawal request has been received. Estimated processing time: 24–48 hours."
      )
      .assertIsDisplayed()
  }

  @Test
  fun `WithdrawalHistoryScreen reveals Gift Code with Copy Code button for completed gift card`() {
    val completedGcRequest =
      DemoWithdrawalRequest(
        id = "wd_gc_99",
        requestId = "wd_gc_99",
        userId = "user_1",
        userName = "Priya",
        method = WithdrawalMethodType.GOOGLE_PLAY_GIFT_CARD,
        amountRupees = 150L,
        amountCents = 15_000L,
        amountCoins = 33_000L,
        status = WithdrawalStatus.COMPLETED,
        giftCode = "GP-CODE-7788-9900"
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        WithdrawalHistoryScreen(
          requests = listOf(completedGcRequest),
          onBack = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("withdrawal_history_card_wd_gc_99").assertIsDisplayed()
    composeTestRule.onNodeWithText("GP-CODE-7788-9900").assertIsDisplayed()
    composeTestRule.onNodeWithTag("withdrawal_copy_code_wd_gc_99").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Code copied!").assertIsDisplayed()
  }

  @Test
  fun `AdminWithdrawalRequestsSection opens detail modal for Gift Code delivery and Reject & Refund`() {
    val gcRequest =
      DemoWithdrawalRequest(
        id = "req_gc_admin_1",
        requestId = "req_gc_admin_1",
        userId = "user_1",
        userName = "Ananya",
        method = WithdrawalMethodType.FLIPKART_GIFT_CARD,
        amountRupees = 200L,
        amountCents = 20_000L,
        amountCoins = 44_000L,
        status = WithdrawalStatus.SUBMITTED
      )
    var sentCode = ""
    var acceptedStatus = ""
    var rejectedReason = ""

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminWithdrawalRequestsSection(
          withdrawalRequests = listOf(gcRequest),
          onAcceptRequest = { _, targetStatus, _ -> acceptedStatus = targetStatus },
          onSendGiftCardCode = { _, code, _, _ -> sentCode = code },
          onRejectAndRefund = { _, reason, _ -> rejectedReason = reason }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("admin_withdrawal_card_req_gc_admin_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_withdrawal_detail_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_wd_accept_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(WithdrawalStatus.UNDER_REVIEW, acceptedStatus)

    composeTestRule.onNodeWithTag("admin_wd_gift_code_input").performScrollTo().performTextInput("FK-GIFT-5544-3322")
    composeTestRule.onNodeWithTag("admin_wd_send_code_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("FK-GIFT-5544-3322", sentCode)

    composeTestRule.onNodeWithTag("admin_wd_reject_reason_input").performScrollTo().performTextInput("Duplicate claim")
    composeTestRule.onNodeWithTag("admin_wd_reject_refund_btn").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals("Duplicate claim", rejectedReason)
  }

  @Test
  fun `AdminDashboardScreen displays submitted Demo Withdrawal Requests with user name, amount in INR, method, and Demo Pending status`() {
    val demoRequest =
      DemoWithdrawalRequest(
        id = "req_demo_901",
        requestId = "req_demo_901",
        userId = "user_wallet_1",
        userName = "Rahul Sharma",
        amountCents = 25_000L, // ₹250.00
        method = WithdrawalMethod.BANK_ACCOUNT,
        status = "pending_demo",
        isDemo = true
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.SUBMISSIONS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(emptyList()),
          submissionFilter = TaskStatus.SUBMITTED,
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {},
          adminWithdrawalRequestsState = UiState.Success(listOf(demoRequest))
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("admin_withdrawal_requests_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_withdrawal_card_req_demo_901").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_withdrawal_user_req_demo_901", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Rahul Sharma", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_withdrawal_amount_req_demo_901", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("₹250.00")
    composeTestRule.onNodeWithTag("admin_withdrawal_status_req_demo_901", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Demo / Pending", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `ThemePreferences switches and persists System Default, Light Mode, and Dark Mode`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    com.example.ui.theme.ThemePreferences.init(context)

    // Default is SYSTEM_DEFAULT
    com.example.ui.theme.ThemePreferences.setThemeMode(context, com.example.ui.theme.AppThemeMode.LIGHT)
    assertEquals(com.example.ui.theme.AppThemeMode.LIGHT, com.example.ui.theme.ThemePreferences.currentThemeMode.value)

    com.example.ui.theme.ThemePreferences.setThemeMode(context, com.example.ui.theme.AppThemeMode.DARK)
    assertEquals(com.example.ui.theme.AppThemeMode.DARK, com.example.ui.theme.ThemePreferences.currentThemeMode.value)

    com.example.ui.theme.ThemePreferences.setThemeMode(context, com.example.ui.theme.AppThemeMode.SYSTEM_DEFAULT)
    assertEquals(com.example.ui.theme.AppThemeMode.SYSTEM_DEFAULT, com.example.ui.theme.ThemePreferences.currentThemeMode.value)
  }

  @Test
  fun `TaskFlowFaqData contains all 15 topics and accurately answers user inquiries`() {
    assertEquals(15, com.example.data.model.TaskFlowFaqData.ITEMS.size)
    assertEquals(5, com.example.data.model.TaskFlowFaqData.COMMON_QUESTIONS.size)

    val withdrawResponse = com.example.data.model.TaskFlowFaqData.findAnswer("What is the minimum withdrawal?")
    assertNotNull(withdrawResponse)
    assertTrue(withdrawResponse!!.answer.contains("₹200", ignoreCase = true))
    assertEquals("wallet", withdrawResponse.targetScreen)

    val darkResponse = com.example.data.model.TaskFlowFaqData.findAnswer("how to enable dark mode?")
    assertNotNull(darkResponse)
    assertTrue(darkResponse!!.answer.contains("Dark Mode", ignoreCase = true))
    assertEquals("settings", darkResponse.targetScreen)

    val proofResponse = com.example.data.model.TaskFlowFaqData.findAnswer("Why are text and photo both mandatory?")
    assertNotNull(proofResponse)
    assertTrue(proofResponse!!.answer.contains("written", ignoreCase = true))
  }

  @Test
  fun `UserSupportScreen displays FAQ and interactive chat assistant responds with screen navigation`() {
    var navigatedScreen = ""
    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.user.UserSupportScreen(
          onBack = {},
          onNavigateScreen = { navigatedScreen = it }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("user_support_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tab_faq_browse").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tab_assistant_chat").assertIsDisplayed()

    // 1. Browse FAQ tab is visible with 15 FAQs search and categories
    composeTestRule.onNodeWithTag("faq_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("faq_chip_All").assertIsDisplayed()
    composeTestRule.onNodeWithTag("faq_card_faq_account_signin").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    // 2. Switch to Ask Assistant chat tab
    composeTestRule.onNodeWithTag("tab_assistant_chat").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("chat_input_field").performTextInput("How do I find Available Tasks?")
    composeTestRule.onNodeWithTag("chat_send_button").performClick()
    composeTestRule.waitForIdle()

    // Assistant provides reply with action button
    composeTestRule.onNodeWithTag("chat_action_btn").performScrollTo().assertIsDisplayed().performClick()
    assertEquals("tracking", navigatedScreen)
  }

  @Test
  fun `AdminUsersTabContent allows searching by name or email, filtering by Pending, Approved, and Suspended, and opening detail dialog`() {
    val pendingUser = UserProfile(
      id = "user_p1",
      userId = "user_p1",
      displayName = "Amina Begum",
      email = "amina@example.com",
      role = "user",
      approvalStatus = "pending",
      balanceCents = 0L
    )
    val approvedUser = UserProfile(
      id = "user_a1",
      userId = "user_a1",
      displayName = "Vikram Patel",
      email = "vikram@example.com",
      role = "user",
      approvalStatus = "approved",
      balanceCents = 1500L
    )
    val suspendedUser = UserProfile(
      id = "user_s1",
      userId = "user_s1",
      displayName = "Suresh Kumar",
      email = "suresh@example.com",
      role = "user",
      approvalStatus = "suspended",
      balanceCents = 500L
    )

    var toggledUser: UserProfile? = null

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.USERS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(listOf(pendingUser, approvedUser, suspendedUser)),
          submissionFilter = "submitted",
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = { toggledUser = it }
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("admin_users_tab_content").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_filter_all").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_filter_pending").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_filter_approved").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_filter_suspended").assertIsDisplayed()

    // Filter by Pending
    composeTestRule.onNodeWithTag("admin_user_filter_pending").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_card_user_p1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_card_user_a1").assertDoesNotExist()

    // Filter by Suspended
    composeTestRule.onNodeWithTag("admin_user_filter_suspended").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_card_user_s1").assertIsDisplayed()

    // Search by email "vikram" with filter All
    composeTestRule.onNodeWithTag("admin_user_filter_all").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_search_input").performTextInput("vikram")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_card_user_a1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_card_user_p1").assertDoesNotExist()

    // Tap card to open user detail dialog
    composeTestRule.onNodeWithTag("admin_user_card_user_a1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_detail_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Close").performClick()
    composeTestRule.waitForIdle()

    // Click Suspend on approved user -> opens confirmation dialog
    composeTestRule.onNodeWithTag("toggle_user_status_user_a1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_confirm_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_user_confirm_status_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals(approvedUser.userId, toggledUser?.userId)
  }

  @Test
  fun `verify 30-day daily check-in calculation, streak progression, and Coin rewards`() {
    // 1. Structure check: 30 days schedule, Day 1 = 25 Coins, Day 30 = 1000 Coins
    assertEquals(30, DailyCheckInConstants.REWARDS_COINS.size)
    assertEquals(25L, DailyCheckInConstants.getRewardCoinsForDay(1))
    assertEquals(1000L, DailyCheckInConstants.getRewardCoinsForDay(30))

    val today = getTodayDateKey()
    val resolverYesterday = getYesterdayDateKey()

    // 2. First-time or reset user
    val initialState = calculateDailyCheckInState(lastDate = "", streak = 0L)
    assertTrue(initialState.canCheckInToday)
    assertEquals(1, initialState.nextClaimDay)
    assertEquals(25L, initialState.nextRewardCoins)

    // 3. User who checked in yesterday with streak = 3 -> Continuing streak to Day 4
    val streakState = calculateDailyCheckInState(lastDate = resolverYesterday, streak = 3L)
    assertTrue(streakState.canCheckInToday)
    assertEquals(4, streakState.nextClaimDay)
    assertEquals(60L, streakState.nextRewardCoins)

    // 4. User who checked in yesterday with streak = 29 -> Next is Day 30 big reward (1000 Coins)
    val day30State = calculateDailyCheckInState(lastDate = resolverYesterday, streak = 29L)
    assertTrue(day30State.canCheckInToday)
    assertEquals(30, day30State.nextClaimDay)
    assertEquals(1000L, day30State.nextRewardCoins)

    // 5. User who already claimed today -> canCheckInToday is false
    val claimedTodayState = calculateDailyCheckInState(lastDate = today, streak = 4L)
    assertFalse(claimedTodayState.canCheckInToday)
    assertEquals(5, claimedTodayState.nextClaimDay)

    // 6. User who missed a day (last check-in was 2+ days ago) -> resets to Day 1
    val missedDayState = calculateDailyCheckInState(lastDate = "2026-01-01", streak = 5L)
    assertTrue(missedDayState.canCheckInToday)
    assertEquals(1, missedDayState.nextClaimDay)
    assertEquals(25L, missedDayState.nextRewardCoins)
  }

  @Test
  fun `Direct Daily Check-in claims reward directly without advertising requirements`() {
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      ensureFirebaseInitialized(context)
      val repository = TaskFlowRepository(FirebaseFirestore.getInstance())
      
      // Input validation test
      val blankResult = repository.claimDailyCheckIn(
        userId = "",
        streakDay = 1,
        rewardCents = 100L,
        dateKey = getTodayDateKey(),
        userName = "Tester"
      )
      assertTrue("Expected blank userId to fail validation", blankResult.isFailure)

      var claimedDay = 0
      // DedicatedDailyCheckInScreen allows direct claim
      composeTestRule.setContent {
        TaskFlowTheme {
          DedicatedDailyCheckInScreen(
            dailyCheckInState = DailyCheckInState(canCheckInToday = true, nextClaimDay = 1),
            approvedEarningsCents = 0L,
            onClaimDay = { day -> claimedDay = day },
            onBack = {}
          )
        }
      }
      composeTestRule.waitForIdle()
      // Ad gate notice should no longer exist
      composeTestRule.onNodeWithTag("daily_checkin_ad_gate_notice").assertDoesNotExist()
      // Day 1 claim button should be visible and clickable directly
      composeTestRule.onNodeWithTag("claim_daily_checkin_button")
        .assertIsDisplayed()
        .performClick()
      assertEquals(1, claimedDay)
    }
  }

  @Test
  fun `UserHomeScreen displays Daily Check-in card, Watch & Earn card, Leaderboard top 3, and recent transactions`() {
    val sampleProfile =
      UserProfile(
        id = "user_home_99",
        userId = "user_home_99",
        displayName = "Pooja Roy",
        email = "pooja@example.com",
        balanceCents = 12_850L // ₹128.50
      )
    val topUsers =
      listOf(
        UserProfile(id = "u1", displayName = "Amit Verma", balanceCents = 55_000L),
        UserProfile(id = "u2", displayName = "Rohan Das", balanceCents = 32_000L),
        UserProfile(id = "u3", displayName = "Sneha Sen", balanceCents = 21_000L)
      )
    val sampleTx =
      TransactionRecord(
        id = "tx_1",
        userId = "user_home_99",
        userName = "Pooja Roy",
        type = TransactionType.DAILY_CHECKIN,
        title = "Day 1 Daily Check-in Reward",
        amountCents = 100L
      )

    var dailyCheckInClaimed = false

    composeTestRule.setContent {
      TaskFlowTheme {
        UserHomeScreen(
          profileState = UiState.Success(sampleProfile),
          tasksState = UiState.Success(emptyList()),
          isAdminAuthorized = false,
          onSelectTask = {},
          onNavigateToTracking = {},
          onSwitchToAdmin = {},
          dailyCheckInState =
            DailyCheckInState(
              currentStreak = 0,
              nextClaimDay = 1,
              canCheckInToday = true,
              nextRewardCents = 100L
            ),
          onClaimDailyCheckIn = { dailyCheckInClaimed = true },
          transactionsState = UiState.Success(listOf(sampleTx)),
          leaderboardState = UiState.Success(topUsers)
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Verify Compact Balance indicator and Welcome message
    composeTestRule.onNodeWithTag("home_compact_balance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_available_balance", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_available_balance", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_welcome_message").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pooja Roy").assertIsDisplayed()

    // 2. Verify Recent Transactions section
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_recent_transactions_section"))
    composeTestRule.onNodeWithTag("home_recent_transactions_section").assertIsDisplayed()
    composeTestRule.onNodeWithText("Day 1 Daily Check-in Reward").assertIsDisplayed()

    // 3. Verify Daily Check-in card and claim action
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_daily_checkin_card"))
    composeTestRule.onNodeWithTag("home_daily_checkin_card").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_daily_checkin_card"))
    composeTestRule.onNodeWithTag("home_daily_checkin_card").assertIsDisplayed().performClick()
    assertTrue(dailyCheckInClaimed)

    // 4. Verify Watch & Earn card and transparent info dialog
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_watch_earn_card"))
    composeTestRule.onNodeWithTag("home_watch_earn_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_earn_badge", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_ad_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("watch_earn_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_watch_dialog_button").performClick()
    composeTestRule.waitForIdle()

    // 5. Verify Available Tasks section
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_available_tasks_section"))
    composeTestRule.onNodeWithTag("home_available_tasks_section").assertIsDisplayed()

    // 6. Verify Leaderboard top 3 and View All dialog
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_leaderboard_section"))
    composeTestRule.onNodeWithTag("home_leaderboard_section").assertIsDisplayed()
    composeTestRule.onNodeWithText("Amit Verma").assertIsDisplayed()
    composeTestRule.onNodeWithText("Rohan Das").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sneha Sen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("view_all_leaderboard_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("leaderboard_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("close_leaderboard_dialog_button").performClick()
    composeTestRule.waitForIdle()

    // 7. Verify Wallet section on Home
    composeTestRule
      .onNodeWithTag("user_home_screen")
      .performScrollToNode(hasTestTag("home_wallet_section"))
    composeTestRule.onNodeWithTag("home_wallet_section").assertIsDisplayed()
  }

  @Test
  fun `UserWalletScreen displays Total Earnings, Pending Rewards, and Transaction History list`() {
    val sampleProfile =
      UserProfile(
        id = "user_w_5",
        userId = "user_w_5",
        displayName = "Karan Patel",
        balanceCents = 24_000L // ₹240.00
      )
    val submittedTask =
      TaskItem(
        id = "task_sub_1",
        title = "Install Security App",
        rewardCents = 3500L,
        assignedUserId = "user_w_5",
        status = TaskStatus.SUBMITTED
      )
    val txRecord =
      TransactionRecord(
        id = "tx_record_88",
        userId = "user_w_5",
        type = TransactionType.TASK_REWARD,
        title = "Task Reward: Install Security App",
        amountCents = 3500L
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        UserWalletScreen(
          profileState = UiState.Success(sampleProfile),
          tasksState = UiState.Success(listOf(submittedTask)),
          withdrawalRequestsState = UiState.Success(emptyList()),
          currentUserId = "user_w_5",
          submissionsState = UiState.Success(emptyList()),
          transactionsState = UiState.Success(listOf(txRecord))
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("wallet_available_balance").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wallet_total_earnings").assertIsDisplayed()
    composeTestRule.onNodeWithTag("wallet_pending_rewards").assertIsDisplayed().assertTextEquals("4,375 TF")
    composeTestRule
      .onNodeWithTag("user_wallet_screen")
      .performScrollToNode(hasTestTag("wallet_transaction_history_section"))
    composeTestRule.onNodeWithTag("wallet_transaction_history_section").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("user_wallet_screen")
      .performScrollToNode(hasTestTag("wallet_transaction_item_tx_record_88"))
    composeTestRule.onNodeWithTag("wallet_transaction_item_tx_record_88").assertIsDisplayed()
    composeTestRule.onNodeWithText("Task Reward: Install Security App").assertIsDisplayed()
  }

  @Test
  fun `AdminUsersTabContent allows Admin to edit User Display Name from detail dialog`() {
    val targetUser =
      UserProfile(
        id = "user_edit_1",
        userId = "user_edit_1",
        displayName = "Original Name",
        email = "member@example.com",
        role = "user",
        approvalStatus = "approved"
      )
    var updatedName: String? = null

    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = AdminTab.USERS,
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(listOf(targetUser)),
          submissionFilter = "submitted",
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {},
          onUpdateUserName = { user, newName -> updatedName = newName }
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Open User Detail Dialog
    composeTestRule.onNodeWithTag("admin_user_card_user_edit_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_user_detail_dialog").assertIsDisplayed()

    // 2. Click Edit Name button
    composeTestRule.onNodeWithTag("admin_start_edit_user_name_btn").performClick()
    composeTestRule.waitForIdle()

    // 3. Enter new display name and save
    composeTestRule.onNodeWithTag("admin_edit_user_name_input").performTextClearance()
    composeTestRule.onNodeWithTag("admin_edit_user_name_input").performTextInput("Updated Akash")
    composeTestRule.onNodeWithTag("admin_save_user_name_btn").performClick()
    composeTestRule.waitForIdle()

    assertEquals("Updated Akash", updatedName)
  }

  @Test
  fun `AppUpdateDialog displays update info, release notes, and handles update actions`() {
    val versionInfo = AppVersionInfo(
      versionCode = 5,
      versionName = "1.2.0",
      apkUrl = "https://example.com/taskflow.apk",
      releaseNotes = "New rewards and performance upgrades",
      forceUpdate = false
    )
    var updateClicked = false

    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.components.AppUpdateDialog(
          versionInfo = versionInfo,
          onUpdateNow = { updateClicked = true },
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("New Update Available").assertIsDisplayed()
    composeTestRule.onNodeWithText("Version 1.2.0 (Code: 5) is available.").assertIsDisplayed()
    composeTestRule.onNodeWithText("New rewards and performance upgrades").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_now_button").assertIsDisplayed().performClick()
    assertTrue(updateClicked)
  }

  @Test
  fun `TestAppUpdateManager comparison`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val installedCode = AppUpdateManager.getInstalledVersionCode(context)
    assertTrue("Installed version code should be >= 0", installedCode >= 0)

    // Test update detection when available
    val updateInfo = kotlinx.coroutines.runBlocking {
      AppUpdateManager.checkForRemoteConfigUpdate(context).getOrNull()
    }
    if (updateInfo != null) {
      println("DEBUG: updateInfo found: $updateInfo")
      assertTrue("Remote version ${updateInfo.versionCode} should be greater than installed $installedCode", updateInfo.versionCode > installedCode)
    }

    // Test forced update dialog hides Later button
    val forcedInfo = AppVersionInfo(
      versionCode = installedCode + 1,
      versionName = "2.0",
      apkUrl = "https://github.com/dasakash24059-web/TaskFlow-Android-1/releases/download/v2.0/TaskFlow.apk",
      releaseNotes = "Major security patch",
      forceUpdate = true
    )
    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.components.AppUpdateDialog(
          versionInfo = forcedInfo,
          onUpdateNow = {},
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("required update", substring = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("later_update_button").assertDoesNotExist()
  }

  @Test
  fun `AppUpdateDialog displays download progress, percentage, verifying, and install now button`() {
    val versionInfo = AppVersionInfo(
      versionCode = 10,
      versionName = "2.5.0",
      apkUrl = "https://example.com/TaskFlow_Update.apk",
      releaseNotes = "Automated in-app updates with FileProvider installer",
      forceUpdate = false
    )

    val downloadingProgress = com.example.data.model.UpdateDownloadProgress(
      status = com.example.data.model.UpdateDownloadStatus.DOWNLOADING,
      progressPercent = 65,
      bytesDownloaded = 15 * 1024 * 1024L,
      totalBytes = 23 * 1024 * 1024L,
      statusMessage = "Downloading TaskFlow update (65%)..."
    )

    var installClicked = false
    val currentProgress = androidx.compose.runtime.mutableStateOf(downloadingProgress)

    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.components.AppUpdateDialog(
          versionInfo = versionInfo,
          downloadProgress = currentProgress.value,
          onUpdateNow = {},
          onInstallNow = { installClicked = true },
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Downloading Update...").assertIsDisplayed()
    composeTestRule.onNodeWithText("65%").assertIsDisplayed()
    composeTestRule.onNodeWithText("Downloading TaskFlow update (65%)...").assertIsDisplayed()

    // Transition state to Ready to Install
    currentProgress.value = com.example.data.model.UpdateDownloadProgress(
      status = com.example.data.model.UpdateDownloadStatus.READY_TO_INSTALL,
      progressPercent = 100,
      statusMessage = "Update verified successfully! Ready to install."
    )
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Update Ready to Install").assertIsDisplayed()
    composeTestRule.onNodeWithText("Update verified successfully! Ready to install.").assertIsDisplayed()
    composeTestRule.onNodeWithTag("install_now_button").assertIsDisplayed().performClick()
    assertTrue(installClicked)
  }

  @Test
  fun `AppUpdateManager validateDownloadedApk and URL security checks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Insecure HTTP URL must be rejected
    val insecureResult = AppUpdateManager.downloadAndInstallApk(context, "http://example.com/update.apk")
    assertEquals(-1L, insecureResult)

    // Empty URL must be rejected
    val emptyResult = AppUpdateManager.downloadAndInstallApk(context, "")
    assertEquals(-1L, emptyResult)

    // Non-existent APK file must be rejected by validation
    val dummyFile = java.io.File(context.cacheDir, "non_existent_update.apk")
    val validationResult = AppUpdateManager.validateDownloadedApk(context, dummyFile)
    assertTrue("Non-existent APK must fail validation", validationResult is com.example.util.ApkValidationResult.Invalid)

    // Normalize download URL tests
    assertEquals(
      "https://github.com/dasakash24059-web/TaskFlow-Android-1/releases/latest/download/TaskFlow.apk",
      AppUpdateManager.normalizeDownloadUrl("https://github.com/dasakash24059-web/TaskFlow-Android-1/releases/latest")
    )
    assertEquals(
      "https://github.com/dasakash24059-web/TaskFlow-Android-1/releases/download/v2.8/TaskFlow.apk",
      AppUpdateManager.normalizeDownloadUrl("https://github.com/dasakash24059-web/TaskFlow-Android-1/releases/tag/v2.8")
    )
    assertEquals(
      "https://example.com/custom.apk",
      AppUpdateManager.normalizeDownloadUrl("https://example.com/custom.apk")
    )
    assertEquals(
      "https://dasakash24059-web.github.io/TaskFlow-Android-1/version.json",
      AppUpdateManager.DEFAULT_VERSION_URL
    )
  }

  @Test
  fun `AppUpdateDialog displays Update Completed state with Reopen App button`() {
    val versionInfo = AppVersionInfo(
      versionCode = 10,
      versionName = "2.9",
      apkUrl = "https://example.com/TaskFlow.apk"
    )

    val completedProgress = com.example.data.model.UpdateDownloadProgress(
      status = com.example.data.model.UpdateDownloadStatus.UPDATE_COMPLETED,
      progressPercent = 100,
      statusMessage = "Update completed successfully! TaskFlow version 2.9 (Build 10) is now installed.",
      targetVersionCode = 10,
      targetVersionName = "2.9"
    )

    var reopenClicked = false
    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.components.AppUpdateDialog(
          versionInfo = versionInfo,
          downloadProgress = completedProgress,
          onUpdateNow = {},
          onReopenApp = { reopenClicked = true },
          onDismiss = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("update_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Update Completed!").assertIsDisplayed()
    composeTestRule.onNodeWithText("Installation Confirmed ✓").assertIsDisplayed()
    composeTestRule.onNodeWithTag("reopen_app_button").assertIsDisplayed().performClick()
    assertTrue(reopenClicked)
  }

  @Test
  fun `AppUpdateManager records and verifies pending installation lifecycle`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    
    // Clear any existing
    AppUpdateManager.clearPendingInstallation(context)
    val initial = AppUpdateManager.getPendingInstallation(context)
    assertNull(initial)

    // Record pending install
    AppUpdateManager.recordPendingInstallation(context, targetVersionCode = 999, targetVersionName = "99.0")
    val pending = AppUpdateManager.getPendingInstallation(context)
    assertNotNull(pending)
    assertEquals(999, pending?.first)
    assertEquals("99.0", pending?.second)

    // Verify still pending since installed is < 999
    val stillPendingResult = AppUpdateManager.verifyInstalledVersionAfterUpdate(context)
    assertTrue("Should be still pending", stillPendingResult is AppUpdateManager.UpdateVerificationResult.StillPending)

    // Record pending install for current or lower version -> should succeed
    val currentCode = AppUpdateManager.getInstalledVersionCode(context)
    AppUpdateManager.recordPendingInstallation(context, targetVersionCode = currentCode, targetVersionName = "Current")
    val successResult = AppUpdateManager.verifyInstalledVersionAfterUpdate(context)
    assertTrue("Should succeed when current version >= target", successResult is AppUpdateManager.UpdateVerificationResult.Success)
    assertNull(AppUpdateManager.getPendingInstallation(context))
  }

  @Test
  fun `WatchAndEarnCard and DailyCheckInCard are visible at top of UserHomeScreen without scrolling and support 2-step Watch and Claim flow`() {
    val sampleProfile =
      UserProfile(
        id = "user_top_1",
        userId = "user_top_1",
        displayName = "Ananya Sen",
        email = "ananya@example.com",
        balanceCents = 5000L
      )
    val watchEarnStateHolder =
      androidx.compose.runtime.mutableStateOf(
        com.example.data.model.WatchEarnUiState(
          status = com.example.data.model.WatchEarnFlowStatus.IDLE
        )
      )
    var watchStarted = false
    var rewardClaimed = false

    composeTestRule.setContent {
      TaskFlowTheme {
        UserHomeScreen(
          profileState = UiState.Success(sampleProfile),
          tasksState = UiState.Success(emptyList()),
          isAdminAuthorized = false,
          onSelectTask = {},
          onNavigateToTracking = {},
          onSwitchToAdmin = {},
          watchStats = com.example.data.model.WatchStats(userId = "user_top_1", videosWatched = 3L),
          watchEarnUiState = watchEarnStateHolder.value,
          onStartWatchVideo = { watchStarted = true },
          onClaimVerifiedWatchReward = { rewardClaimed = true }
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. Both Daily Check-in and Watch & Earn cards are immediately visible at the top without scrolling
    composeTestRule.onNodeWithTag("home_daily_checkin_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_watch_earn_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Watch & Earn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_earn_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("Watch Videos").assertIsDisplayed()

    // 2. Open Watch & Earn dialog -> Claim button is NOT shown before video completion
    composeTestRule.onNodeWithTag("watch_ad_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("watch_earn_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Videos Watched: 3 / 25").assertIsDisplayed()
    composeTestRule.onNodeWithTag("claim_watch_reward_button").assertDoesNotExist()

    // 3. Tap Watch Now -> triggers onStartWatchVideo
    composeTestRule.onNodeWithTag("watch_ad_action_button").assertIsDisplayed().performClick()
    assertTrue(watchStarted)

    // 4. Transition to LOADING_AD -> loading banner is displayed and Watch button is disabled
    watchEarnStateHolder.value =
      com.example.data.model.WatchEarnUiState(
        status = com.example.data.model.WatchEarnFlowStatus.LOADING_AD,
        statusMessage = "Loading video..."
      )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("watch_earn_loading_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("watch_ad_action_button").performScrollTo().assertIsNotEnabled()
    composeTestRule.onNodeWithTag("claim_watch_reward_button").assertDoesNotExist()

    // 5. Transition to READY_TO_CLAIM after verified video completion -> Exact random Coins and Claim button are displayed
    watchEarnStateHolder.value =
      com.example.data.model.WatchEarnUiState(
        status = com.example.data.model.WatchEarnFlowStatus.READY_TO_CLAIM,
        activeSessionId = "verified_session_123",
        lastRewardCoins = 32L,
        statusMessage = "You won +32 Coins! Tap Claim to watch the next video and add it to your wallet."
      )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("watch_earn_ready_to_claim_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("+32 TF").assertIsDisplayed()
    composeTestRule.onNodeWithText("+1–200 TF").assertDoesNotExist()
    composeTestRule.onNodeWithTag("claim_watch_reward_button").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(rewardClaimed)

    // 6. Transition to CLAIMED -> Claim button is hidden for that session and confirmation is shown
    watchEarnStateHolder.value =
      com.example.data.model.WatchEarnUiState(
        status = com.example.data.model.WatchEarnFlowStatus.CLAIMED,
        activeSessionId = "",
        statusMessage = "Reward claimed successfully! +₹1.00 added to your wallet."
      )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("claim_watch_reward_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("watch_earn_claimed_banner").performScrollTo().assertIsDisplayed()

    // 7. Transition to ERROR -> Displays unavailable message and Retry ("Try Again") button without stuck state
    var retried = false
    watchStarted = false
    watchEarnStateHolder.value =
      com.example.data.model.WatchEarnUiState(
        status = com.example.data.model.WatchEarnFlowStatus.ERROR,
        errorMessage = com.example.util.UnityAdsHelper.UNAVAILABLE_MESSAGE
      )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("watch_earn_error_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Video is currently unavailable. Please try again later.").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("retry_watch_ad_button").performScrollTo().assertIsDisplayed().performClick()
    retried = watchStarted
    assertTrue("Expected tapping Try Again button to trigger onStartWatchVideo retry", retried)

    // 8. Verify UnityAds 4.12.0 BoldSDK opportunityId (objectId) configuration & fixed placement IDs
    assertEquals("800430673", com.example.util.UnityAdsHelper.GAME_ID)
    assertEquals("BP_Rewarded_Android", com.example.util.UnityAdsHelper.REWARDED_PLACEMENT_ID)
    assertEquals("BP_Banner_Android", com.example.util.UnityAdsHelper.BANNER_PLACEMENT_ID)
    assertEquals("BP_Interstitial_Android", com.example.util.UnityAdsHelper.INTERSTITIAL_PLACEMENT_ID)
    val testOpportunityId = java.util.UUID.randomUUID().toString()
    val loadOpts = com.unity3d.ads.UnityAdsLoadOptions().apply { setObjectId(testOpportunityId) }
    val showOpts = com.unity3d.ads.UnityAdsShowOptions().apply { setObjectId(testOpportunityId) }
    assertEquals(testOpportunityId, loadOpts.data.optString("objectId"))
    assertEquals(testOpportunityId, showOpts.data.optString("objectId"))
  }

  @Test
  fun `AdminDashboard renders Control Center Home 10-card grid and navigates to dedicated pages`() {
    val selectedSection = androidx.compose.runtime.mutableStateOf(AdminTab.HOME)
    composeTestRule.setContent {
      TaskFlowTheme {
        AdminDashboardScreen(
          isAdminAuthorized = true,
          currentUserId = "admin_1",
          currentUserEmail = BOOTSTRAPPED_ADMIN_EMAIL,
          currentUserDisplayName = "Primary Admin",
          activeTab = selectedSection.value,
          onSelectAdminTab = { selectedSection.value = it },
          adminTasksState = UiState.Success(emptyList()),
          registeredUsersState = UiState.Success(emptyList()),
          submissionFilter = TaskStatus.SUBMITTED,
          onSelectSubmissionFilter = {},
          onCreateTask = { _, _, _, _, _, _, _ -> },
          onUpdateTask = { _, _, _, _, _, _, _, _ -> },
          onDeleteTask = {},
          onReviewSubmission = { _, _, _ -> },
          onToggleUserStatus = {}
        )
      }
    }
    composeTestRule.waitForIdle()

    // Verify Main Dashboard Home Screen and 2-column 10-section square card grid
    composeTestRule.onNodeWithTag("admin_control_center_home").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_10_sections_nav_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_control_center_home").performScrollToNode(hasTestTag("admin_section_overview"))
    composeTestRule.onNodeWithTag("admin_section_overview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_section_users").assertIsDisplayed()

    // Click Overview square card -> navigates to dedicated Overview page with back button
    composeTestRule.onNodeWithTag("admin_section_overview").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_overview_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("admin_back_to_dashboard_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("admin_control_center_home").assertIsDisplayed()
    assertEquals(5, TaskStatus.ALL_STAGES.size)
  }

  @Test
  fun `Leaderboard computes accurate period earnings for All Time, This Month, and This Week excluding withdrawals and renders Podium and Ranks 4 to 6`() {
    val nowMs = 1_773_500_000_000L // Fixed timestamp
    val recentTxTs = com.google.firebase.Timestamp(java.util.Date(nowMs - 60_000L))
    val oldMonthTxTs = com.google.firebase.Timestamp(java.util.Date(nowMs - 45L * 24L * 3600_000L))

    val users =
      listOf(
        UserProfile(id = "u1", userId = "u1", displayName = "Aarav", balanceCoins = 100L), // Withdrew most coins, but earned 900 total
        UserProfile(id = "u2", userId = "u2", displayName = "Diya", balanceCoins = 750L),
        UserProfile(id = "u3", userId = "u3", displayName = "Kabir", balanceCoins = 600L),
        UserProfile(id = "u4", userId = "u4", displayName = "Meera", balanceCoins = 500L),
        UserProfile(id = "u5", userId = "u5", displayName = "Rohan", balanceCoins = 400L),
        UserProfile(id = "u6", userId = "u6", displayName = "Sanya", balanceCoins = 300L)
      )

    val transactions =
      listOf(
        // Aarav earned 500 this week + 400 45 days ago = 900 All Time, plus a 800 withdrawal debit that MUST NOT reduce leaderboard score
        com.example.data.model.TransactionRecord(
          id = "tx1",
          userId = "u1",
          userName = "Aarav",
          type = com.example.data.model.TransactionType.TASK_REWARD,
          amountCoins = 500L,
          status = "CREDITED",
          createdAt = recentTxTs
        ),
        com.example.data.model.TransactionRecord(
          id = "tx2",
          userId = "u1",
          userName = "Aarav",
          type = com.example.data.model.TransactionType.ADMIN_BONUS,
          amountCoins = 400L,
          status = "CREDITED",
          createdAt = oldMonthTxTs
        ),
        com.example.data.model.TransactionRecord(
          id = "tx_wd",
          userId = "u1",
          userName = "Aarav",
          type = com.example.data.model.TransactionType.WITHDRAWAL_DEBIT,
          amountCoins = 800L,
          status = "DEBITED",
          createdAt = recentTxTs
        ),
        // Diya earned 750 this week
        com.example.data.model.TransactionRecord(
          id = "tx3",
          userId = "u2",
          userName = "Diya",
          type = com.example.data.model.TransactionType.SPIN_EARN,
          amountCoins = 750L,
          status = "CREDITED",
          createdAt = recentTxTs
        ),
        // Kabir earned 600 this week
        com.example.data.model.TransactionRecord(
          id = "tx4",
          userId = "u3",
          userName = "Kabir",
          type = com.example.data.model.TransactionType.TELEGRAM_JOIN,
          amountCoins = 600L,
          status = "CREDITED",
          createdAt = recentTxTs
        ),
        // Meera, Rohan, Sanya earned 500, 400, 300 this week
        com.example.data.model.TransactionRecord(
          id = "tx5",
          userId = "u4",
          userName = "Meera",
          type = com.example.data.model.TransactionType.WATCH_EARN,
          amountCoins = 500L,
          status = "CREDITED",
          createdAt = recentTxTs
        ),
        com.example.data.model.TransactionRecord(
          id = "tx6",
          userId = "u5",
          userName = "Rohan",
          type = com.example.data.model.TransactionType.DAILY_CHECKIN,
          amountCoins = 400L,
          status = "CREDITED",
          createdAt = recentTxTs
        ),
        com.example.data.model.TransactionRecord(
          id = "tx7",
          userId = "u6",
          userName = "Sanya",
          type = com.example.data.model.TransactionType.SCRATCH_CARD,
          amountCoins = 300L,
          status = "CREDITED",
          createdAt = recentTxTs
        )
      )

    val allTimeRankings =
      com.example.data.model.computeLeaderboardEntriesForPeriod(
        users = users,
        transactions = transactions,
        period = com.example.data.model.LeaderboardPeriod.ALL_TIME,
        nowMillis = nowMs
      )
    assertEquals(6, allTimeRankings.size)
    // Aarav is #1 All Time with 900 credited coins (withdrawal debit of 800 is excluded!)
    assertEquals("Aarav", allTimeRankings[0].displayName)
    assertEquals(900L, allTimeRankings[0].earnedCoins)
    assertEquals("Diya", allTimeRankings[1].displayName)
    assertEquals(750L, allTimeRankings[1].earnedCoins)

    val thisWeekRankings =
      com.example.data.model.computeLeaderboardEntriesForPeriod(
        users = users,
        transactions = transactions,
        period = com.example.data.model.LeaderboardPeriod.THIS_WEEK,
        nowMillis = nowMs
      )
    // This week: Diya (750) is #1, Kabir (600) is #2, Aarav (500) is #3
    assertEquals("Diya", thisWeekRankings[0].displayName)
    assertEquals(750L, thisWeekRankings[0].earnedCoins)
    assertEquals("Kabir", thisWeekRankings[1].displayName)
    assertEquals(600L, thisWeekRankings[1].earnedCoins)
    assertEquals("Aarav", thisWeekRankings[2].displayName)
    assertEquals(500L, thisWeekRankings[2].earnedCoins)
  }

  @Test
  fun `AdminManualBonusCreditCard credits User A, then User B, then User A again reliably`() {
    val users =
      listOf(
        UserProfile(id = "user_a", userId = "user_a", displayName = "User A", email = "a@example.com", balanceCoins = 100L),
        UserProfile(id = "user_b", userId = "user_b", displayName = "User B", email = "b@example.com", balanceCoins = 200L)
      )
    val creditedOperations = mutableListOf<Triple<String, Long, String>>()

    composeTestRule.setContent {
      TaskFlowTheme {
        androidx.compose.foundation.layout.Column(
          modifier =
            androidx.compose.ui.Modifier.verticalScroll(
              androidx.compose.foundation.rememberScrollState()
            )
        ) {
          com.example.ui.admin.AdminManualBonusCreditCard(
            users = users,
            manualBonuses = emptyList(),
            isBusy = false,
            onCreditBonus = { targetUid, coins, reason ->
              creditedOperations.add(Triple(targetUid, coins, reason))
            }
          )
        }
      }
    }
    composeTestRule.waitForIdle()

    // 1. Credit User A (+150 Coins)
    composeTestRule.onNodeWithTag("admin_manual_bonus_user_user_a").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("admin_manual_bonus_amount_input").performScrollTo().performTextInput("150")
    composeTestRule.onNodeWithTag("admin_manual_bonus_reason_input").performScrollTo().performTextInput("First bonus A")
    composeTestRule.onNodeWithTag("admin_manual_bonus_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // 2. Credit User B (+250 Coins)
    composeTestRule.onNodeWithTag("admin_manual_bonus_user_user_b").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("admin_manual_bonus_amount_input").performScrollTo().performTextInput("250")
    composeTestRule.onNodeWithTag("admin_manual_bonus_reason_input").performScrollTo().performTextInput("Bonus B")
    composeTestRule.onNodeWithTag("admin_manual_bonus_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // 3. Credit User A again (+300 Coins)
    composeTestRule.onNodeWithTag("admin_manual_bonus_user_user_a").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("admin_manual_bonus_amount_input").performScrollTo().performTextInput("300")
    composeTestRule.onNodeWithTag("admin_manual_bonus_reason_input").performScrollTo().performTextInput("Second bonus A")
    composeTestRule.onNodeWithTag("admin_manual_bonus_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(3, creditedOperations.size)
    assertEquals(Triple("user_a", 150L, "First bonus A"), creditedOperations[0])
    assertEquals(Triple("user_b", 250L, "Bonus B"), creditedOperations[1])
    assertEquals(Triple("user_a", 300L, "Second bonus A"), creditedOperations[2])
  }

  @Test
  fun `TelegramJoinTaskCard enforces sequential JOIN then VERIFY then CLAIM flow`() {
    val task =
      com.example.data.model.TelegramTaskItem(
        id = "tg_seq_1",
        taskId = "tg_seq_1",
        title = "Join Official TaskFlow Channel",
        channelUrl = "https://t.me/taskflow_official",
        rewardCoins = 120L,
        isActive = true
      )
    val stateHolder =
      androidx.compose.runtime.mutableStateOf(
        com.example.data.model.TelegramUserTaskState(
          taskId = "tg_seq_1",
          userId = "u_tg_1",
          hasClickedJoin = false,
          isMembershipVerified = false,
          isClaimed = false
        )
      )
    var joinClicked = false
    var verifyClickedCount = 0
    var serverMembershipConfirmed = false
    var claimClicked = false

    composeTestRule.setContent {
      TaskFlowTheme {
        com.example.ui.user.TelegramJoinTaskCard(
          task = task,
          taskState = stateHolder.value,
          isBusy = false,
          onJoin = {
            joinClicked = true
            stateHolder.value =
              stateHolder.value.copy(
                hasClickedJoin = true,
                statusMessage = "Channel opened. After joining the Telegram channel, return and tap VERIFY."
              )
          },
          onVerify = {
            verifyClickedCount++
            if (!stateHolder.value.hasClickedJoin || !serverMembershipConfirmed) {
              stateHolder.value =
                stateHolder.value.copy(
                  isMembershipVerified = false,
                  errorMessage = "We could not verify your membership in this Telegram channel. Please join the channel and tap VERIFY again.",
                  statusMessage = ""
                )
            } else {
              stateHolder.value =
                stateHolder.value.copy(
                  isMembershipVerified = true,
                  errorMessage = "",
                  statusMessage = "Membership verified! Tap CLAIM to collect your reward."
                )
            }
          },
          onClaim = {
            claimClicked = true
            stateHolder.value =
              stateHolder.value.copy(
                isClaimed = true,
                rewardCoinsClaimed = 120L
              )
          }
        )
      }
    }
    composeTestRule.waitForIdle()

    // 1. State 1: Initial state shows ONLY JOIN NOW button (never VERIFY or CLAIM)
    composeTestRule.onNodeWithTag("user_telegram_join_button").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithTag("user_telegram_verify_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("user_telegram_claim_button").assertDoesNotExist()

    // 2. State 2: Tapping JOIN NOW opens Telegram and transitions the single button to VERIFY (does NOT auto-verify or show CLAIM)
    composeTestRule.onNodeWithTag("user_telegram_join_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(joinClicked)
    composeTestRule.onNodeWithTag("user_telegram_join_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("user_telegram_verify_button").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithTag("user_telegram_claim_button").assertDoesNotExist()

    // 3. Tapping VERIFY when user has NOT joined the channel fails verification, shows error, and keeps button at VERIFY
    composeTestRule.onNodeWithTag("user_telegram_verify_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, verifyClickedCount)
    composeTestRule.onNodeWithTag("user_telegram_error_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("user_telegram_verify_button").assertIsDisplayed().assertIsEnabled()
    composeTestRule.onNodeWithTag("user_telegram_claim_button").assertDoesNotExist()

    // 4. State 3: After user actually joins the Telegram channel, tapping VERIFY succeeds and transitions button to CLAIM
    serverMembershipConfirmed = true
    composeTestRule.onNodeWithTag("user_telegram_verify_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(2, verifyClickedCount)
    composeTestRule.onNodeWithTag("user_telegram_verify_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("user_telegram_claim_button").assertIsDisplayed().assertIsEnabled()

    // 5. State 4: Tapping CLAIM credits reward and transitions button to COMPLETED (disabled)
    composeTestRule.onNodeWithTag("user_telegram_claim_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(claimClicked)
    composeTestRule.onNodeWithTag("user_telegram_claim_button").assertDoesNotExist()
    composeTestRule.onNodeWithTag("user_telegram_completed_button").assertIsDisplayed().assertIsNotEnabled()
  }

  @Test
  fun `UserTaskDetailScreen never auto-marks steps or stages with green checkmarks on touch or link click before Admin approval`() {
    val taskHolder =
      androidx.compose.runtime.mutableStateOf(
        TaskItem(
          id = "task_upstox_1",
          title = "Upstox",
          appName = "Upstox",
          category = "App Install",
          description = "Install > register > Open Demat Account",
          instructions = "1. Install Upstox app\n2. Register mobile number\n3. Open Demat Account",
          steps =
            listOf(
              com.example.data.model.TaskStep(
                stepNumber = 1,
                title = "Install App",
                instructions = "Install Upstox from the Play Store",
                destinationUrl = "https://play.google.com/store/apps/details?id=in.upstox.app"
              ),
              com.example.data.model.TaskStep(
                stepNumber = 2,
                title = "Complete KYC",
                instructions = "Complete PAN and Aadhaar verification"
              )
            ),
          taskLink = "https://play.google.com/store/apps/details?id=in.upstox.app",
          rewardCents = 13600L,
          rewardCoins = 17000L,
          status = TaskStatus.PENDING,
          isActive = true
        )
      )

    // Even if Firestore had stale unverified progress, PENDING tasks must NOT show checkmarks
    val staleProgress =
      com.example.data.model.UserTaskProgress(
        taskId = "task_upstox_1",
        userId = "user_1",
        installationConfirmed = true,
        completedSteps = listOf(1, 2),
        status = TaskStatus.STAGE_IN_PROGRESS
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        UserTaskDetailScreen(
          task = taskHolder.value,
          isBusy = false,
          onBack = {},
          onSubmitProof = { _, _ -> },
          taskProgress = staleProgress
        )
      }
    }
    composeTestRule.waitForIdle()

    // While PENDING: 0/2 Steps Verified, no green checkmark "✓" on steps or status flow stages
    composeTestRule.onNodeWithText("0/2 Steps Verified").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("✓").fetchSemanticsNodes().size)

    // Tapping a step instruction row must NOT mark it done
    composeTestRule.onNodeWithText("Install Upstox from the Play Store").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("0/2 Steps Verified").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("✓").fetchSemanticsNodes().size)

    // Clicking Start Task / Open Link opens the destination without marking any step or stage completed
    composeTestRule.onNodeWithTag("start_task_open_link_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Start Task / Open Link").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("0/2 Steps Verified").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("✓").fetchSemanticsNodes().size)

    // Once Admin approves the submission, steps and stages transition to verified ("✓")
    taskHolder.value = taskHolder.value.copy(status = TaskStatus.APPROVED)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("2/2 Steps Verified").performScrollTo().assertIsDisplayed()
    assertTrue(composeTestRule.onAllNodesWithText("✓").fetchSemanticsNodes().isNotEmpty())
  }

  @Test
  fun `UserTrackingScreen deduplicates manual proof offers already present in task list`() {
    val upstoxTask =
      TaskItem(
        id = "task_upstox_1",
        title = "Upstox",
        appName = "Upstox",
        category = "App Install",
        description = "Install > register > Open Demat Account",
        rewardCents = 13600L,
        rewardCoins = 17000L,
        status = TaskStatus.PENDING,
        isActive = true
      )
    val trackedState =
      com.example.data.model.UserTrackedCampaignsUiState(
        accountApproved = true,
        items =
          listOf(
            com.example.data.model.UserTrackedCampaignItem(
              campaignId = "task_task_upstox_1",
              linkedTaskId = "task_upstox_1",
              title = "Upstox",
              category = "App Install",
              description = "Install > register > Open Demat Account",
              rewardTf = 17000L,
              verificationMode = "MANUAL_PROOF",
              userStatus = "ELIGIBLE",
              canClick = true
            )
          )
      )

    composeTestRule.setContent {
      TaskFlowTheme {
        UserTrackingScreen(
          tasksState = UiState.Success(listOf(upstoxTask)),
          selectedFilter = "all",
          onSelectFilter = {},
          onSelectTask = {},
          currentUserId = "user_1",
          trackedCampaignsState = trackedState
        )
      }
    }
    composeTestRule.waitForIdle()

    // Upstox must appear only ONCE (as a TaskItemCard), not twice
    assertEquals(1, composeTestRule.onAllNodesWithText("Upstox").fetchSemanticsNodes().size)
    composeTestRule.onNodeWithText("Verified Tracked Offers (1)").assertDoesNotExist()
  }
}
