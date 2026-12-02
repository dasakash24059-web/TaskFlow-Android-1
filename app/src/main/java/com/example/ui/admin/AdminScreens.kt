package com.example.ui.admin

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Task
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminCampaignNetworkItem
import com.example.data.model.AdminCampaignTrackingConfigItem
import com.example.data.model.AdminCampaignTrackingUiState
import com.example.data.model.AdminNotificationItem
import com.example.data.model.AppItem
import com.example.data.model.CampaignAnalyticsDateRange
import com.example.data.model.CampaignItem
import com.example.data.model.DemoWithdrawalRequest
import com.example.data.model.ManualBonusRecord
import com.example.data.model.PromoAdminUiFeedback
import com.example.data.model.PromoCodeItem
import com.example.data.model.SubmissionItem
import com.example.data.model.TaskCategories
import com.example.data.model.TaskItem
import com.example.data.model.TaskStatus
import com.example.data.model.TaskStep
import com.example.data.model.TelegramJoinConfig
import com.example.data.model.TelegramTaskClaimRecord
import com.example.data.model.TelegramTaskItem
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.normalizeTaskUrl
import com.example.data.model.WithdrawalAvailabilityConfig
import com.example.data.model.WithdrawalMethod
import com.example.data.model.centsToCoins
import com.example.data.model.formatCoins
import com.example.data.model.formatRewardInr
import com.example.data.model.formatVisibleUserEmail
import com.example.data.model.getEffectiveBalanceCoins
import com.example.data.model.isValidImageUrlOrDataUri
import com.example.data.model.isValidTaskUrl
import com.example.data.repository.encodeGalleryImageAsDataUri
import com.example.ui.components.TaskFlowBrandLogo
import com.example.ui.components.AppIconThumbnail
import com.example.ui.components.ClickableTaskLinkCard
import com.example.ui.components.FullSizeImageDialog
import com.example.ui.components.ProofImageView
import com.example.ui.components.RewardBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.resolveAppOrWebsiteLabel
import com.example.ui.viewmodel.AdminTab
import com.example.ui.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Locale

data class UnifiedTaskFormPayload(
  val title: String,
  val description: String,
  val category: String,
  val rewardCoinsStr: String,
  val assignee: UserProfile,
  val instructions: String,
  val taskLink: String,
  val appName: String,
  val appIconUrl: String,
  val requiredProof: String,
  val installationInstructions: String = "",
  val steps: List<TaskStep> = emptyList(),
  val referenceImages: List<String> = emptyList(),
  val completionDurationMinutes: Int = 5,
  val targetSubmissions: Long = 0L,
  val startDate: String = "",
  val endDate: String = "",
  val eligibilityRules: String = "All Approved Users",
  val campaignId: String = "",
  val isActive: Boolean = true
)

@Composable
fun AdminDashboardScreen(
  isAdminAuthorized: Boolean,
  currentUserId: String,
  currentUserEmail: String,
  currentUserDisplayName: String,
  activeTab: AdminTab,
  adminTasksState: UiState<List<TaskItem>>,
  registeredUsersState: UiState<List<UserProfile>>,
  submissionFilter: String,
  onSelectSubmissionFilter: (String) -> Unit,
  onCreateTask: (String, String, String, String, UserProfile, String, String) -> Unit,
  onUpdateTask: (String, String, String, String, String, UserProfile, String, String) -> Unit,
  onDeleteTask: (String) -> Unit,
  onReviewSubmission: (TaskItem, Boolean, String) -> Unit,
  onToggleUserStatus: (UserProfile) -> Unit,
  onUpdateUserStatus: ((UserProfile, String) -> Unit)? = null,
  adminSubmissionsState: UiState<List<SubmissionItem>> = UiState.Success(emptyList()),
  adminWithdrawalRequestsState: UiState<List<DemoWithdrawalRequest>> = UiState.Success(emptyList()),
  onToggleTaskActive: (TaskItem, Boolean) -> Unit = { _, _ -> },
  onCreateTaskExtended:
    ((String, String, String, String, UserProfile, String, String, String, String, String) -> Unit)? =
    null,
  onUpdateTaskExtended:
    ((String, String, String, String, String, UserProfile, String, String, String, String, String) -> Unit)? =
    null,
  onUpdateUserName: ((UserProfile, String) -> Unit)? = null,
  campaignsState: UiState<List<CampaignItem>> = UiState.Success(emptyList()),
  onCreateCampaign: ((String, String, String, Long, Long, String, Long) -> Unit)? = null,
     onUpdateCampaignStatus: ((String, String) -> Unit)? = null,
   appsState: UiState<List<AppItem>> = UiState.Success(emptyList()),
   onCreateApp: (String, String) -> Unit = { _, _ -> },
   onUpdateApp: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
   onSelectAdminTab: ((AdminTab) -> Unit)? = null,
   adminTransactionsState: UiState<List<TransactionRecord>> = UiState.Success(emptyList()),
   adminActivityLogsState: UiState<List<AdminActivityLog>> = UiState.Success(emptyList()),
   onCreateTaskFull: ((UnifiedTaskFormPayload) -> Unit)? = null,
   onUpdateTaskFull: ((String, UnifiedTaskFormPayload) -> Unit)? = null,
   onCreateCampaignFull: ((String, String, String, Long, Long, String, Long, String, String, String, String, String) -> Unit)? = null,
   onUpdateCampaignDetails: ((String, String, String, String, Long, Long, String, Long, String, String, String, String, String) -> Unit)? = null,
   databaseId: String = "(default)",
   onOpenSecuritySheet: () -> Unit = {},
   onTriggerUpdateCheck: () -> Unit = {},
   withdrawalAvailabilityConfig: WithdrawalAvailabilityConfig = WithdrawalAvailabilityConfig(),
   adminNotifications: List<AdminNotificationItem> = emptyList(),
   isWithdrawalBusy: Boolean = false,
   onAcceptWithdrawalRequest: (String, String, String) -> Unit = { _, _, _ -> },
   onSendGiftCardCode: (String, String, String, () -> Unit) -> Unit = { _, _, _, _ -> },
   onCompleteUpiWithdrawal: (String, String, String, () -> Unit) -> Unit = { _, _, _, _ -> },
   onRejectWithdrawalAndRefund: (String, String, () -> Unit) -> Unit = { _, _, _ -> },
   onUpdateWithdrawalAvailability: (WithdrawalAvailabilityConfig, () -> Unit) -> Unit = { _, _ -> },
   onMarkAdminNotificationRead: (String) -> Unit = {},
   telegramTasks: List<TelegramTaskItem> = emptyList(),
   telegramClaims: List<TelegramTaskClaimRecord> = emptyList(),
   telegramJoinConfig: TelegramJoinConfig = TelegramJoinConfig(),
   promoCodes: List<PromoCodeItem> = emptyList(),
   manualBonuses: List<ManualBonusRecord> = emptyList(),
   promoAdminFeedback: PromoAdminUiFeedback = PromoAdminUiFeedback(),
   onClearPromoFeedback: () -> Unit = {},
   onCreateTelegramTask: (String, String, String, Long, Boolean) -> Unit = { _, _, _, _, _ -> },
   onToggleTelegramTaskActive: (String, Boolean) -> Unit = { _, _ -> },
   onSaveTelegramConfig: (String, String, Long, Boolean) -> Unit = { _, _, _, _ -> },
   onCreatePromoCode: (String, Long, Long, Long, String, Boolean) -> Unit = { _, _, _, _, _, _ -> },
   onTogglePromoCodeActive: (String, Boolean) -> Unit = { _, _ -> },
   onCreditManualBonus: (String, Long, String) -> Unit = { _, _, _ -> },
   supportTickets: List<com.example.data.model.SupportTicket> = emptyList(),
   onUpdateSupportTicket: (String, String, String, (Boolean) -> Unit) -> Unit = { _, _, _, cb -> cb(true) },
   campaignTrackingAdminState: AdminCampaignTrackingUiState = AdminCampaignTrackingUiState(),
   onRefreshCampaignTracking: () -> Unit = {},
   onSelectCampaignTrackingDateRange: (CampaignAnalyticsDateRange) -> Unit = {},
   onLoadMoreCampaignAnalytics: () -> Unit = {},
   onLoadMoreNetworkAnalytics: () -> Unit = {},
   onLoadMoreCampaignNetworks: () -> Unit = {},
   onLoadMoreCampaignConfigs: () -> Unit = {},
   onSaveCampaignNetwork: (AdminCampaignNetworkItem, Boolean, () -> Unit) -> Unit = { _, _, onDone -> onDone() },
   onToggleCampaignNetworkStatus: (String, Boolean) -> Unit = { _, _ -> },
   onSaveCampaignTrackingConfig: (AdminCampaignTrackingConfigItem, Boolean, () -> Unit) -> Unit = { _, _, onDone -> onDone() },
   onToggleCampaignTrackingConfigStatus: (String, Boolean) -> Unit = { _, _ -> },
   onClearCampaignTrackingFeedback: () -> Unit = {},
   onEnsureCampaignNetworkLoaded: (String) -> Unit = {},
   onSelectCampaignConversionsStatusFilter: (com.example.data.model.AdminConversionStatusFilter) -> Unit = {},
   onApplyCampaignConversionsFilters: (String, String) -> Unit = { _, _ -> },
   onRefreshCampaignConversions: () -> Unit = {},
   onLoadMoreCampaignConversions: () -> Unit = {},
   onReviewCampaignConversion: (
     com.example.data.model.AdminCampaignConversionItem,
     com.example.data.model.AdminConversionReviewAction,
     String,
     () -> Unit
   ) -> Unit = { _, _, _, onDone -> onDone() }
) {
  if (!isAdminAuthorized) {
    UnauthorizedAdminGate(currentUserEmail = currentUserEmail)
    return
  }

  var internalTabOverride by remember(activeTab) { mutableStateOf(activeTab) }
  val currentTab = if (onSelectAdminTab != null) activeTab else internalTabOverride
  val navigateToTab: (AdminTab) -> Unit = { targetTab ->
    internalTabOverride = targetTab
    onSelectAdminTab?.invoke(targetTab)
  }

  val tasks = (adminTasksState as? UiState.Success)?.data ?: emptyList()
  val submissions = (adminSubmissionsState as? UiState.Success)?.data ?: emptyList()
  val withdrawalRequests =
    (adminWithdrawalRequestsState as? UiState.Success)?.data ?: emptyList()
  val campaigns = (campaignsState as? UiState.Success)?.data ?: emptyList()
  val transactions = (adminTransactionsState as? UiState.Success)?.data ?: emptyList()
  val activityLogs = (adminActivityLogsState as? UiState.Success)?.data ?: emptyList()
  val registeredUsers =
    (registeredUsersState as? UiState.Success)?.data.let { list ->
      if (list.isNullOrEmpty()) {
        listOf(
          UserProfile(
            id = currentUserId,
            userId = currentUserId,
            email = currentUserEmail,
            displayName = currentUserDisplayName.ifBlank { "Admin User" },
            role = "admin",
            approvalStatus = "approved"
          )
        )
      } else {
        list
      }
    }

  // Active tasks currently in /tasks, enriched with submission details
  val activeManagedTasks =
    remember(tasks, submissions) {
      val subByTaskId = submissions.associateBy { it.taskId.ifBlank { it.id } }
      tasks
        .map { task ->
          val sub = subByTaskId[task.id]
          if (sub != null) {
            task.copy(
              status = sub.status.ifBlank { task.status },
              assignedUserId = sub.userId.ifBlank { task.assignedUserId },
              assignedUserName = sub.userName.ifBlank { task.assignedUserName },
              assignedUserEmail = sub.userEmail.ifBlank { task.assignedUserEmail },
              proofText = sub.proofText.ifBlank { task.proofText },
              proofImageUrl = sub.proofImageUrl.ifBlank { task.proofImageUrl },
              proofStoragePath = sub.proofStoragePath.ifBlank { task.proofStoragePath },
              adminFeedback = sub.adminFeedback.ifBlank { task.adminFeedback },
              updatedAt = sub.updatedAt ?: task.updatedAt
            )
          } else {
            task
          }
        }
        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
    }

  // Merge tasks and /submissions records so every submission (legacy or multi-user) is reviewable independently
  val mergedReviewTasks =
    remember(tasks, submissions) {
      val taskById = tasks.associateBy { it.id }
      if (submissions.isNotEmpty()) {
        val reviewItems = mutableListOf<TaskItem>()
        val seenSubmissionDocIds = mutableSetOf<String>()

        submissions.forEach { sub ->
          val docId = sub.id.ifBlank { if (sub.userId.isNotBlank()) "${sub.taskId}_${sub.userId}" else sub.taskId }
          seenSubmissionDocIds.add(docId)
          val existingTask = taskById[sub.taskId]
          reviewItems.add(
            sub.toHistoryTaskItem(existingTask).copy(
              id = docId,
              status = sub.status.ifBlank { TaskStatus.SUBMITTED }
            )
          )
        }

        tasks.filter { it.status == TaskStatus.SUBMITTED && !seenSubmissionDocIds.contains(it.id) }.forEach {
          reviewItems.add(it)
        }

        reviewItems.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
      } else {
        tasks.filter { it.status != TaskStatus.PENDING }
      }
    }

  var showTaskModal by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<TaskItem?>(null) }
  var preselectedAssignee by remember { mutableStateOf<UserProfile?>(null) }

  if (showTaskModal) {
    TaskEditorDialog(
      existingTask = editingTask,
      registeredUsers = registeredUsers,
      campaigns = campaigns,
      defaultAssignee = preselectedAssignee ?: registeredUsers.firstOrNull(),
      onDismiss = {
        showTaskModal = false
        editingTask = null
        preselectedAssignee = null
      },
      onSave = {
          title,
          desc,
          cat,
          rewardStr,
          assignee,
          instructions,
          taskLink,
          appName,
          appIconUrl,
          requiredProof ->
        val target = editingTask
        if (target == null) {
          if (onCreateTaskExtended != null) {
            onCreateTaskExtended(
              title,
              desc,
              cat,
              rewardStr,
              assignee,
              instructions,
              taskLink,
              appName,
              appIconUrl,
              requiredProof
            )
          } else {
            onCreateTask(title, desc, cat, rewardStr, assignee, instructions, taskLink)
          }
        } else {
          if (onUpdateTaskExtended != null) {
            onUpdateTaskExtended(
              target.id,
              title,
              desc,
              cat,
              rewardStr,
              assignee,
              instructions,
              taskLink,
              appName,
              appIconUrl,
              requiredProof
            )
          } else {
            onUpdateTask(target.id, title, desc, cat, rewardStr, assignee, instructions, taskLink)
          }
        }
        showTaskModal = false
        editingTask = null
        preselectedAssignee = null
      },
      onSaveFull = { payload ->
        val target = editingTask
        if (target == null) {
          if (onCreateTaskFull != null) {
            onCreateTaskFull(payload)
          } else if (onCreateTaskExtended != null) {
            onCreateTaskExtended(
              payload.title,
              payload.description,
              payload.category,
              payload.rewardCoinsStr,
              payload.assignee,
              payload.instructions,
              payload.taskLink,
              payload.appName,
              payload.appIconUrl,
              payload.requiredProof
            )
          } else {
            onCreateTask(
              payload.title,
              payload.description,
              payload.category,
              payload.rewardCoinsStr,
              payload.assignee,
              payload.instructions,
              payload.taskLink
            )
          }
        } else {
          if (onUpdateTaskFull != null) {
            onUpdateTaskFull(target.id, payload)
          } else if (onUpdateTaskExtended != null) {
            onUpdateTaskExtended(
              target.id,
              payload.title,
              payload.description,
              payload.category,
              payload.rewardCoinsStr,
              payload.assignee,
              payload.instructions,
              payload.taskLink,
              payload.appName,
              payload.appIconUrl,
              payload.requiredProof
            )
          } else {
            onUpdateTask(
              target.id,
              payload.title,
              payload.description,
              payload.category,
              payload.rewardCoinsStr,
              payload.assignee,
              payload.instructions,
              payload.taskLink
            )
          }
        }
        showTaskModal = false
        editingTask = null
        preselectedAssignee = null
      }
    )
  }

  val pendingSubmissionsCount =
    mergedReviewTasks.count { it.status == TaskStatus.SUBMITTED }
  val approvedSubmissionsCount =
    mergedReviewTasks.count { it.status == TaskStatus.APPROVED }
  val pendingUsersCount =
    registeredUsers.count { it.approvalStatus.equals("pending", ignoreCase = true) }

  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val drawerScope = rememberCoroutineScope()

  BackHandler(enabled = drawerState.isOpen || currentTab != AdminTab.HOME) {
    if (drawerState.isOpen) {
      drawerScope.launch { drawerState.close() }
    } else {
      navigateToTab(AdminTab.HOME)
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    drawerContent = {
      ModalDrawerSheet(
        drawerContainerColor = AdminWhiteBg,
        modifier = Modifier.width(290.dp).testTag("admin_navigation_drawer")
      ) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(vertical = 12.dp)
        ) {
          // Drawer Header
          Surface(
            color = AdminBluePrimary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              TaskFlowBrandLogo(size = 40.dp)
              Text(
                text = "TaskFlow Admin",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          NavigationDrawerItem(
            label = { Text("Dashboard Home", fontWeight = FontWeight.SemiBold) },
            icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
            selected = currentTab == AdminTab.HOME,
            onClick = {
              navigateToTab(AdminTab.HOME)
              drawerScope.launch { drawerState.close() }
            },
            colors =
              NavigationDrawerItemDefaults.colors(
                selectedContainerColor = AdminBlueTint,
                selectedIconColor = AdminBluePrimary,
                selectedTextColor = AdminBluePrimary
              ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
          )

          HorizontalDivider(
            color = AdminBorderColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
          )

          ADMIN_10_MAIN_SECTIONS.forEach { section ->
            val isSelected = currentTab == section.tab
            NavigationDrawerItem(
              label = { Text(section.label, fontWeight = FontWeight.Medium) },
              icon = { Icon(section.icon, contentDescription = null) },
              selected = isSelected,
              onClick = {
                navigateToTab(section.tab)
                drawerScope.launch { drawerState.close() }
              },
              colors =
                NavigationDrawerItemDefaults.colors(
                  selectedContainerColor = AdminBlueTint,
                  selectedIconColor = AdminBluePrimary,
                  selectedTextColor = AdminBluePrimary
                ),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
          }
        }
      }
    }
  ) {
    Scaffold(
      containerColor = AdminWhiteBg,
      floatingActionButtonPosition = androidx.compose.material3.FabPosition.Start,
      floatingActionButton = {
        if (currentTab == AdminTab.TASKS || currentTab == AdminTab.OVERVIEW) {
          FloatingActionButton(
            onClick = {
              editingTask = null
              preselectedAssignee = null
              showTaskModal = true
            },
            containerColor = AdminBluePrimary,
            contentColor = Color.White,
            modifier = Modifier.testTag("admin_create_task_fab")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(imageVector = Icons.Default.Add, contentDescription = "Create Task")
              Text("New Task", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    ) { innerPadding ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .background(AdminWhiteBg)
            .padding(innerPadding)
            .padding(horizontal = 16.dp, vertical = 8.dp)
      ) {
        if (currentTab == AdminTab.HOME) {
          AdminControlCenterHomeScreen(
            users = registeredUsers,
            tasks = activeManagedTasks,
            campaigns = campaigns,
            reviewTasks = mergedReviewTasks,
            withdrawalRequests = withdrawalRequests,
            transactions = transactions,
            activityLogs = activityLogs,
            onSelectSection = navigateToTab,
            onOpenDrawer = { drawerScope.launch { drawerState.open() } }
          )
        } else {
          // Dedicated Management Page Header with Back Navigation to Dashboard Home & Drawer Trigger
          AdminDedicatedPageHeader(
            activeTab = currentTab,
            onBackToHome = { navigateToTab(AdminTab.HOME) },
            onOpenDrawer = { drawerScope.launch { drawerState.open() } }
          )

          Spacer(modifier = Modifier.height(6.dp))

          // Ultra-compact live metrics strip on dedicated pages
          AdminMetricsBanner(
            totalTasks = tasks.size,
            pendingReviews = pendingSubmissionsCount,
            approvedSubmissions = approvedSubmissionsCount,
            totalUsers = registeredUsers.size
          )

        Spacer(modifier = Modifier.height(8.dp))

        when (currentTab) {
          AdminTab.HOME -> Unit
          AdminTab.OVERVIEW -> {
            AdminOverviewSection(
              users = registeredUsers,
              tasks = activeManagedTasks,
              campaigns = campaigns,
              reviewTasks = mergedReviewTasks,
              transactions = transactions,
              activityLogs = activityLogs,
              withdrawalRequests = withdrawalRequests,
              onNavigateTab = navigateToTab,
              onCreateTaskClick = {
                editingTask = null
                preselectedAssignee = null
                showTaskModal = true
              }
            )
          }
          AdminTab.TASKS -> {
            AdminTasksTabContent(
              tasks = activeManagedTasks,
              reviewTasks = mergedReviewTasks,
              withdrawalRequests = withdrawalRequests,
              onCreateClick = {
                editingTask = null
                preselectedAssignee = null
                showTaskModal = true
              },
              onEditTask = { task ->
                editingTask = task
                showTaskModal = true
              },
              onToggleTaskActive = onToggleTaskActive,
              onDeleteTask = onDeleteTask
            )
          }
          AdminTab.SUBMISSIONS -> {
            if (mergedReviewTasks.isEmpty() && withdrawalRequests.any { it.isDemo }) {
              LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
              ) {
                item {
                  AdminWithdrawalRequestsSection(withdrawalRequests = withdrawalRequests)
                }
              }
            } else {
              AdminSubmissionsTabContent(
                tasks = mergedReviewTasks,
                withdrawalRequests = withdrawalRequests,
                selectedFilter = submissionFilter,
                onSelectFilter = onSelectSubmissionFilter,
                onReviewSubmission = onReviewSubmission
              )
            }
          }
          AdminTab.VERIFICATION_FRAUD -> {
            AdminVerificationFraudSection(
              reviewTasks = mergedReviewTasks,
              users = registeredUsers,
              withdrawalRequests = withdrawalRequests,
              selectedFilter = submissionFilter,
              onSelectFilter = onSelectSubmissionFilter,
              onReviewSubmission = onReviewSubmission,
              onUpdateUserStatus = onUpdateUserStatus
            )
          }
          AdminTab.USERS -> {
            AdminUsersTabContent(
              users = registeredUsers,
              reviewTasks = mergedReviewTasks,
              transactions = transactions,
              onAssignTaskToUser = { user ->
                editingTask = null
                preselectedAssignee = user
                showTaskModal = true
              },
              onToggleUserStatus = onToggleUserStatus,
              onUpdateUserStatus = onUpdateUserStatus,
              onUpdateUserName = onUpdateUserName
            )
          }
          AdminTab.WITHDRAWALS -> {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(bottom = 24.dp)
            ) {
              item {
                AdminWithdrawalRequestsSection(
                  withdrawalRequests = withdrawalRequests,
                  availabilityConfig = withdrawalAvailabilityConfig,
                  adminNotifications = adminNotifications,
                  transactions = transactions,
                  isBusy = isWithdrawalBusy,
                  onAcceptRequest = onAcceptWithdrawalRequest,
                  onSendGiftCardCode = onSendGiftCardCode,
                  onCompleteUpi = onCompleteUpiWithdrawal,
                  onRejectAndRefund = onRejectWithdrawalAndRefund,
                  onUpdateAvailability = onUpdateWithdrawalAvailability,
                  onMarkAdminNotificationRead = onMarkAdminNotificationRead
                )
              }
            }
          }
          AdminTab.CAMPAIGNS -> {
            AdminCampaignsTabContent(
              campaignsState = campaignsState,
              onCreateCampaign = onCreateCampaign,
              onCreateCampaignFull = onCreateCampaignFull,
              onUpdateCampaignStatus = onUpdateCampaignStatus,
              onUpdateCampaignDetails = onUpdateCampaignDetails
            )
          }
          AdminTab.CAMPAIGN_TRACKING -> {
            AdminCampaignTrackingSection(
              state = campaignTrackingAdminState,
              onRefreshAll = onRefreshCampaignTracking,
              onSelectDateRange = onSelectCampaignTrackingDateRange,
              onLoadMoreCampaignAnalytics = onLoadMoreCampaignAnalytics,
              onLoadMoreNetworkAnalytics = onLoadMoreNetworkAnalytics,
              onLoadMoreNetworks = onLoadMoreCampaignNetworks,
              onLoadMoreConfigs = onLoadMoreCampaignConfigs,
              onSaveNetwork = onSaveCampaignNetwork,
              onToggleNetworkStatus = onToggleCampaignNetworkStatus,
              onSaveCampaignConfig = onSaveCampaignTrackingConfig,
              onToggleCampaignConfigStatus = onToggleCampaignTrackingConfigStatus,
              onClearFeedback = onClearCampaignTrackingFeedback,
              onEnsureNetworkLoaded = onEnsureCampaignNetworkLoaded,
              onSelectConversionsStatusFilter = onSelectCampaignConversionsStatusFilter,
              onApplyConversionsFilters = onApplyCampaignConversionsFilters,
              onRefreshConversions = onRefreshCampaignConversions,
              onLoadMoreConversions = onLoadMoreCampaignConversions,
              onReviewConversion = onReviewCampaignConversion,
              onNavigateToManualCampaigns = { navigateToTab(AdminTab.CAMPAIGNS) },
              onNavigateToManualTasks = { navigateToTab(AdminTab.TASKS) },
              onNavigateToProofSubmissions = { navigateToTab(AdminTab.SUBMISSIONS) }
            )
          }
          AdminTab.COINS_REWARDS -> {
            AdminCoinsRewardsSection(
              users = registeredUsers,
              reviewTasks = mergedReviewTasks,
              transactions = transactions,
              telegramTasks = telegramTasks,
              telegramClaims = telegramClaims,
              telegramConfig = telegramJoinConfig,
              promoCodes = promoCodes,
              manualBonuses = manualBonuses,
              isBusy = isWithdrawalBusy || promoAdminFeedback.isLoading,
              promoAdminFeedback = promoAdminFeedback,
              onClearPromoFeedback = onClearPromoFeedback,
              onCreateTelegramTask = onCreateTelegramTask,
              onToggleTelegramTaskActive = onToggleTelegramTaskActive,
              onSaveTelegramConfig = onSaveTelegramConfig,
              onCreatePromoCode = onCreatePromoCode,
              onTogglePromoCodeActive = onTogglePromoCodeActive,
              onCreditManualBonus = onCreditManualBonus
            )
          }
          AdminTab.ANALYTICS -> {
            AdminAnalyticsReportsSection(
              users = registeredUsers,
              tasks = activeManagedTasks,
              campaigns = campaigns,
              reviewTasks = mergedReviewTasks,
              transactions = transactions,
              withdrawalRequests = withdrawalRequests
            )
          }
          AdminTab.APP_SETTINGS -> {
            AdminAppSettingsSection(
              databaseId = databaseId,
              onOpenSecurityDialog = onOpenSecuritySheet,
              onTriggerUpdateCheck = onTriggerUpdateCheck
            )
          }
          AdminTab.ACTIVITY_LOGS -> {
            AdminActivityLogsSection(
              activityLogs = activityLogs,
              reviewTasks = mergedReviewTasks,
              tasks = activeManagedTasks,
              campaigns = campaigns,
              transactions = transactions,
              users = registeredUsers,
              withdrawalRequests = withdrawalRequests
            )
          }
          AdminTab.APPS -> {
            AdminAppsTabContent(
              appsState = appsState,
              onCreateApp = onCreateApp,
              onUpdateApp = onUpdateApp
            )
          }
          AdminTab.SUPPORT -> {
            AdminSupportManagementSection(
              supportTickets = supportTickets,
              onUpdateTicket = onUpdateSupportTicket
            )
          }
        }
      }
    }
  }
  }
}

@Composable
private fun AdminMetricsBanner(
  totalTasks: Int,
  pendingReviews: Int,
  approvedSubmissions: Int,
  totalUsers: Int
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
  ) {
    AdminMetricCard(
      label = "TOTAL TASKS",
      value = totalTasks.toString(),
      icon = Icons.Default.Task,
      modifier = Modifier.weight(1f)
    )
    AdminMetricCard(
      label = "NEEDS REVIEW",
      value = pendingReviews.toString(),
      icon = Icons.Default.RateReview,
      modifier = Modifier.weight(1f)
    )
    AdminMetricCard(
      label = "APPROVED",
      value = approvedSubmissions.toString(),
      icon = Icons.Default.CheckCircle,
      modifier = Modifier.weight(1f)
    )
    AdminMetricCard(
      label = "USERS",
      value = totalUsers.toString(),
      icon = Icons.Default.People,
      modifier = Modifier.weight(1f)
    )
  }
}

@Composable
private fun AdminMetricCard(
  label: String,
  value: String,
  icon: ImageVector,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = AdminSoftGreyBg,
    border = BorderStroke(1.dp, AdminBorderColor),
    modifier = modifier.testTag("admin_metric_${label.lowercase().replace(' ', '_')}")
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = AdminBluePrimary,
          modifier = Modifier.size(12.dp)
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = AdminTextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        color = AdminTextDark,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}



@Composable
private fun AdminTasksTabContent(
  tasks: List<TaskItem>,
  reviewTasks: List<TaskItem> = emptyList(),
  withdrawalRequests: List<DemoWithdrawalRequest>,
  onCreateClick: () -> Unit,
  onEditTask: (TaskItem) -> Unit,
  onToggleTaskActive: (TaskItem, Boolean) -> Unit,
  onDeleteTask: (String) -> Unit
) {
  var taskPendingDeletion by remember { mutableStateOf<TaskItem?>(null) }
  var taskFilter by rememberSaveable { mutableStateOf("ALL") }
  val activeTasksCount = tasks.count { it.isActive && !it.isQuotaExhausted }
  val pausedTasksCount = tasks.count { !it.isActive }
  val completedTasksCount =
    tasks.count { it.isQuotaExhausted } + reviewTasks.count { it.status == TaskStatus.APPROVED }
  val pendingReviewCount = reviewTasks.count { it.status == TaskStatus.SUBMITTED }

  val filteredTasks =
    remember(tasks, taskFilter) {
      when (taskFilter) {
        "ACTIVE" -> tasks.filter { it.isActive && !it.isQuotaExhausted }
        "PAUSED" -> tasks.filter { !it.isActive }
        "COMPLETED" -> tasks.filter { it.isQuotaExhausted || it.completedSubmissions > 0L }
        else -> tasks
      }
    }

  taskPendingDeletion?.let { targetTask ->
    AlertDialog(
      onDismissRequest = { taskPendingDeletion = null },
      modifier = Modifier.testTag("delete_task_confirm_dialog"),
      title = {
        Text(
          text = "Delete Task?",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold
        )
      },
      text = {
        Text(
          text =
            "Are you sure you want to delete \"${targetTask.title}\"? Existing user submissions, review records, and user history will be preserved.",
          style = MaterialTheme.typography.bodyMedium
        )
      },
      confirmButton = {
        Button(
          onClick = {
            val idToDelete = targetTask.id
            taskPendingDeletion = null
            onDeleteTask(idToDelete)
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError
            ),
          modifier = Modifier.testTag("confirm_delete_task_button")
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { taskPendingDeletion = null },
          modifier = Modifier.testTag("cancel_delete_task_button")
        ) {
          Text("Cancel")
        }
      }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(bottom = 88.dp)
  ) {
    // Task Status Summary Strip at the TOP of Tasks Management
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        listOf(
          "ALL" to "Total (${tasks.size})",
          "ACTIVE" to "Active ($activeTasksCount)",
          "PAUSED" to "Paused ($pausedTasksCount)",
          "COMPLETED" to "Completed ($completedTasksCount)"
        ).forEach { (key, label) ->
          FilterChip(
            selected = taskFilter == key,
            onClick = { taskFilter = key },
            label = { Text(label) }
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = AdminAmberTint,
          modifier = Modifier.align(Alignment.CenterVertically)
        ) {
          Text(
            text = "Pending Proofs: $pendingReviewCount",
            style = MaterialTheme.typography.labelSmall,
            color = AdminAmberWarning,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          )
        }
      }
    }

    if (filteredTasks.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          shape = RoundedCornerShape(24.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.Default.AdminPanelSettings,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No Tasks Created Yet",
              style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Tap below to create your first task.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
              onClick = onCreateClick,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("empty_state_create_task_button")
            ) {
              Icon(imageVector = Icons.Default.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Create First Task")
            }
          }
        }
      }
    } else {
      items(filteredTasks, key = { it.id }) { task ->
        val appOrSiteLabel = resolveAppOrWebsiteLabel(task)
        Card(
          modifier = Modifier.fillMaxWidth().testTag("admin_task_card_${task.id}"),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                StatusBadge(status = task.status, isActive = task.isActive)
                Surface(
                  shape = RoundedCornerShape(50),
                  color =
                    if (task.isActive) {
                      MaterialTheme.colorScheme.primaryContainer
                    } else {
                      MaterialTheme.colorScheme.errorContainer
                    },
                  modifier = Modifier.testTag("task_active_badge_${task.id}")
                ) {
                  Text(
                    text = if (task.isActive) "Active" else "Deactivated",
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (task.isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onErrorContainer
                      },
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                  )
                }
              }
              RewardBadge(rewardCents = com.example.data.model.coinsToCents(task.getEffectiveRewardCoins()))
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              AppIconThumbnail(
                appIconUrl = task.appIconUrl,
                appName = task.appName,
                category = task.category,
                size = 48.dp
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(text = task.title, style = MaterialTheme.typography.titleLarge)
                Text(
                  text = "$appOrSiteLabel • ${task.category}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.SemiBold
                )
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
              text = task.description,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (task.instructions.isNotBlank()) {
              Spacer(modifier = Modifier.height(8.dp))
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(
                    text = "INSTRUCTIONS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = task.instructions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }

            if (task.requiredProof.isNotBlank()) {
              Spacer(modifier = Modifier.height(8.dp))
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(10.dp)) {
                  Text(
                    text = "REQUIRED PROOF",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = task.requiredProof,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }

            if (task.taskLink.isNotBlank()) {
              Spacer(modifier = Modifier.height(10.dp))
              ClickableTaskLinkCard(
                url = task.taskLink,
                label = "TASK LINK",
                testTag = "admin_task_link_${task.id}"
              )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Assignee: ${task.assignedUserName}",
                  style = MaterialTheme.typography.labelLarge
                )
                Text(
                  text = "${formatVisibleUserEmail(task.assignedUserEmail)} • ${task.category}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                OutlinedButton(
                  onClick = { onToggleTaskActive(task, !task.isActive) },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("toggle_task_active_${task.id}")
                ) {
                  Text(
                    text = if (task.isActive) "Deactivate" else "Activate",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                  )
                }
                IconButton(
                  onClick = { onEditTask(task) },
                  modifier = Modifier.testTag("edit_task_${task.id}")
                ) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Task",
                    tint = MaterialTheme.colorScheme.primary
                  )
                }
                IconButton(
                  onClick = { taskPendingDeletion = task },
                  modifier = Modifier.testTag("delete_task_${task.id}")
                ) {
                  Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Task",
                    tint = MaterialTheme.colorScheme.error
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun AdminSubmissionsTabContent(
  tasks: List<TaskItem>,
  withdrawalRequests: List<DemoWithdrawalRequest>,
  selectedFilter: String,
  onSelectFilter: (String) -> Unit,
  onReviewSubmission: (TaskItem, Boolean, String) -> Unit,
  suspiciousSubmissionIds: Set<String> = emptySet()
) {
  val filtered =
    remember(tasks, selectedFilter) {
      when (selectedFilter) {
        "all" -> tasks.filter { it.status != TaskStatus.PENDING }
        else -> tasks.filter { it.status == selectedFilter }
      }
    }

  val filterOptions =
    listOf(
      TaskStatus.SUBMITTED to "Needs Review (${tasks.count { it.status == TaskStatus.SUBMITTED }})",
      TaskStatus.APPROVED to "Approved (${tasks.count { it.status == TaskStatus.APPROVED }})",
      TaskStatus.REJECTED to "Rejected (${tasks.count { it.status == TaskStatus.REJECTED }})",
      "all" to "All Submissions (${tasks.count { it.status != TaskStatus.PENDING }})"
    )

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      filterOptions.forEach { (key, label) ->
        FilterChip(
          selected = selectedFilter == key,
          onClick = { onSelectFilter(key) },
          label = { Text(label) },
          modifier = Modifier.testTag("admin_submission_filter_$key")
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      contentPadding = PaddingValues(bottom = 24.dp)
    ) {
      if (filtered.isEmpty()) {
        item {
          Box(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = "No submissions in this queue.",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      } else {
        items(filtered, key = { it.id }) { task ->
          SubmissionReviewCard(
            task = task,
            isFlaggedSuspicious = suspiciousSubmissionIds.contains(task.id),
            onReview = { approve, feedback -> onReviewSubmission(task, approve, feedback) }
          )
        }
      }
    }
  }
}

@Composable
private fun SubmissionReviewCard(
  task: TaskItem,
  isFlaggedSuspicious: Boolean = false,
  onReview: (Boolean, String) -> Unit
) {
  var feedbackInput by rememberSaveable(task.id) { mutableStateOf(task.adminFeedback) }
  var showFullSizeImage by rememberSaveable(task.id) { mutableStateOf(false) }
  var showTechnicalDetails by rememberSaveable(task.id) { mutableStateOf(false) }
  val isReviewable = task.status == TaskStatus.SUBMITTED
  val submissionDateStr =
    task.updatedAt?.toDate()?.let {
      SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(it)
    } ?: "Recently submitted"
  val appOrSiteLabel = resolveAppOrWebsiteLabel(task)

  if (showFullSizeImage && task.proofImageUrl.isNotBlank()) {
    FullSizeImageDialog(
      imageUrl = task.proofImageUrl,
      title = "Proof Screenshot • ${task.title}",
      storagePath = task.proofStoragePath,
      onDismiss = { showFullSizeImage = false }
    )
  }

  if (showTechnicalDetails) {
    AlertDialog(
      onDismissRequest = { showTechnicalDetails = false },
      modifier = Modifier.testTag("submission_technical_details_dialog_${task.id}"),
      title = {
        Text(
          text = "Submission Technical Details",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          AdminDetailInfoRow(label = "Submitted By", value = task.assignedUserName)
          AdminDetailInfoRow(label = "User UID", value = task.assignedUserId)
          AdminDetailInfoRow(label = "Task ID", value = task.id)
          if (task.proofStoragePath.isNotBlank()) {
            AdminDetailInfoRow(label = "Storage Ref", value = task.proofStoragePath)
          }
          AdminDetailInfoRow(label = "Submitted At", value = submissionDateStr)
        }
      },
      confirmButton = {
        TextButton(onClick = { showTechnicalDetails = false }) {
          Text("Close")
        }
      }
    )
  }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("submission_review_card_${task.id}"),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          StatusBadge(status = task.status)
          if (isFlaggedSuspicious) {
            Surface(
              shape = RoundedCornerShape(50),
              color = MaterialTheme.colorScheme.errorContainer
            ) {
              Text(
                text = "Duplicate / Flagged",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
        }
        RewardBadge(rewardCents = com.example.data.model.coinsToCents(task.getEffectiveRewardCoins()))
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        AppIconThumbnail(
          appIconUrl = task.appIconUrl,
          appName = task.appName,
          category = task.category,
          size = 46.dp
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(text = task.title, style = MaterialTheme.typography.titleLarge)
          Text(
            text = "$appOrSiteLabel • ${formatVisibleUserEmail(task.assignedUserEmail)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Clean Submission Metadata Summary (Raw IDs moved to secondary Technical Details dialog; testTags preserved)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Text(
              text = "Member: ${task.assignedUserName}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.testTag("review_user_name_${task.id}")
            )
            Text(
              text = "Submitted: $submissionDateStr",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.testTag("review_submission_date_${task.id}")
            )
            Row {
              Box(modifier = Modifier.size(1.dp).testTag("review_user_uid_${task.id}"))
              Box(modifier = Modifier.size(1.dp).testTag("review_task_id_${task.id}"))
            }
          }
          TextButton(
            onClick = { showTechnicalDetails = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.testTag("review_technical_details_btn_${task.id}")
          ) {
            Text(
              text = "Details",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      if (task.taskLink.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        ClickableTaskLinkCard(
          url = task.taskLink,
          label = "TASK LINK",
          testTag = "review_task_link_${task.id}"
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // 1. Written Proof Section
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text(
            text = "WRITTEN PROOF",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = task.proofText.ifBlank { "(No proof text submitted)" },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.testTag("review_proof_text_${task.id}")
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // 2. Uploaded Photo / Screenshot Proof Section
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Icon(
                imageVector = Icons.Default.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = "SCREENSHOT PROOF",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          if (task.proofImageUrl.isNotBlank()) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(190.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.surface)
                  .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(12.dp)
                  )
                  .clickable { showFullSizeImage = true }
                  .testTag("review_proof_image_${task.id}"),
              contentAlignment = Alignment.Center
            ) {
              ProofImageView(
                imageSource = task.proofImageUrl,
                contentDescription = "Submitted proof screenshot",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
              )
            }

            if (task.proofStoragePath.isNotBlank()) {
              Box(modifier = Modifier.size(1.dp).testTag("review_proof_storage_path_${task.id}"))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
              onClick = { showFullSizeImage = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("view_full_image_${task.id}")
            ) {
              Icon(
                imageVector = Icons.Default.ZoomIn,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Inspect Full-Size Screenshot")
            }
          } else {
            Text(
              text = "(No proof image URL attached)",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      OutlinedTextField(
        value = if (isReviewable) feedbackInput else task.adminFeedback,
        onValueChange = { if (isReviewable) feedbackInput = it },
        enabled = isReviewable,
        label = { Text("Admin Review Note (Optional)") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("admin_feedback_input_${task.id}")
      )

      if (isReviewable) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = { onReview(false, feedbackInput) },
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
              ),
            modifier = Modifier.weight(1f).testTag("reject_submission_${task.id}")
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reject")
          }

          Button(
            onClick = { onReview(true, feedbackInput) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.3f).testTag("approve_submission_${task.id}")
          ) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Approve & Credit")
          }
        }
      }
    }
  }
}

@Composable
private fun AdminUsersTabContent(
  users: List<UserProfile>,
  reviewTasks: List<TaskItem> = emptyList(),
  transactions: List<TransactionRecord> = emptyList(),
  onAssignTaskToUser: (UserProfile) -> Unit,
  onToggleUserStatus: (UserProfile) -> Unit,
  onUpdateUserStatus: ((UserProfile, String) -> Unit)? = null,
  onUpdateUserName: ((UserProfile, String) -> Unit)? = null
) {
  var searchQuery by rememberSaveable { mutableStateOf("") }
  var selectedFilter by rememberSaveable { mutableStateOf("ALL") }
  var selectedUserForDetail by remember { mutableStateOf<UserProfile?>(null) }
  var pendingStatusChange by remember { mutableStateOf<Pair<UserProfile, String>?>(null) }

  val pendingCount = remember(users) {
    users.count { it.approvalStatus.equals("pending", ignoreCase = true) }
  }
  val approvedCount = remember(users) {
    users.count { it.approvalStatus.equals("approved", ignoreCase = true) }
  }
  val suspendedCount = remember(users) {
    users.count { it.approvalStatus.equals("suspended", ignoreCase = true) }
  }

  val filteredUsers = remember(users, searchQuery, selectedFilter) {
    users.filter { user ->
      val matchesFilter = when (selectedFilter) {
        "PENDING" -> user.approvalStatus.equals("pending", ignoreCase = true)
        "APPROVED" -> user.approvalStatus.equals("approved", ignoreCase = true)
        "SUSPENDED" -> user.approvalStatus.equals("suspended", ignoreCase = true)
        else -> true
      }
      val matchesSearch = if (searchQuery.isBlank()) {
        true
      } else {
        val query = searchQuery.trim().lowercase(Locale.US)
        user.displayName.lowercase(Locale.US).contains(query) ||
          user.email.lowercase(Locale.US).contains(query) ||
          user.userId.lowercase(Locale.US).contains(query)
      }
      matchesFilter && matchesSearch
    }
  }

  // Confirmation Dialog before modifying user approval status
  pendingStatusChange?.let { (user, targetStatus) ->
    AlertDialog(
      onDismissRequest = { pendingStatusChange = null },
      modifier = Modifier.testTag("admin_user_confirm_dialog"),
      title = {
        Text(
          text = "Confirm Status Change",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold
        )
      },
      text = {
        Text(
          text = "Are you sure you want to change ${user.displayName.ifBlank { "this user" }} status to ${targetStatus.uppercase(Locale.US)}?\n\nEmail: ${formatVisibleUserEmail(user.email, user.role)}",
          style = MaterialTheme.typography.bodyMedium
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (onUpdateUserStatus != null) {
              onUpdateUserStatus(user, targetStatus)
            } else {
              onToggleUserStatus(user)
            }
            pendingStatusChange = null
            if (selectedUserForDetail?.id == user.id || selectedUserForDetail?.userId == user.userId) {
              selectedUserForDetail = null
            }
          },
          modifier = Modifier.testTag("admin_user_confirm_status_btn")
        ) {
          Text("Confirm ${targetStatus.replaceFirstChar { it.uppercase() }}")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingStatusChange = null }) {
          Text("Cancel")
        }
      }
    )
  }

  // User Detail Dialog with User Task History & Reward History
  selectedUserForDetail?.let { user ->
    val uid = user.userId.ifBlank { user.id }
    val formattedDate =
      (user.createdAt ?: user.updatedAt)?.toDate()?.let {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(it)
      } ?: "Recently registered"

    val userTaskHistory =
      remember(reviewTasks, uid) {
        reviewTasks.filter { it.assignedUserId == uid }
      }
    val userRewardHistory =
      remember(transactions, uid) {
        transactions.filter { it.userId == uid }
      }

    var isEditingName by remember(user) { mutableStateOf(false) }
    var editedNameInput by remember(user) { mutableStateOf(user.displayName) }

    AlertDialog(
      onDismissRequest = { selectedUserForDetail = null },
      modifier = Modifier.testTag("admin_user_detail_dialog"),
      title = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = (user.displayName.firstOrNull() ?: 'U').uppercaseChar().toString(),
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer
            )
          }
          Column {
            Text(
              text = user.displayName.ifBlank { "User Profile" },
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = formatVisibleUserEmail(user.email, user.role),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (isEditingName) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text(
                text = "Edit Display Name",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
              )
              OutlinedTextField(
                value = editedNameInput,
                onValueChange = { editedNameInput = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_edit_user_name_input")
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Button(
                  onClick = {
                    val trimmed = editedNameInput.trim()
                    if (trimmed.isNotEmpty()) {
                      onUpdateUserName?.invoke(user, trimmed)
                      selectedUserForDetail = user.copy(displayName = trimmed)
                      isEditingName = false
                    }
                  },
                  modifier = Modifier.weight(1f).testTag("admin_save_user_name_btn")
                ) {
                  Text("Save")
                }
                OutlinedButton(
                  onClick = {
                    editedNameInput = user.displayName
                    isEditingName = false
                  },
                  modifier = Modifier.weight(1f)
                ) {
                  Text("Cancel")
                }
              }
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                AdminDetailInfoRow(label = "Display Name", value = user.displayName.ifBlank { "Unset" })
              }
              IconButton(
                onClick = { isEditingName = true },
                modifier = Modifier.testTag("admin_start_edit_user_name_btn")
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = "Edit User Name",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }

          AdminDetailInfoRow(label = "User ID", value = uid)
          AdminDetailInfoRow(label = "Role", value = user.role.uppercase(Locale.US))
          AdminDetailInfoRow(label = "Approval Status", value = user.approvalStatus.uppercase(Locale.US))
          val userBalanceCoinsText =
            if (user.balanceCents > 0L) {
              "${formatCoins(user.getEffectiveBalanceCoins())} (${formatRewardInr(user.balanceCents)})"
            } else {
              formatCoins(user.getEffectiveBalanceCoins())
            }
          AdminDetailInfoRow(label = "Available Balance", value = userBalanceCoinsText)
          AdminDetailInfoRow(label = "Completed Tasks", value = "${user.completedTasksCount}")
          if (user.assignedTaskId.isNotBlank()) {
            AdminDetailInfoRow(label = "Assigned Task ID", value = user.assignedTaskId)
          }
          AdminDetailInfoRow(label = "Registered At", value = formattedDate)

          Spacer(modifier = Modifier.height(6.dp))

          // User Task History
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = "USER TASK HISTORY (${userTaskHistory.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
              )
              if (userTaskHistory.isEmpty()) {
                Text(
                  text = "No task submissions recorded for this user.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              } else {
                userTaskHistory.take(5).forEach { sub ->
                  val effectiveSubCoins = sub.getEffectiveRewardCoins()
                  val subCoins = formatCoins(effectiveSubCoins)
                  val effectiveSubCents = com.example.data.model.coinsToCents(effectiveSubCoins)
                  val subSecondaryInr =
                    if (effectiveSubCents > 0L) " • ${formatRewardInr(effectiveSubCents)}" else ""
                  Text(
                    text = "• ${sub.title} — ${TaskStatus.label(sub.status)} ($subCoins$subSecondaryInr)",
                    style = MaterialTheme.typography.bodySmall
                  )
                }
              }
            }
          }

          // User Reward History
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = "USER REWARD HISTORY (${userRewardHistory.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
              )
              if (userRewardHistory.isEmpty()) {
                Text(
                  text = "No coin ledger entries recorded yet.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              } else {
                userRewardHistory.take(5).forEach { tx ->
                  val isDebit = TransactionType.isDebitOrReversalType(tx.type)
                  val sign = if (isDebit) "-" else "+"
                  val txCoins = formatCoins(tx.getEffectiveAmountCoins())
                  val txSecondaryInr =
                    if (tx.amountCents > 0L) " (${formatRewardInr(tx.amountCents)})" else ""
                  Text(
                    text = "• ${tx.title}: $sign$txCoins$txSecondaryInr",
                    style = MaterialTheme.typography.bodySmall
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          Text(
            text = "Status Actions:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            if (user.approvalStatus != "approved") {
              Button(
                onClick = { pendingStatusChange = Pair(user, "approved") },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("dialog_approve_user_btn")
              ) {
                Text("Approve")
              }
            }
            if (user.approvalStatus != "suspended") {
              OutlinedButton(
                onClick = { pendingStatusChange = Pair(user, "suspended") },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("dialog_suspend_user_btn")
              ) {
                Text("Suspend")
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedUserForDetail = null }) {
          Text("Close")
        }
      }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("admin_users_tab_content"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = PaddingValues(bottom = 24.dp)
  ) {
    // 1. Search Bar
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search users by name, email or ID...") },
        leadingIcon = {
          Icon(Icons.Default.Search, contentDescription = "Search Users")
        },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { searchQuery = "" }) {
              Icon(Icons.Default.Close, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("admin_user_search_input")
      )
    }

    // 2. Filter Tabs (Pending, Approved, Suspended, All)
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        FilterChip(
          selected = selectedFilter == "ALL",
          onClick = { selectedFilter = "ALL" },
          label = { Text("All (${users.size})") },
          modifier = Modifier.testTag("admin_user_filter_all")
        )
        FilterChip(
          selected = selectedFilter == "PENDING",
          onClick = { selectedFilter = "PENDING" },
          label = { Text("Pending ($pendingCount)") },
          modifier = Modifier.testTag("admin_user_filter_pending")
        )
        FilterChip(
          selected = selectedFilter == "APPROVED",
          onClick = { selectedFilter = "APPROVED" },
          label = { Text("Approved ($approvedCount)") },
          modifier = Modifier.testTag("admin_user_filter_approved")
        )
        FilterChip(
          selected = selectedFilter == "SUSPENDED",
          onClick = { selectedFilter = "SUSPENDED" },
          label = { Text("Suspended ($suspendedCount)") },
          modifier = Modifier.testTag("admin_user_filter_suspended")
        )
      }
    }

    // 3. User Cards or Empty State
    if (filteredUsers.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
          )
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Default.People,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(40.dp)
            )
            Text(
              text = if (searchQuery.isNotBlank()) "No users match '$searchQuery'" else "No users in this category",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center
            )
            Text(
              text = "Try switching the filter tab or clearing your search query.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    } else {
      val uniqueFilteredUsers =
        filteredUsers.distinctBy { it.userId.ifBlank { it.id.ifBlank { it.email } } }
      items(
        uniqueFilteredUsers,
        key = { it.userId.ifBlank { it.id.ifBlank { it.email.ifBlank { "user_${it.hashCode()}" } } } }
      ) { user ->
        val uid = user.userId.ifBlank { user.id }
        val statusUpper = user.approvalStatus.uppercase(Locale.US)
        val statusColor = when (user.approvalStatus.lowercase(Locale.US)) {
          "approved" -> AdminGreenSuccess
          "suspended" -> MaterialTheme.colorScheme.error
          else -> androidx.compose.ui.graphics.Color(0xFFD97706)
        }
        val statusBg = statusColor.copy(alpha = 0.12f)

        Card(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .clickable { selectedUserForDetail = user }
              .testTag("admin_user_card_$uid"),
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
              ) {
                Box(
                  modifier =
                    Modifier.size(38.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primaryContainer),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = (user.displayName.firstOrNull() ?: 'U').uppercaseChar().toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                  )
                }
                Column {
                  Text(
                    text = user.displayName.ifBlank { "User" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text(
                    text = formatVisibleUserEmail(user.email, user.role),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
              RewardBadge(rewardCents = user.balanceCents)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Surface(
                  shape = RoundedCornerShape(50),
                  color = statusBg
                ) {
                  Text(
                    text = statusUpper,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                  )
                }
                Surface(
                  shape = RoundedCornerShape(50),
                  color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                  Text(
                    text = user.role.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                  )
                }
              }

              Text(
                text = "Completed: ${user.completedTasksCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              // Status Toggle Button with Confirmation
              when (user.approvalStatus.lowercase(Locale.US)) {
                "approved" -> {
                  OutlinedButton(
                    onClick = { pendingStatusChange = Pair(user, "suspended") },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                      contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.weight(1f).testTag("toggle_user_status_$uid")
                  ) {
                    Text("Suspend")
                  }
                }
                "suspended" -> {
                  Button(
                    onClick = { pendingStatusChange = Pair(user, "approved") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("toggle_user_status_$uid")
                  ) {
                    Text("Reactivate")
                  }
                }
                else -> {
                  // Pending
                  Button(
                    onClick = { pendingStatusChange = Pair(user, "approved") },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("toggle_user_status_$uid")
                  ) {
                    Text("Approve")
                  }
                  OutlinedButton(
                    onClick = { pendingStatusChange = Pair(user, "suspended") },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                      contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.weight(1f).testTag("reject_user_status_$uid")
                  ) {
                    Text("Reject")
                  }
                }
              }

              Button(
                onClick = { onAssignTaskToUser(user) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1.1f).testTag("assign_task_to_user_$uid")
              ) {
                Icon(
                  imageVector = Icons.Default.Add,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Assign Task")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AdminDetailInfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold
    )
  }
}

/**
 * ONE Unified Task / Campaign Creation & Edit Form (`TaskEditorDialog`)
 * Organized into step-by-step sections inside the same form:
 * - Section A: Basic Task / Campaign Info (Title, App/Website Name, Icon, Category)
 * - Section B: Link, Reward & Availability (Coins, HTTPS URL, Active/Paused status)
 * - Section C: Installation & Dynamic Step-by-Step Instructions (Add/Edit/Delete/Reorder steps + Duration)
 * - Section D: Proof & Verification Requirements (Mandatory Written + Screenshot Proof, Sample Reference Image)
 * - Section E: Campaign Quota, Schedule & Eligibility (Quota, Start/End Dates, Eligibility Rules, Assignee)
 * - Live User Task Preview Before Publishing
 */
@Composable
private fun TaskEditorDialog(
  existingTask: TaskItem?,
  registeredUsers: List<UserProfile>,
  campaigns: List<CampaignItem> = emptyList(),
  defaultAssignee: UserProfile?,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    description: String,
    category: String,
    rewardInr: String,
    assignee: UserProfile,
    instructions: String,
    taskLink: String,
    appName: String,
    appIconUrl: String,
    requiredProof: String
  ) -> Unit,
  onSaveFull: ((UnifiedTaskFormPayload) -> Unit)? = null
) {
  val context = LocalContext.current
  var title by rememberSaveable { mutableStateOf(existingTask?.title ?: "") }
  var appName by rememberSaveable { mutableStateOf(existingTask?.appName ?: "") }
  var appIconUrl by rememberSaveable { mutableStateOf(existingTask?.appIconUrl ?: "") }
  var taskLink by rememberSaveable { mutableStateOf(existingTask?.taskLink ?: "") }
  var category by rememberSaveable {
    mutableStateOf(existingTask?.category ?: TaskCategories.ALL.first())
  }
  var rewardCoinsStr by rememberSaveable {
    mutableStateOf(
      existingTask?.let { "${it.getEffectiveRewardCoins()}" } ?: "500"
    )
  }
  var description by rememberSaveable { mutableStateOf(existingTask?.description ?: "") }
  var installationInstructions by rememberSaveable {
    mutableStateOf(existingTask?.installationInstructions ?: "")
  }
  var instructions by rememberSaveable { mutableStateOf(existingTask?.instructions ?: "") }
  var requiredProof by rememberSaveable {
    mutableStateOf(
      existingTask?.requiredProof
        ?: "Submit written completion notes and a clear screenshot showing the completed task."
    )
  }
  var completionDurationStr by rememberSaveable {
    mutableStateOf((existingTask?.completionDurationMinutes ?: 5).toString())
  }
  var targetQuotaStr by rememberSaveable {
    mutableStateOf((existingTask?.targetSubmissions ?: 0L).toString())
  }
  var startDate by rememberSaveable { mutableStateOf(existingTask?.startDate ?: "") }
  var endDate by rememberSaveable { mutableStateOf(existingTask?.endDate ?: "") }
  var eligibilityRules by rememberSaveable {
    mutableStateOf(existingTask?.eligibilityRules?.ifBlank { "All Approved Users" } ?: "All Approved Users")
  }
  var selectedCampaignId by rememberSaveable { mutableStateOf(existingTask?.campaignId ?: "") }
  var isTaskActive by rememberSaveable { mutableStateOf(existingTask?.isActive ?: true) }
  var showUserPreview by rememberSaveable { mutableStateOf(false) }

  // Dynamic step-by-step builder state
  var dynamicSteps by remember {
    mutableStateOf(existingTask?.steps ?: emptyList())
  }
  var newStepTitle by rememberSaveable { mutableStateOf("") }
  var newStepDesc by rememberSaveable { mutableStateOf("") }

  // Sample / Reference proof screenshots
  var referenceImages by remember {
    mutableStateOf(existingTask?.referenceImages ?: emptyList())
  }
  var refImageUrlInput by rememberSaveable { mutableStateOf("") }

  val iconPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
      if (uri != null) {
        val dataUri =
          encodeGalleryImageAsDataUri(context, uri, maxDimensionPx = 256, initialQuality = 75)
        appIconUrl = dataUri ?: uri.toString()
      }
    }

  val refImagePickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
      if (uri != null) {
        val dataUri =
          encodeGalleryImageAsDataUri(context, uri, maxDimensionPx = 512, initialQuality = 75)
        val encoded = dataUri ?: uri.toString()
        referenceImages = referenceImages + encoded
      }
    }

  val allUsersOption = remember {
    UserProfile(
      id = "all_users",
      userId = "all_users",
      displayName = "All Approved Users",
      email = "all@taskflow.app",
      role = "admin"
    )
  }

  var selectedAssignee by remember {
    mutableStateOf(
      existingTask?.let { t ->
        if (
          t.assignedUserName.equals("All Approved Users", ignoreCase = true) ||
            t.assignedUserId == "all_users" ||
            t.assignedUserId.isBlank()
        ) {
          allUsersOption
        } else {
          registeredUsers.firstOrNull { (it.userId.ifBlank { it.id }) == t.assignedUserId }
            ?: allUsersOption
        }
      } ?: defaultAssignee ?: allUsersOption
    )
  }

  val normalizedTaskLink = normalizeTaskUrl(taskLink)
  val isLinkValid = normalizedTaskLink.isBlank() || isValidTaskUrl(normalizedTaskLink)
  val isIconValid = appIconUrl.isBlank() || isValidImageUrlOrDataUri(appIconUrl)
  val isRewardValid = (rewardCoinsStr.trim().toLongOrNull() ?: 0L) >= 2L
  val canSave =
    title.isNotBlank() &&
      description.isNotBlank() &&
      isRewardValid &&
      isLinkValid &&
      isIconValid

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (existingTask == null) "Create Task" else "Edit Task",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f)
        )
        OutlinedButton(
          onClick = { showUserPreview = !showUserPreview },
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          modifier = Modifier.testTag("task_modal_preview_button")
        ) {
          Text(
            text = if (showUserPreview) "Back to Form" else "Preview",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    },
    text = {
      if (showUserPreview) {
        // LIVE USER PREVIEW MODE BEFORE PUBLISHING
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer
          ) {
            Text(
              text = "USER PREVIEW",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(10.dp)
            )
          }

          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppIconThumbnail(
                  appIconUrl = appIconUrl,
                  appName = appName,
                  category = category,
                  size = 44.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(title.ifBlank { "Untitled Task" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                  Text("${appName.ifBlank { category }} • $category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                RewardBadge(rewardCents = com.example.data.model.coinsToCents(rewardCoinsStr.toLongOrNull() ?: 500L))
              }
              Text(description.ifBlank { "No description entered yet." }, style = MaterialTheme.typography.bodySmall)
              if (installationInstructions.isNotBlank()) {
                Text("Install Guide: $installationInstructions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              Text("UNIFIED STEP-BY-STEP INSTRUCTIONS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
              if (dynamicSteps.isNotEmpty()) {
                dynamicSteps.forEachIndexed { idx, step ->
                  Text("${idx + 1}. ${step.title}: ${step.instructions}", style = MaterialTheme.typography.bodySmall)
                }
              } else {
                Text(instructions.ifBlank { "1. Open link\n2. Complete action\n3. Submit written + screenshot proof" }, style = MaterialTheme.typography.bodySmall)
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              Text("Required Proof (Mandatory Text + Screenshot): $requiredProof", style = MaterialTheme.typography.labelSmall)
              Text(
                text = "Duration: ${completionDurationStr.ifBlank { "5" }} mins • Quota: ${if ((targetQuotaStr.toLongOrNull() ?: 0L) > 0L) targetQuotaStr else "Unlimited"} • Eligibility: $eligibilityRules",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // SECTION A: BASIC INFO
          Text(
            text = "1. Basic Info",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )

          // 1. Task Title
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Task Title") },
            placeholder = { Text("e.g., Install & Review App") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_title_input")
          )

          // 2. App Name or Website Name
          OutlinedTextField(
            value = appName,
            onValueChange = { appName = it },
            label = { Text("App / Website Name") },
            placeholder = { Text("e.g., TaskFlow / Acme Store") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_app_name_input")
          )

          // 3. Optional App Icon / Image
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            AppIconThumbnail(
              appIconUrl = appIconUrl,
              appName = appName,
              category = category,
              size = 48.dp
            )
            Column(modifier = Modifier.weight(1f)) {
              OutlinedTextField(
                value =
                  if (appIconUrl.startsWith("data:image/")) {
                    "(Gallery Image Attached)"
                  } else {
                    appIconUrl
                  },
                onValueChange = {
                  if (!it.startsWith("(Gallery")) {
                    appIconUrl = it
                  }
                },
                label = { Text("App Icon URL (Optional)") },
                placeholder = { Text("https://example.com/icon.png") },
                singleLine = true,
                isError = !isIconValid,
                modifier = Modifier.fillMaxWidth().testTag("task_modal_app_icon_input")
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    iconPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.testTag("task_modal_pick_icon_button")
                ) {
                  Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Gallery Icon", style = MaterialTheme.typography.labelSmall)
                }
                if (appIconUrl.isNotBlank()) {
                  TextButton(
                    onClick = { appIconUrl = "" },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text("Clear Icon", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }

          // 4. Task Category
          Text(
            text = "Category",
            style = MaterialTheme.typography.labelLarge
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            TaskCategories.ALL.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat) },
                modifier = Modifier.testTag("task_modal_category_$cat")
              )
            }
          }

          // SECTION B: LINK, REWARD & DESCRIPTION
          Text(
            text = "2. Reward & Link",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )

          // 5. Reward Amount (Coins)
          OutlinedTextField(
            value = rewardCoinsStr,
            onValueChange = { rewardCoinsStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("Reward (Coins)") },
            placeholder = { Text("e.g. 500") },
            singleLine = true,
            isError = rewardCoinsStr.isNotBlank() && !isRewardValid,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_reward_input")
          )

          // 6. Download / Website URL
          OutlinedTextField(
            value = taskLink,
            onValueChange = { taskLink = it },
            label = { Text("Task Link (HTTPS)") },
            placeholder = { Text("https://play.google.com/store/apps/details?id=...") },
            singleLine = true,
            isError = taskLink.isNotBlank() && !isLinkValid,
            supportingText = {
              if (taskLink.isNotBlank() && !isLinkValid) {
                Text(
                  text = "Enter a valid HTTPS URL (e.g., https://play.google.com/...).",
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier.testTag("task_modal_link_error")
                )
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("task_modal_link_input")
          )

          // 7. Task Description
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description") },
            placeholder = { Text("Short task summary…") },
            minLines = 2,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_desc_input")
          )

          // SECTION C: INSTRUCTIONS
          Text(
            text = "3. Instructions",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )

          OutlinedTextField(
            value = installationInstructions,
            onValueChange = { installationInstructions = it },
            label = { Text("Install Notes (Optional)") },
            placeholder = { Text("e.g., Download from Play Store") },
            singleLine = false,
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_install_instructions_input")
          )

          // 8. Step-by-Step Instructions
          OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            label = { Text("Instructions") },
            placeholder = {
              Text(
                "1. Open link\n2. Complete task\n3. Submit screenshot proof"
              )
            },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_instructions_input")
          )

          // Dynamic Step Builder
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "Steps (${dynamicSteps.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
              )
              dynamicSteps.forEachIndexed { idx, step ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = "${idx + 1}. ${step.title}: ${step.instructions}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                  )
                  Row {
                    if (idx > 0) {
                      TextButton(
                        onClick = {
                          val mutable = dynamicSteps.toMutableList()
                          val item = mutable.removeAt(idx)
                          mutable.add(idx - 1, item)
                          dynamicSteps =
                            mutable.mapIndexed { i, s -> s.copy(stepNumber = i + 1) }
                        },
                        contentPadding = PaddingValues(2.dp)
                      ) {
                        Text("↑")
                      }
                    }
                    if (idx < dynamicSteps.lastIndex) {
                      TextButton(
                        onClick = {
                          val mutable = dynamicSteps.toMutableList()
                          val item = mutable.removeAt(idx)
                          mutable.add(idx + 1, item)
                          dynamicSteps =
                            mutable.mapIndexed { i, s -> s.copy(stepNumber = i + 1) }
                        },
                        contentPadding = PaddingValues(2.dp)
                      ) {
                        Text("↓")
                      }
                    }
                    IconButton(
                      onClick = {
                        dynamicSteps =
                          dynamicSteps
                            .filterIndexed { i, _ -> i != idx }
                            .mapIndexed { i, s -> s.copy(stepNumber = i + 1) }
                      },
                      modifier = Modifier.size(28.dp)
                    ) {
                      Icon(Icons.Default.Delete, contentDescription = "Delete Step", modifier = Modifier.size(16.dp))
                    }
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                OutlinedTextField(
                  value = newStepTitle,
                  onValueChange = { newStepTitle = it },
                  label = { Text("Step Title") },
                  singleLine = true,
                  modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                  value = newStepDesc,
                  onValueChange = { newStepDesc = it },
                  label = { Text("Step Action") },
                  singleLine = true,
                  modifier = Modifier.weight(1.2f)
                )
              }
              OutlinedButton(
                onClick = {
                  if (newStepTitle.isNotBlank() || newStepDesc.isNotBlank()) {
                    val nextNum = dynamicSteps.size + 1
                    val added =
                      TaskStep(
                        stepNumber = nextNum,
                        title = newStepTitle.trim().ifBlank { "Step $nextNum" },
                        instructions = newStepDesc.trim().ifBlank { newStepTitle.trim() }
                      )
                    dynamicSteps = dynamicSteps + added
                    if (instructions.isBlank()) {
                      instructions = "${added.stepNumber}. ${added.title}: ${added.instructions}"
                    } else {
                      instructions = "$instructions\n${added.stepNumber}. ${added.title}: ${added.instructions}"
                    }
                    newStepTitle = ""
                    newStepDesc = ""
                  }
                },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("task_modal_add_step_btn")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Step")
              }
            }
          }

          OutlinedTextField(
            value = completionDurationStr,
            onValueChange = { completionDurationStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("Duration (Minutes)") },
            placeholder = { Text("e.g. 5") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_duration_input")
          )

          // SECTION D: PROOF REQUIREMENTS
          Text(
            text = "4. Proof Requirements",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )

          // 9. Required Proof Description
          OutlinedTextField(
            value = requiredProof,
            onValueChange = { requiredProof = it },
            label = { Text("Required Proof") },
            placeholder = {
              Text("Required text and screenshot proof…")
            },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("task_modal_required_proof_input")
          )

          // Sample Proof Screenshot Preview / Reference Images
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = refImageUrlInput,
              onValueChange = { refImageUrlInput = it },
              label = { Text("Sample Image URL (Optional)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedButton(
              onClick = {
                if (refImageUrlInput.isNotBlank()) {
                  referenceImages = referenceImages + refImageUrlInput.trim()
                  refImageUrlInput = ""
                } else {
                  refImagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                }
              },
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(if (refImageUrlInput.isNotBlank()) "Add URL" else "Pick Sample")
            }
          }
          if (referenceImages.isNotEmpty()) {
            Text(
              text = "${referenceImages.size} sample image(s) attached",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary
            )
          }

          // SECTION E: QUOTA & AVAILABILITY
          Text(
            text = "5. Quota & Availability",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = targetQuotaStr,
              onValueChange = { targetQuotaStr = it.filter { ch -> ch.isDigit() } },
              label = { Text("Quota (0 = Unlimited)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("task_modal_quota_input")
            )
            OutlinedTextField(
              value = eligibilityRules,
              onValueChange = { eligibilityRules = it },
              label = { Text("Eligibility") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("task_modal_eligibility_input")
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedTextField(
              value = startDate,
              onValueChange = { startDate = it },
              label = { Text("Start Date") },
              placeholder = { Text("YYYY-MM-DD") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("task_modal_start_date_input")
            )
            OutlinedTextField(
              value = endDate,
              onValueChange = { endDate = it },
              label = { Text("End Date") },
              placeholder = { Text("YYYY-MM-DD") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("task_modal_end_date_input")
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Status:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            FilterChip(
              selected = isTaskActive,
              onClick = { isTaskActive = true },
              label = { Text("Active") }
            )
            FilterChip(
              selected = !isTaskActive,
              onClick = { isTaskActive = false },
              label = { Text("Paused") }
            )
          }

          Text(
            text = "Assign To",
            style = MaterialTheme.typography.labelLarge
          )
          val selectableAssignees = remember(registeredUsers) {
            listOf(allUsersOption) + registeredUsers
          }
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            selectableAssignees.forEach { user ->
              val uid = user.userId.ifBlank { user.id }
              val isSelected = (selectedAssignee.userId.ifBlank { selectedAssignee.id }) == uid
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                  } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                  },
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { selectedAssignee = user }
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = user.displayName,
                      style = MaterialTheme.typography.labelLarge
                    )
                    if (uid != "all_users") {
                      Text(
                        text = formatVisibleUserEmail(user.email, user.role),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Default.Check,
                      contentDescription = "Selected",
                      tint = MaterialTheme.colorScheme.primary
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val resolvedInstructions = instructions.trim().ifBlank { description.trim() }
          val payload =
            UnifiedTaskFormPayload(
              title = title.trim(),
              description = description.trim(),
              category = category,
              rewardCoinsStr = rewardCoinsStr.trim(),
              assignee = selectedAssignee,
              instructions = resolvedInstructions,
              taskLink = normalizedTaskLink,
              appName = appName.trim(),
              appIconUrl = appIconUrl.trim(),
              requiredProof = requiredProof.trim(),
              installationInstructions = installationInstructions.trim(),
              steps = dynamicSteps,
              referenceImages = referenceImages,
              completionDurationMinutes = (completionDurationStr.toIntOrNull() ?: 5).coerceAtLeast(1),
              targetSubmissions = (targetQuotaStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
              startDate = startDate.trim(),
              endDate = endDate.trim(),
              eligibilityRules = eligibilityRules.trim().ifBlank { "All Approved Users" },
              campaignId = selectedCampaignId,
              isActive = isTaskActive
            )
          if (onSaveFull != null) {
            onSaveFull(payload)
          } else {
            onSave(
              payload.title,
              payload.description,
              payload.category,
              payload.rewardCoinsStr,
              payload.assignee,
              payload.instructions,
              payload.taskLink,
              payload.appName,
              payload.appIconUrl,
              payload.requiredProof
            )
          }
        },
        enabled = canSave,
        modifier = Modifier.testTag("task_modal_save_button")
      ) {
        Text(if (existingTask == null) "Create Task" else "Save Changes")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}

@Composable
private fun UnauthorizedAdminGate(currentUserEmail: String) {
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Icon(
          imageVector = Icons.Default.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Admin Access Restricted",
          style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text =
            "Signed in as ${formatVisibleUserEmail(currentUserEmail)}.\n\n" +
              "TaskFlow's zero-trust Firestore rules restrict task creation, submission approval, and user management to verified administrator accounts registered in /admins/{adminId}.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

@Composable
fun AdminCampaignsTabContent(
  campaignsState: UiState<List<CampaignItem>>,
  onCreateCampaign: ((String, String, String, Long, Long, String, Long) -> Unit)?,
  onCreateCampaignFull: ((String, String, String, Long, Long, String, Long, String, String, String, String, String) -> Unit)? = null,
  onUpdateCampaignStatus: ((String, String) -> Unit)?,
  onUpdateCampaignDetails: ((String, String, String, String, Long, Long, String, Long, String, String, String, String, String) -> Unit)? = null
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var editingCampaign by remember { mutableStateOf<CampaignItem?>(null) }
  val campaigns = (campaignsState as? UiState.Success)?.data ?: emptyList()

  if (showCreateDialog || editingCampaign != null) {
    CampaignEditorDialog(
      existingCampaign = editingCampaign,
      onDismiss = {
        showCreateDialog = false
        editingCampaign = null
      },
      onSave = { title, client, desc, budget, target, cat, reward, startDate, endDate, eligibility, iconUrl, taskLink ->
        val targetCamp = editingCampaign
        if (targetCamp == null) {
          if (onCreateCampaignFull != null) {
            onCreateCampaignFull(title, client, desc, budget, target, cat, reward, startDate, endDate, eligibility, iconUrl, taskLink)
          } else {
            onCreateCampaign?.invoke(title, client, desc, budget, target, cat, reward)
          }
        } else {
          onUpdateCampaignDetails?.invoke(
            targetCamp.id,
            title,
            client,
            desc,
            budget,
            target,
            cat,
            reward,
            startDate,
            endDate,
            eligibility,
            iconUrl,
            taskLink
          )
        }
        showCreateDialog = false
        editingCampaign = null
      }
    )
  }

  val totalCampaignsCount = campaigns.size
  val activeCampaignsCount =
    campaigns.count { it.status.equals("ACTIVE", ignoreCase = true) && !it.isQuotaExhausted }
  val pausedCampaignsCount =
    campaigns.count { it.status.equals("PAUSED", ignoreCase = true) }
  val completedCampaignsCount =
    campaigns.count {
      it.status.equals("COMPLETED", ignoreCase = true) ||
        it.status.equals("CLOSED", ignoreCase = true) ||
        it.isQuotaExhausted
    }
  val totalBudgetCents = campaigns.sumOf { it.budgetCents }
  val usedBudgetCents = campaigns.sumOf { it.spentCents }
  val remainingBudgetCents = (totalBudgetCents - usedBudgetCents).coerceAtLeast(0L)
  val totalParticipation = campaigns.sumOf { it.completedSubmissions }
  val totalTargetQuota = campaigns.sumOf { it.targetSubmissions }
  val conversionRatePct =
    if (totalTargetQuota > 0L) ((totalParticipation * 100L) / totalTargetQuota).coerceIn(0L, 100L)
    else 0L

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("admin_campaigns_list"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(bottom = 32.dp)
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AdminSoftGreyBg),
        border = BorderStroke(1.dp, AdminBorderColor)
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Campaigns",
                style = MaterialTheme.typography.titleMedium,
                color = AdminTextDark,
                fontWeight = FontWeight.SemiBold
              )
              Text(
                text = "$activeCampaignsCount Active • $totalCampaignsCount Total",
                style = MaterialTheme.typography.bodySmall,
                color = AdminTextSecondary
              )
            }
            Button(
              onClick = {
                editingCampaign = null
                showCreateDialog = true
              },
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = AdminBluePrimary),
              modifier = Modifier.testTag("admin_new_campaign_button")
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Launch")
            }
          }

          HorizontalDivider(color = AdminBorderColor)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = AdminWhiteBg,
              border = BorderStroke(1.dp, AdminBorderColor),
              modifier = Modifier.weight(1f)
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Budget (Total / Used)", style = MaterialTheme.typography.labelSmall, color = AdminTextMuted)
                Text(
                  text = "${formatRewardInr(totalBudgetCents)} / ${formatRewardInr(usedBudgetCents)}",
                  style = MaterialTheme.typography.bodyMedium,
                  color = AdminTextDark,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = "Remaining: ${formatRewardInr(remainingBudgetCents)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = AdminGreenSuccess
                )
              }
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = AdminWhiteBg,
              border = BorderStroke(1.dp, AdminBorderColor),
              modifier = Modifier.weight(1f)
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Submissions", style = MaterialTheme.typography.labelSmall, color = AdminTextMuted)
                Text(
                  text = "$totalParticipation / $totalTargetQuota",
                  style = MaterialTheme.typography.bodyMedium,
                  color = AdminTextDark,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text = "Completion: $conversionRatePct%",
                  style = MaterialTheme.typography.labelSmall,
                  color = AdminBluePrimary
                )
              }
            }
          }
        }
      }
    }

    if (campaigns.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.Default.Campaign,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No Active Campaigns",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Tap 'Launch' to create a campaign.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    } else {
      items(campaigns, key = { it.id }) { campaign ->
        CampaignCardItem(
          campaign = campaign,
          onEdit = { editingCampaign = campaign },
          onUpdateStatus = { newStatus ->
            onUpdateCampaignStatus?.invoke(campaign.id, newStatus)
          }
        )
      }
    }
  }
}

@Composable
fun CampaignCardItem(
  campaign: CampaignItem,
  onEdit: () -> Unit = {},
  onUpdateStatus: (String) -> Unit
) {
  val progress = if (campaign.targetSubmissions > 0L) {
    (campaign.completedSubmissions.toFloat() / campaign.targetSubmissions.toFloat()).coerceIn(0f, 1f)
  } else 0f

  Card(
    modifier = Modifier.fillMaxWidth().testTag("campaign_card_${campaign.id}"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = campaign.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Business,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.primary
            )
            Text(
              text = campaign.clientName,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary
            )
            Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            Text(
              text = campaign.category,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = when (campaign.status.uppercase(Locale.US)) {
            "ACTIVE" -> MaterialTheme.colorScheme.primaryContainer
            "PAUSED" -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
          }
        ) {
          Text(
            text = if (campaign.isQuotaExhausted) "QUOTA CLOSED" else campaign.status.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = when (campaign.status.uppercase(Locale.US)) {
              "ACTIVE" -> MaterialTheme.colorScheme.onPrimaryContainer
              "PAUSED" -> MaterialTheme.colorScheme.onTertiaryContainer
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          )
        }
      }

      if (campaign.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = campaign.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (campaign.startDate.isNotBlank() || campaign.endDate.isNotBlank() || campaign.eligibilityRules.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Dates: ${campaign.startDate.ifBlank { "Now" }} → ${campaign.endDate.ifBlank { "Open" }} • Eligible: ${campaign.eligibilityRules}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column {
          Text("Budget", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(formatRewardInr(campaign.budgetCents), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Column {
          Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text(formatRewardInr(campaign.spentCents), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Column {
          Text("Reward/Task", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          val rewardCoins = com.example.data.model.centsToCoins(campaign.rewardPerTaskCents)
          Text("${com.example.data.model.formatCoins(rewardCoins)} (${formatRewardInr(campaign.rewardPerTaskCents)})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Column {
          Text("Quota (Rem: ${campaign.remainingQuota})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Text("${campaign.completedSubmissions}/${campaign.targetSubmissions}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
      )

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_campaign_${campaign.id}")) {
          Icon(Icons.Default.Edit, contentDescription = "Edit Campaign", tint = MaterialTheme.colorScheme.primary)
        }
        if (campaign.status.equals("ACTIVE", ignoreCase = true)) {
          OutlinedButton(
            onClick = { onUpdateStatus("PAUSED") },
            shape = RoundedCornerShape(8.dp)
          ) {
            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pause")
          }
        } else if (campaign.status.equals("PAUSED", ignoreCase = true)) {
          Button(
            onClick = { onUpdateStatus("ACTIVE") },
            shape = RoundedCornerShape(8.dp)
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Resume")
          }
        }
        if (!campaign.status.equals("COMPLETED", ignoreCase = true)) {
          Spacer(modifier = Modifier.width(8.dp))
          OutlinedButton(
            onClick = { onUpdateStatus("COMPLETED") },
            shape = RoundedCornerShape(8.dp)
          ) {
            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Close")
          }
        }
      }
    }
  }
}

@Composable
fun CampaignEditorDialog(
  existingCampaign: CampaignItem? = null,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    client: String,
    desc: String,
    budgetCents: Long,
    target: Long,
    category: String,
    rewardCents: Long,
    startDate: String,
    endDate: String,
    eligibilityRules: String,
    appIconUrl: String,
    taskLink: String
  ) -> Unit
) {
  val context = LocalContext.current
  var title by remember { mutableStateOf(existingCampaign?.title ?: "") }
  var clientName by remember { mutableStateOf(existingCampaign?.clientName ?: "") }
  var description by remember { mutableStateOf(existingCampaign?.description ?: "") }
  var budgetStr by remember {
    mutableStateOf(
      (existingCampaign?.let { com.example.data.model.centsToCoins(it.budgetCents.coerceAtLeast(1L)) } ?: 62500L).toString()
    )
  }
  var targetStr by remember { mutableStateOf((existingCampaign?.targetSubmissions ?: 100L).toString()) }
  var rewardStr by remember {
    mutableStateOf(
      (existingCampaign?.let { com.example.data.model.centsToCoins(it.rewardPerTaskCents.coerceAtLeast(1L)) } ?: 500L).toString()
    )
  }
  var category by remember { mutableStateOf(existingCampaign?.category ?: "App Install") }
  var startDate by remember { mutableStateOf(existingCampaign?.startDate ?: "") }
  var endDate by remember { mutableStateOf(existingCampaign?.endDate ?: "") }
  var eligibilityRules by remember { mutableStateOf(existingCampaign?.eligibilityRules ?: "All Approved Users") }
  var appIconUrl by remember { mutableStateOf(existingCampaign?.appIconUrl ?: "") }
  var taskLink by remember { mutableStateOf(existingCampaign?.taskLink ?: "") }

  val campaignIconGalleryLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
      if (uri != null) {
        val dataUri =
          encodeGalleryImageAsDataUri(context, uri, maxDimensionPx = 192, initialQuality = 78)
        appIconUrl = dataUri ?: uri.toString()
      }
    }

  val normalizedCampaignLink = normalizeTaskUrl(taskLink)
  val isCampaignLinkValid = normalizedCampaignLink.isBlank() || isValidTaskUrl(normalizedCampaignLink)
  val isCampaignIconValid = appIconUrl.isBlank() || isValidImageUrlOrDataUri(appIconUrl)
  val parsedBudgetCoins = (budgetStr.trim().toLongOrNull() ?: 0L).coerceAtLeast(2L)
  val parsedRewardCoins = (rewardStr.trim().toLongOrNull() ?: 0L).coerceAtLeast(2L)
  val isCampaignRewardValid = (rewardStr.trim().toLongOrNull() ?: 0L) >= 2L

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existingCampaign == null) "Launch Partner Campaign" else "Edit Campaign", fontWeight = FontWeight.SemiBold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Campaign Title") },
          placeholder = { Text("e.g. Swiggy App Install Q4") },
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = clientName,
          onValueChange = { clientName = it },
          label = { Text("Client / Partner Name") },
          placeholder = { Text("e.g. Swiggy India") },
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description & Goal") },
          placeholder = { Text("Target 100 new verified installs") },
          modifier = Modifier.fillMaxWidth(),
          minLines = 2
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          TaskCategories.ALL.forEach { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(cat) }
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = budgetStr,
            onValueChange = { budgetStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("Total Budget (Coins)") },
            supportingText = {
              val budgetInrPaise = com.example.data.model.coinsToCents(parsedBudgetCoins)
              Text("≈ ${formatRewardInr(budgetInrPaise)}")
            },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = rewardStr,
            onValueChange = { rewardStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("Per Task (Coins)") },
            isError = !isCampaignRewardValid,
            supportingText = {
              val rewardInrPaise = com.example.data.model.coinsToCents(parsedRewardCoins)
              Text(
                text = if (!isCampaignRewardValid) "Min 2 TF Coins" else "≈ ${formatRewardInr(rewardInrPaise)} (125 TF = ₹1)",
                color = if (!isCampaignRewardValid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
              )
            },
            modifier = Modifier.weight(1f)
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = targetStr,
            onValueChange = { targetStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("Campaign Quota") },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = eligibilityRules,
            onValueChange = { eligibilityRules = it },
            label = { Text("Eligible Users") },
            modifier = Modifier.weight(1f)
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = startDate,
            onValueChange = { startDate = it },
            label = { Text("Start Date") },
            placeholder = { Text("2025-01-01") },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = endDate,
            onValueChange = { endDate = it },
            label = { Text("End Date") },
            placeholder = { Text("2025-12-31") },
            modifier = Modifier.weight(1f)
          )
        }
        OutlinedTextField(
          value = taskLink,
          onValueChange = { taskLink = it },
          label = { Text("Campaign / App HTTPS Link (Optional)") },
          placeholder = { Text("https://play.google.com/store/apps/details?id=...") },
          isError = !isCampaignLinkValid,
          supportingText = {
            if (!isCampaignLinkValid) {
              Text(
                text = "Must be a valid HTTPS URL (e.g., https://play.google.com/...).",
                color = MaterialTheme.colorScheme.error
              )
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = if (appIconUrl.startsWith("data:image/")) "Uploaded from Gallery" else appIconUrl,
            onValueChange = { if (!it.startsWith("Uploaded")) appIconUrl = it },
            label = { Text("App Icon URL or Gallery (Optional)") },
            placeholder = { Text("https://.../icon.png") },
            isError = !isCampaignIconValid,
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          OutlinedButton(
            onClick = {
              campaignIconGalleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            shape = RoundedCornerShape(8.dp)
          ) {
            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Pick")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val budgetCoins = (budgetStr.trim().toLongOrNull() ?: 62500L).coerceAtLeast(2L)
          val target = (targetStr.trim().toLongOrNull() ?: 100L).coerceAtLeast(1L)
          val rewardCoins = (rewardStr.trim().toLongOrNull() ?: 500L).coerceAtLeast(2L)
          val budgetCents = com.example.data.model.coinsToCents(budgetCoins).coerceAtLeast(1L)
          val rewardCents = com.example.data.model.coinsToCents(rewardCoins).coerceAtLeast(1L)
          onSave(
            title.trim(),
            clientName.trim(),
            description.trim(),
            budgetCents,
            target,
            category,
            rewardCents,
            startDate.trim(),
            endDate.trim(),
            eligibilityRules.trim().ifBlank { "All Approved Users" },
            appIconUrl.trim(),
            normalizedCampaignLink
          )
        },
        enabled =
          title.isNotBlank() &&
            clientName.isNotBlank() &&
            isCampaignLinkValid &&
            isCampaignIconValid &&
            isCampaignRewardValid
      ) {
        Text(if (existingCampaign == null) "Launch Campaign" else "Save Changes")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}

@Composable
fun AdminAppsTabContent(
  appsState: UiState<List<AppItem>>,
  onCreateApp: (String, String) -> Unit,
  onUpdateApp: (String, String, String, Boolean) -> Unit
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var editingApp by remember { mutableStateOf<AppItem?>(null) }
  val apps = (appsState as? UiState.Success)?.data ?: emptyList()

  if (showCreateDialog || editingApp != null) {
    AppEditorDialog(
      existingApp = editingApp,
      onDismiss = {
        showCreateDialog = false
        editingApp = null
      },
      onSave = { name, logoUrl ->
        val target = editingApp
        if (target == null) {
          onCreateApp(name, logoUrl)
        } else {
          onUpdateApp(target.id, name, logoUrl, target.isArchived)
        }
        showCreateDialog = false
        editingApp = null
      }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("admin_apps_list"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(bottom = 32.dp)
  ) {
    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "App Management",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = "Create and organize apps for task publishing.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Button(
            onClick = {
              editingApp = null
              showCreateDialog = true
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("admin_new_app_button")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New App")
          }
        }
      }
    }

    if (apps.isEmpty()) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(
              imageVector = Icons.Default.Task,
              contentDescription = null,
              modifier = Modifier.size(48.dp),
              tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "No Apps Created Yet",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Tap 'New App' above to create your first app and publish tasks under it.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
          }
        }
      }
    } else {
      items(apps, key = { it.id }) { app ->
        AppCardItem(
          app = app,
          onEdit = {
            editingApp = app
            showCreateDialog = true
          },
          onToggleArchive = {
            onUpdateApp(app.id, app.name, app.logoUrl, !app.isArchived)
          }
        )
      }
    }
  }
}

@Composable
fun AppCardItem(
  app: AppItem,
  onEdit: () -> Unit,
  onToggleArchive: () -> Unit
) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("app_card_${app.id}"),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      AppIconThumbnail(
        appIconUrl = app.logoUrl,
        appName = app.name,
        category = "App Install",
        size = 52.dp
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = app.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = if (app.isArchived) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
        ) {
          Text(
            text = if (app.isArchived) "Archived" else "Active",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            color = if (app.isArchived) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
          )
        }
      }

      IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_app_${app.id}")) {
        Icon(Icons.Default.Edit, contentDescription = "Edit App", tint = MaterialTheme.colorScheme.primary)
      }

      OutlinedButton(
        onClick = onToggleArchive,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
      ) {
        Text(if (app.isArchived) "Restore" else "Archive", style = MaterialTheme.typography.labelSmall)
      }
    }
  }
}

@Composable
fun AppEditorDialog(
  existingApp: AppItem?,
  onDismiss: () -> Unit,
  onSave: (name: String, logoUrl: String) -> Unit
) {
  val context = LocalContext.current
  var name by remember { mutableStateOf(existingApp?.name ?: "") }
  var logoUrl by remember { mutableStateOf(existingApp?.logoUrl ?: "") }

  val logoPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
      if (uri != null) {
        val dataUri =
          encodeGalleryImageAsDataUri(context, uri, maxDimensionPx = 256, initialQuality = 75)
        logoUrl = dataUri ?: uri.toString()
      }
    }

  val isValidLogo = isValidImageUrlOrDataUri(logoUrl)
  val canSave = name.isNotBlank() && isValidLogo

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existingApp == null) "Create New App" else "Edit App", fontWeight = FontWeight.SemiBold) },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("App Name") },
          placeholder = { Text("e.g., TaskFlow Companion") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("app_modal_name_input")
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          AppIconThumbnail(
            appIconUrl = logoUrl,
            appName = name,
            category = "App Install",
            size = 48.dp
          )
          Column(modifier = Modifier.weight(1f)) {
            OutlinedTextField(
              value = if (logoUrl.startsWith("data:image/")) "(Gallery Logo Attached)" else logoUrl,
              onValueChange = { if (!it.startsWith("(Gallery")) logoUrl = it },
              label = { Text("App Logo URL (HTTPS)") },
              singleLine = true,
              isError = !isValidLogo,
              modifier = Modifier.fillMaxWidth().testTag("app_modal_logo_input")
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
              onClick = {
                logoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Upload Logo", style = MaterialTheme.typography.labelSmall)
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name.trim(), logoUrl.trim()) },
        enabled = canSave,
        modifier = Modifier.testTag("app_modal_save_button")
      ) {
        Text(if (existingApp == null) "Create App" else "Save Changes")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}
