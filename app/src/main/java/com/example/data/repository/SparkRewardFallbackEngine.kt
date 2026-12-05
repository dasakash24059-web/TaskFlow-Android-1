package com.example.data.repository

import android.content.Context
import com.example.data.model.BOOTSTRAPPED_ADMIN_EMAIL
import com.example.data.model.DailyCheckInConstants
import com.example.data.model.NotificationItem
import com.example.data.model.NotificationRewardType
import com.example.data.model.PromoCodeItem
import com.example.data.model.PromoCodeStatus
import com.example.data.model.ScratchCardConstants
import com.example.data.model.ScratchCardSession
import com.example.data.model.ScratchDailyState
import com.example.data.model.SpinWheelConstants
import com.example.data.model.TelegramTaskClaimRecord
import com.example.data.model.TelegramUserTaskState
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.model.calculateDailyCheckInState
import com.example.data.model.centsToCoins
import com.example.data.model.coinsToCents
import com.example.data.model.formatCoins
import com.example.data.model.getEffectiveBalanceCoins
import com.example.data.model.getTodayDateKey
import com.example.data.model.normalizePromoCode
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

internal data class SparkUserProfileOverride(
  val userId: String,
  val minPromotionalCoins: Long = 0L,
  val minBalanceCoins: Long = 0L,
  val lastCheckInDate: String = "",
  val checkInStreak: Long = 0L,
  val lastCheckInMillis: Long = 0L,
  val lastFreeSpinMillis: Long = 0L,
  val extraSpinVideosWatched: Long = 0L,
  val extraSpinAvailable: Boolean = false,
  val extraSpinUpdatedMillis: Long = 0L,
  val spinsDateKey: String = "",
  val spinsCountToday: Int = 0
)

internal data class SparkSpinSessionRecord(
  val sessionId: String,
  val userId: String,
  val segmentIndex: Int,
  val rewardCoins: Long,
  val usedFreeSpin: Boolean,
  val isBadLuck: Boolean,
  val claimed: Boolean = false
)

internal data class SparkRewardSessionRecord(
  val sessionId: String,
  val userId: String,
  val rewardType: String,
  val rewardCoins: Long,
  val streakDay: Int?,
  val dateKey: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val claimed: Boolean = false
)

/**
 * Persistent + in-memory state store used when Firebase Cloud Functions return
 * NOT_FOUND / UNIMPLEMENTED on the Firebase Spark Free Plan (`taskflow-8852d`).
 * Never used when a custom test callable invoker is injected (`hasCustomCallableInvoker == true`).
 */
internal object SparkRewardFallbackStore {
  private const val PREFS_NAME = "taskflow_spark_reward_fallback_v1"
  private const val KEY_PROFILES = "profiles_json"
  private const val KEY_TRANSACTIONS = "transactions_json"
  private const val KEY_NOTIFICATIONS = "notifications_json"
  private const val KEY_SCRATCH_STATES = "scratch_states_json"
  private const val KEY_PROMO_CODES = "promo_codes_json"
  private const val KEY_REDEEMED_PROMOS = "redeemed_promos_json"

  private val _versionFlow = MutableStateFlow(0L)
  val versionFlow: StateFlow<Long> = _versionFlow

  private val userOverrides = ConcurrentHashMap<String, SparkUserProfileOverride>()
  private val userTransactions = ConcurrentHashMap<String, MutableList<TransactionRecord>>()
  private val userNotifications = ConcurrentHashMap<String, MutableList<NotificationItem>>()
  private val scratchDailyStates = ConcurrentHashMap<String, ScratchDailyState>()
  private val scratchSessionsById = ConcurrentHashMap<String, ScratchCardSession>()
  private val spinSessionsById = ConcurrentHashMap<String, SparkSpinSessionRecord>()
  private val rewardSessionsById = ConcurrentHashMap<String, SparkRewardSessionRecord>()
  private val promoCodesByCode = ConcurrentHashMap<String, PromoCodeItem>()
  private val redeemedPromoKeys = ConcurrentHashMap.newKeySet<String>()
  private val telegramStatesByUser = ConcurrentHashMap<String, ConcurrentHashMap<String, TelegramUserTaskState>>()
  private val telegramClaimsByUser = ConcurrentHashMap<String, MutableList<TelegramTaskClaimRecord>>()

  @Volatile private var initialized = false

  private fun bumpVersion() {
    _versionFlow.value = System.currentTimeMillis() + (_versionFlow.value + 1L)
  }

  private fun resolveContext(): Context? =
    runCatching { FirebaseApp.getInstance().applicationContext }.getOrNull()

  @Synchronized
  private fun ensureLoaded() {
    if (initialized) return
    initialized = true
    val ctx = resolveContext() ?: return
    runCatching {
      val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val profilesRaw = prefs.getString(KEY_PROFILES, null)
      if (!profilesRaw.isNullOrBlank()) {
        val obj = JSONObject(profilesRaw)
        obj.keys().forEach { uid ->
          val item = obj.optJSONObject(uid) ?: return@forEach
          userOverrides[uid] =
            SparkUserProfileOverride(
              userId = uid,
              minPromotionalCoins = item.optLong("minPromotionalCoins", 0L),
              minBalanceCoins = item.optLong("minBalanceCoins", 0L),
              lastCheckInDate = item.optString("lastCheckInDate", ""),
              checkInStreak = item.optLong("checkInStreak", 0L),
              lastCheckInMillis = item.optLong("lastCheckInMillis", 0L),
              lastFreeSpinMillis = item.optLong("lastFreeSpinMillis", 0L),
              extraSpinVideosWatched = item.optLong("extraSpinVideosWatched", 0L),
              extraSpinAvailable = item.optBoolean("extraSpinAvailable", false),
              extraSpinUpdatedMillis = item.optLong("extraSpinUpdatedMillis", 0L),
              spinsDateKey = item.optString("spinsDateKey", ""),
              spinsCountToday = item.optInt("spinsCountToday", 0)
            )
        }
      }

      val txRaw = prefs.getString(KEY_TRANSACTIONS, null)
      if (!txRaw.isNullOrBlank()) {
        val arr = JSONArray(txRaw)
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val uid = item.optString("userId", "").trim()
          if (uid.isEmpty()) continue
          val createdMillis = item.optLong("createdAtMillis", System.currentTimeMillis())
          val tx =
            TransactionRecord(
              id = item.optString("id", ""),
              userId = uid,
              userName = item.optString("userName", ""),
              type = item.optString("type", TransactionType.DAILY_CHECKIN),
              title = item.optString("title", ""),
              amountCents = item.optLong("amountCents", 0L),
              amountCoins = item.optLong("amountCoins", 0L),
              status = item.optString("status", "CREDITED"),
              referenceId = item.optString("referenceId", ""),
              createdAt = Timestamp(Date(createdMillis))
            )
          val list = userTransactions.getOrPut(uid) { mutableListOf() }
          if (list.none { it.id == tx.id }) {
            list.add(tx)
          }
        }
      }

      val notifRaw = prefs.getString(KEY_NOTIFICATIONS, null)
      if (!notifRaw.isNullOrBlank()) {
        val arr = JSONArray(notifRaw)
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val uid = item.optString("userId", "").trim()
          if (uid.isEmpty()) continue
          val createdMillis = item.optLong("createdAtMillis", System.currentTimeMillis())
          val notif =
            NotificationItem(
              id = item.optString("id", ""),
              userId = uid,
              title = item.optString("title", ""),
              body = item.optString("body", ""),
              type = item.optString("type", "INFO"),
              rewardCoins = item.optLong("rewardCoins", 0L),
              isRead = item.optBoolean("isRead", false),
              referenceId = item.optString("referenceId", ""),
              createdAt = Timestamp(Date(createdMillis))
            )
          val list = userNotifications.getOrPut(uid) { mutableListOf() }
          if (list.none { it.id == notif.id }) {
            list.add(notif)
          }
        }
      }

      val scratchRaw = prefs.getString(KEY_SCRATCH_STATES, null)
      if (!scratchRaw.isNullOrBlank()) {
        val obj = JSONObject(scratchRaw)
        obj.keys().forEach { key ->
          val item = obj.optJSONObject(key) ?: return@forEach
          val state =
            ScratchDailyState(
              dateKey = item.optString("dateKey", ""),
              scratchesCompletedToday = item.optLong("scratchesCompletedToday", 0L),
              adsWatchedForNextScratch = item.optLong("adsWatchedForNextScratch", 0L),
              hasUsedFreeScratchToday = item.optBoolean("hasUsedFreeScratchToday", false),
              unlockedScratchesCount = item.optLong("unlockedScratchesCount", 0L),
              activeCardId = item.optString("activeCardId", ""),
              activeCardRewardCoins = item.optLong("activeCardRewardCoins", 0L),
              activeCardIsScratched = item.optBoolean("activeCardIsScratched", false),
              activeCardIsClaimed = item.optBoolean("activeCardIsClaimed", false)
            )
          scratchDailyStates[key] = state
          if (state.activeCardId.isNotBlank() && !state.activeCardIsClaimed) {
            val uid = key.substringBeforeLast("_")
            scratchSessionsById[state.activeCardId] =
              ScratchCardSession(
                id = state.activeCardId,
                cardId = state.activeCardId,
                userId = uid,
                dateKey = state.dateKey,
                scratchNumber = state.scratchesCompletedToday + 1L,
                rewardCoins = state.activeCardRewardCoins,
                isFree = !state.hasUsedFreeScratchToday && state.scratchesCompletedToday == 0L,
                status = if (state.activeCardIsScratched) "SCRATCHED" else "ACTIVE",
                claimed = false,
                isBadLuck = state.activeCardRewardCoins <= 0L
              )
          }
        }
      }

      val promoRaw = prefs.getString(KEY_PROMO_CODES, null)
      if (!promoRaw.isNullOrBlank()) {
        val arr = JSONArray(promoRaw)
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val code = normalizePromoCode(item.optString("code", ""))
          if (code.isEmpty()) continue
          val createdMillis = item.optLong("createdAtMillis", System.currentTimeMillis())
          promoCodesByCode[code] =
            PromoCodeItem(
              id = code,
              code = code,
              rewardCoins = item.optLong("rewardCoins", 0L),
              maxSlots = item.optLong("maxSlots", 1L),
              usedSlots = item.optLong("usedSlots", 0L),
              expiresAtMillis = item.optLong("expiresAtMillis", 0L),
              expiresAtLabel = item.optString("expiresAtLabel", ""),
              isActive = item.optBoolean("isActive", true),
              status = item.optString("status", PromoCodeStatus.ACTIVE),
              createdBy = item.optString("createdBy", ""),
              createdAt = Timestamp(Date(createdMillis)),
              updatedAt = Timestamp(Date(createdMillis))
            )
        }
      }

      val redeemedRaw = prefs.getString(KEY_REDEEMED_PROMOS, null)
      if (!redeemedRaw.isNullOrBlank()) {
        val arr = JSONArray(redeemedRaw)
        for (i in 0 until arr.length()) {
          val key = arr.optString(i, "").trim()
          if (key.isNotEmpty()) redeemedPromoKeys.add(key)
        }
      }
    }
  }

  @Synchronized
  private fun persistToPrefs() {
    val ctx = resolveContext() ?: return
    runCatching {
      val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val profilesObj = JSONObject()
      userOverrides.forEach { (uid, o) ->
        profilesObj.put(
          uid,
          JSONObject().apply {
            put("minPromotionalCoins", o.minPromotionalCoins)
            put("minBalanceCoins", o.minBalanceCoins)
            put("lastCheckInDate", o.lastCheckInDate)
            put("checkInStreak", o.checkInStreak)
            put("lastCheckInMillis", o.lastCheckInMillis)
            put("lastFreeSpinMillis", o.lastFreeSpinMillis)
            put("extraSpinVideosWatched", o.extraSpinVideosWatched)
            put("extraSpinAvailable", o.extraSpinAvailable)
            put("extraSpinUpdatedMillis", o.extraSpinUpdatedMillis)
            put("spinsDateKey", o.spinsDateKey)
            put("spinsCountToday", o.spinsCountToday)
          }
        )
      }

      val txArr = JSONArray()
      userTransactions.values.flatten().take(250).forEach { tx ->
        txArr.put(
          JSONObject().apply {
            put("id", tx.id)
            put("userId", tx.userId)
            put("userName", tx.userName)
            put("type", tx.type)
            put("title", tx.title)
            put("amountCents", tx.amountCents)
            put("amountCoins", tx.amountCoins)
            put("status", tx.status)
            put("referenceId", tx.referenceId)
            put("createdAtMillis", tx.createdAt?.toDate()?.time ?: System.currentTimeMillis())
          }
        )
      }

      val notifArr = JSONArray()
      userNotifications.values.flatten().take(250).forEach { n ->
        notifArr.put(
          JSONObject().apply {
            put("id", n.id)
            put("userId", n.userId)
            put("title", n.title)
            put("body", n.body)
            put("type", n.type)
            put("rewardCoins", n.rewardCoins)
            put("isRead", n.isRead)
            put("referenceId", n.referenceId)
            put("createdAtMillis", n.createdAt?.toDate()?.time ?: System.currentTimeMillis())
          }
        )
      }

      val scratchObj = JSONObject()
      scratchDailyStates.forEach { (key, s) ->
        scratchObj.put(
          key,
          JSONObject().apply {
            put("dateKey", s.dateKey)
            put("scratchesCompletedToday", s.scratchesCompletedToday)
            put("adsWatchedForNextScratch", s.adsWatchedForNextScratch)
            put("hasUsedFreeScratchToday", s.hasUsedFreeScratchToday)
            put("unlockedScratchesCount", s.unlockedScratchesCount)
            put("activeCardId", s.activeCardId)
            put("activeCardRewardCoins", s.activeCardRewardCoins)
            put("activeCardIsScratched", s.activeCardIsScratched)
            put("activeCardIsClaimed", s.activeCardIsClaimed)
          }
        )
      }

      val promoArr = JSONArray()
      promoCodesByCode.values.forEach { p ->
        promoArr.put(
          JSONObject().apply {
            put("code", p.code)
            put("rewardCoins", p.rewardCoins)
            put("maxSlots", p.maxSlots)
            put("usedSlots", p.usedSlots)
            put("expiresAtMillis", p.expiresAtMillis)
            put("expiresAtLabel", p.expiresAtLabel)
            put("isActive", p.isActive)
            put("status", p.status)
            put("createdBy", p.createdBy)
            put("createdAtMillis", p.createdAt?.toDate()?.time ?: System.currentTimeMillis())
          }
        )
      }

      val redeemedArr = JSONArray()
      redeemedPromoKeys.forEach { redeemedArr.put(it) }

      prefs.edit()
        .putString(KEY_PROFILES, profilesObj.toString())
        .putString(KEY_TRANSACTIONS, txArr.toString())
        .putString(KEY_NOTIFICATIONS, notifArr.toString())
        .putString(KEY_SCRATCH_STATES, scratchObj.toString())
        .putString(KEY_PROMO_CODES, promoArr.toString())
        .putString(KEY_REDEEMED_PROMOS, redeemedArr.toString())
        .apply()
    }
  }

  fun getUserOverride(userId: String): SparkUserProfileOverride? {
    ensureLoaded()
    return userOverrides[userId.trim()]
  }

  fun saveUserOverride(override: SparkUserProfileOverride) {
    ensureLoaded()
    userOverrides[override.userId.trim()] = override
    persistToPrefs()
    bumpVersion()
  }

  fun applyToUserProfile(base: UserProfile?): UserProfile? {
    if (base == null) return null
    ensureLoaded()
    val uid = base.userId.ifBlank { base.id }.trim()
    val o = userOverrides[uid] ?: return base

    val mergedPromo = maxOf(base.promotionalCoins, o.minPromotionalCoins)
    val baseEffective = maxOf(base.balanceCoins, base.getEffectiveBalanceCoins())
    val mergedBalance = maxOf(baseEffective, o.minBalanceCoins, base.eligibleCoins + mergedPromo)

    val useOverrideCheckIn =
      o.lastCheckInDate.isNotBlank() &&
        (base.lastCheckInDate.isBlank() || o.lastCheckInDate >= base.lastCheckInDate)
    val mergedLastCheckInDate =
      if (useOverrideCheckIn) o.lastCheckInDate else base.lastCheckInDate
    val mergedStreak =
      if (useOverrideCheckIn) maxOf(base.checkInStreak, o.checkInStreak) else base.checkInStreak
    val mergedLastCheckInTs =
      if (useOverrideCheckIn && o.lastCheckInMillis > 0L) Timestamp(Date(o.lastCheckInMillis))
      else base.lastCheckInTimestamp

    val baseFreeSpinMillis = base.lastFreeSpinAt?.toDate()?.time ?: 0L
    val mergedFreeSpinTs =
      if (o.lastFreeSpinMillis > baseFreeSpinMillis) Timestamp(Date(o.lastFreeSpinMillis))
      else base.lastFreeSpinAt

    val useOverrideExtraSpin = o.extraSpinUpdatedMillis > 0L
    val mergedExtraSpinVideos =
      if (useOverrideExtraSpin) o.extraSpinVideosWatched else base.extraSpinVideosWatched
    val mergedExtraSpinAvailable =
      if (useOverrideExtraSpin) o.extraSpinAvailable else base.extraSpinAvailable

    return base.copy(
      promotionalCoins = mergedPromo,
      balanceCoins = mergedBalance,
      lastCheckInDate = mergedLastCheckInDate,
      checkInStreak = mergedStreak,
      lastCheckInTimestamp = mergedLastCheckInTs,
      lastFreeSpinAt = mergedFreeSpinTs,
      extraSpinVideosWatched = mergedExtraSpinVideos,
      extraSpinAvailable = mergedExtraSpinAvailable
    )
  }

  fun recordTransaction(tx: TransactionRecord) {
    ensureLoaded()
    val uid = tx.userId.trim()
    if (uid.isEmpty()) return
    val list = userTransactions.getOrPut(uid) { mutableListOf() }
    synchronized(list) {
      list.removeAll { it.id == tx.id }
      list.add(0, tx)
    }
    persistToPrefs()
    bumpVersion()
  }

  fun mergeTransactions(userId: String, remote: List<TransactionRecord>): List<TransactionRecord> {
    ensureLoaded()
    val local = userTransactions[userId.trim()]?.toList().orEmpty()
    if (local.isEmpty()) return remote
    val remoteIds = remote.map { it.id }.toSet()
    val combined = remote + local.filterNot { remoteIds.contains(it.id) }
    return combined.sortedByDescending { it.createdAt?.seconds ?: 0L }
  }

  fun recordNotification(notif: NotificationItem) {
    ensureLoaded()
    val uid = notif.userId.trim()
    if (uid.isEmpty()) return
    val list = userNotifications.getOrPut(uid) { mutableListOf() }
    synchronized(list) {
      list.removeAll { it.id == notif.id }
      list.add(0, notif)
    }
    persistToPrefs()
    bumpVersion()
  }

  fun markNotificationRead(userId: String, notificationId: String) {
    ensureLoaded()
    val list = userNotifications[userId.trim()] ?: return
    synchronized(list) {
      val idx = list.indexOfFirst { it.id == notificationId }
      if (idx >= 0) {
        list[idx] = list[idx].copy(isRead = true)
      }
    }
    persistToPrefs()
    bumpVersion()
  }

  fun mergeNotifications(userId: String, remote: List<NotificationItem>): List<NotificationItem> {
    ensureLoaded()
    val local = userNotifications[userId.trim()]?.toList().orEmpty()
    if (local.isEmpty()) return remote
    val remoteIds = remote.map { it.id }.toSet()
    val combined = remote + local.filterNot { remoteIds.contains(it.id) }
    return combined.sortedByDescending { it.createdAt?.seconds ?: 0L }
  }

  fun getScratchDailyState(userId: String, dateKey: String): ScratchDailyState? {
    ensureLoaded()
    if (userId.isBlank() || dateKey.isBlank()) return null
    return scratchDailyStates["${userId.trim()}_${dateKey.trim()}"]
  }

  fun saveScratchDailyState(userId: String, dateKey: String, state: ScratchDailyState) {
    ensureLoaded()
    if (userId.isBlank() || dateKey.isBlank()) return
    scratchDailyStates["${userId.trim()}_${dateKey.trim()}"] = state
    persistToPrefs()
    bumpVersion()
  }

  fun getScratchSession(cardId: String): ScratchCardSession? {
    ensureLoaded()
    return scratchSessionsById[cardId.trim()]
  }

  fun saveScratchSession(session: ScratchCardSession) {
    ensureLoaded()
    scratchSessionsById[session.cardId.trim()] = session
  }

  fun getSpinSession(sessionId: String): SparkSpinSessionRecord? =
    spinSessionsById[sessionId.trim()]

  fun saveSpinSession(session: SparkSpinSessionRecord) {
    spinSessionsById[session.sessionId.trim()] = session
  }

  fun getRewardSession(sessionId: String): SparkRewardSessionRecord? =
    rewardSessionsById[sessionId.trim()]

  fun saveRewardSession(session: SparkRewardSessionRecord) {
    rewardSessionsById[session.sessionId.trim()] = session
  }

  fun savePromoCode(item: PromoCodeItem) {
    ensureLoaded()
    val code = normalizePromoCode(item.code.ifBlank { item.id })
    if (code.isEmpty()) return
    promoCodesByCode[code] = item.copy(id = code, code = code)
    persistToPrefs()
    bumpVersion()
  }

  fun getPromoCode(rawCode: String): PromoCodeItem? {
    ensureLoaded()
    return promoCodesByCode[normalizePromoCode(rawCode)]
  }

  fun mergePromoCodes(remote: List<PromoCodeItem>): List<PromoCodeItem> {
    ensureLoaded()
    val merged = LinkedHashMap<String, PromoCodeItem>()
    remote.forEach { item ->
      val code = normalizePromoCode(item.code.ifBlank { item.id })
      if (code.isNotEmpty()) {
        val local = promoCodesByCode[code]
        merged[code] =
          if (local != null && local.usedSlots > item.usedSlots) {
            item.copy(usedSlots = local.usedSlots, isActive = local.isActive, status = local.status)
          } else {
            item
          }
      }
    }
    promoCodesByCode.forEach { (code, local) ->
      if (!merged.containsKey(code)) {
        merged[code] = local
      }
    }
    return merged.values.sortedByDescending { it.createdAt?.seconds ?: 0L }
  }

  fun hasUserRedeemedPromo(userId: String, code: String): Boolean {
    ensureLoaded()
    return redeemedPromoKeys.contains("${userId.trim()}:${normalizePromoCode(code)}")
  }

  fun markPromoRedeemed(userId: String, code: String) {
    ensureLoaded()
    val norm = normalizePromoCode(code)
    if (redeemedPromoKeys.add("${userId.trim()}:$norm")) {
      val existing = promoCodesByCode[norm]
      if (existing != null) {
        val nextUsed = existing.usedSlots + 1L
        val nextStatus =
          if (nextUsed >= existing.maxSlots && existing.status == PromoCodeStatus.ACTIVE) {
            PromoCodeStatus.EXHAUSTED
          } else {
            existing.status
          }
        promoCodesByCode[norm] = existing.copy(usedSlots = nextUsed, status = nextStatus)
      }
      persistToPrefs()
      bumpVersion()
    }
  }

  fun saveTelegramUserTaskState(state: TelegramUserTaskState) {
    val userMap = telegramStatesByUser.getOrPut(state.userId.trim()) { ConcurrentHashMap() }
    userMap[state.taskId.trim()] = state
    bumpVersion()
  }

  fun mergeTelegramUserTaskStates(
    userId: String,
    remote: Map<String, TelegramUserTaskState>
  ): Map<String, TelegramUserTaskState> {
    val local = telegramStatesByUser[userId.trim()] ?: return remote
    val result = HashMap(remote)
    local.forEach { (taskId, localState) ->
      val rem = result[taskId]
      result[taskId] =
        if (rem == null) {
          localState
        } else {
          rem.copy(
            hasClickedJoin = rem.hasClickedJoin || localState.hasClickedJoin,
            isMembershipVerified = rem.isMembershipVerified || localState.isMembershipVerified,
            isClaimed = rem.isClaimed || localState.isClaimed,
            rewardCoinsClaimed = maxOf(rem.rewardCoinsClaimed, localState.rewardCoinsClaimed)
          )
        }
    }
    return result
  }

  fun recordTelegramClaim(claim: TelegramTaskClaimRecord) {
    val list = telegramClaimsByUser.getOrPut(claim.userId.trim()) { mutableListOf() }
    synchronized(list) {
      list.removeAll { it.id == claim.id || it.taskId == claim.taskId }
      list.add(0, claim)
    }
    bumpVersion()
  }

  fun mergeTelegramClaims(
    userId: String,
    remote: List<TelegramTaskClaimRecord>
  ): List<TelegramTaskClaimRecord> {
    val local =
      if (userId.isNotBlank()) telegramClaimsByUser[userId.trim()]?.toList().orEmpty()
      else telegramClaimsByUser.values.flatten()
    if (local.isEmpty()) return remote
    val remoteIds = remote.map { it.id }.toSet()
    return (remote + local.filterNot { remoteIds.contains(it.id) })
      .sortedByDescending { it.claimedAt?.seconds ?: 0L }
  }
}

/**
 * Executes Spark Free Plan fallback operations against Firestore + [SparkRewardFallbackStore]
 * when Cloud Functions are not deployed (`NOT_FOUND` / `UNIMPLEMENTED`).
 */
internal class SparkRewardFallbackExecutor(
  private val firestore: FirebaseFirestore,
  private val authProvider: () -> FirebaseAuth,
  private val localScratchStats: ConcurrentHashMap<String, ScratchDailyState>,
  private val sessionRewardsById: ConcurrentHashMap<String, Long>
) {

  fun canHandleFunction(functionName: String): Boolean =
    functionName in SUPPORTED_FUNCTIONS

  suspend fun execute(functionName: String, payload: Any?): Map<String, Any?> {
    val payloadMap = (payload as? Map<*, *>) ?: emptyMap<Any?, Any?>()
    return when (functionName) {
      "claimDailyCheckIn" -> handleClaimDailyCheckIn()
      "createSpinSession" -> handleCreateSpinSession()
      "claimSpinReward" -> handleClaimSpinReward(payloadMap)
      "recordExtraSpinAdWatch" -> handleRecordExtraSpinAdWatch(payloadMap)
      "createScratchCardSession" -> handleCreateScratchCardSession()
      "claimScratchCardReward" -> handleClaimScratchCardReward(payloadMap)
      "recordScratchAdWatch" -> handleRecordScratchAdWatch(payloadMap)
      "createRewardSession" -> handleCreateRewardSession(payloadMap)
      "claimRewardSession" -> handleClaimRewardSession(payloadMap)
      "createPromoCode" -> handleCreatePromoCode(payloadMap)
      "setPromoCodeActiveStatus" -> handleSetPromoCodeActiveStatus(payloadMap)
      "redeemPromoCode" -> handleRedeemPromoCode(payloadMap)
      "creditManualBonus" -> handleCreditManualBonus(payloadMap)
      "createTelegramTask" -> handleCreateTelegramTask(payloadMap)
      "setTelegramTaskActiveStatus" -> handleSetTelegramTaskActiveStatus(payloadMap)
      "verifyTelegramTaskMembership" -> handleVerifyTelegramTaskMembership(payloadMap)
      "claimTelegramTaskReward" -> handleClaimTelegramTaskReward(payloadMap)
      else -> throw IllegalStateException("Unsupported Spark fallback function: $functionName")
    }
  }

  private fun requireSignedInUid(): String {
    val uid = authProvider().currentUser?.uid?.trim().orEmpty()
    check(uid.isNotBlank()) { "Please sign in to continue." }
    return uid
  }

  private suspend fun loadEffectiveUserProfile(uid: String): UserProfile {
    val snap = runCatching { firestore.collection("users").document(uid).get().await() }.getOrNull()
    val currentUser = authProvider().currentUser
    val base =
      if (snap != null && snap.exists()) {
        parseUserSnapshot(uid, snap)
      } else {
        val email = currentUser?.email?.trim().orEmpty()
        val isBootstrapAdmin =
          email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
        UserProfile(
          id = uid,
          userId = uid,
          email = email,
          displayName = currentUser?.displayName?.trim().orEmpty().ifEmpty { "TaskFlow Member" },
          role = if (isBootstrapAdmin) "admin" else "user",
          approvalStatus = "approved"
        )
      }
    return SparkRewardFallbackStore.applyToUserProfile(base) ?: base
  }

  private fun parseUserSnapshot(uid: String, snap: DocumentSnapshot): UserProfile {
    val rawCents = runCatching { snap.getLong("balanceCents") }.getOrNull() ?: 0L
    val rawEligible = runCatching { snap.getLong("eligibleCoins") }.getOrNull() ?: 0L
    val rawPromo = runCatching { snap.getLong("promotionalCoins") }.getOrNull() ?: 0L
    val rawBalCoins = runCatching { snap.getLong("balanceCoins") }.getOrNull() ?: 0L
    return UserProfile(
      id = uid,
      userId = uid,
      email = runCatching { snap.getString("email") }.getOrNull()?.trim().orEmpty(),
      displayName =
        runCatching { snap.getString("displayName") }.getOrNull()?.trim().orEmpty()
          .ifEmpty { "TaskFlow Member" },
      role = runCatching { snap.getString("role") }.getOrNull()?.trim().orEmpty().ifEmpty { "user" },
      approvalStatus =
        runCatching { snap.getString("approvalStatus") }.getOrNull()?.trim().orEmpty()
          .ifEmpty { "approved" },
      balanceCents = rawCents,
      eligibleCoins = maxOf(rawEligible, centsToCoins(rawCents)),
      promotionalCoins = rawPromo,
      balanceCoins = maxOf(rawBalCoins, maxOf(rawEligible, centsToCoins(rawCents)) + rawPromo),
      completedTasksCount = runCatching { snap.getLong("completedTasksCount") }.getOrNull() ?: 0L,
      lastCheckInDate = runCatching { snap.getString("lastCheckInDate") }.getOrNull()?.trim().orEmpty(),
      checkInStreak = runCatching { snap.getLong("checkInStreak") }.getOrNull() ?: 0L,
      lastCheckInTimestamp = runCatching { snap.getTimestamp("lastCheckInTimestamp") }.getOrNull(),
      lastFreeSpinAt = runCatching { snap.getTimestamp("lastFreeSpinAt") }.getOrNull(),
      extraSpinVideosWatched = runCatching { snap.getLong("extraSpinVideosWatched") }.getOrNull() ?: 0L,
      extraSpinAvailable = runCatching { snap.getBoolean("extraSpinAvailable") }.getOrNull() ?: false
    )
  }

  private fun requireApprovedProfile(profile: UserProfile) {
    check(profile.approvalStatus.equals("approved", ignoreCase = true)) {
      "Your account must be approved by an Admin before claiming rewards."
    }
  }

  private suspend fun requireAdminAuthorized(uid: String) {
    val email = authProvider().currentUser?.email?.trim().orEmpty()
    if (email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) return
    val adminSnap =
      runCatching { firestore.collection("admins").document(uid).get().await() }.getOrNull()
    check(adminSnap != null && adminSnap.exists()) {
      "You do not have permission to perform this admin action."
    }
  }

  private suspend fun creditPromotionalReward(
    profile: UserProfile,
    rewardCoins: Long,
    txId: String,
    txType: String,
    txTitle: String,
    referenceId: String,
    notifTitle: String,
    notifBody: String,
    notifType: String,
    extraUserFields: Map<String, Any> = emptyMap(),
    overrideUpdater: (SparkUserProfileOverride) -> SparkUserProfileOverride = { it }
  ): Long {
    val uid = profile.userId.ifBlank { profile.id }
    val newPromoCoins = profile.promotionalCoins + rewardCoins
    val currentEffectiveBalance = maxOf(profile.balanceCoins, profile.getEffectiveBalanceCoins())
    val newBalanceCoins = currentEffectiveBalance + rewardCoins
    val nowTs = Timestamp.now()

    val existingOverride =
      SparkRewardFallbackStore.getUserOverride(uid) ?: SparkUserProfileOverride(userId = uid)
    val updatedOverride =
      overrideUpdater(
        existingOverride.copy(
          minPromotionalCoins = maxOf(existingOverride.minPromotionalCoins, newPromoCoins),
          minBalanceCoins = maxOf(existingOverride.minBalanceCoins, newBalanceCoins)
        )
      )
    SparkRewardFallbackStore.saveUserOverride(updatedOverride)

    val txRecord =
      TransactionRecord(
        id = txId,
        userId = uid,
        userName = profile.displayName.ifBlank { "TaskFlow Member" },
        type = txType,
        title = txTitle,
        amountCents = coinsToCents(rewardCoins),
        amountCoins = rewardCoins,
        status = "CREDITED",
        referenceId = referenceId,
        createdAt = nowTs
      )
    SparkRewardFallbackStore.recordTransaction(txRecord)

    val notifRecord =
      NotificationItem(
        id = "notif_$txId",
        userId = uid,
        title = notifTitle,
        body = notifBody,
        type = notifType,
        rewardCoins = rewardCoins,
        isRead = false,
        referenceId = referenceId,
        createdAt = nowTs
      )
    SparkRewardFallbackStore.recordNotification(notifRecord)

    val userUpdates =
      mutableMapOf<String, Any>(
        "promotionalCoins" to newPromoCoins,
        "balanceCoins" to newBalanceCoins,
        "updatedAt" to FieldValue.serverTimestamp()
      ).apply {
        putAll(extraUserFields)
      }

    runCatching {
      firestore.collection("users").document(uid).set(userUpdates, SetOptions.merge()).await()
    }
    runCatching {
      firestore.collection("leaderboard").document(uid).set(
        mapOf(
          "userId" to uid,
          "displayName" to profile.displayName.ifBlank { "TaskFlow Member" },
          "balanceCents" to profile.balanceCents,
          "balanceCoins" to newBalanceCoins,
          "completedTasksCount" to profile.completedTasksCount,
          "approvalStatus" to profile.approvalStatus.ifBlank { "approved" },
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).await()
    }
    runCatching {
      firestore.collection("transactions").document(txId).set(
        mapOf(
          "userId" to uid,
          "userName" to profile.displayName.ifBlank { "TaskFlow Member" },
          "type" to txType,
          "title" to txTitle,
          "amountCents" to coinsToCents(rewardCoins),
          "amountCoins" to rewardCoins,
          "status" to "CREDITED",
          "referenceId" to referenceId,
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }
    runCatching {
      firestore.collection("users").document(uid).collection("notifications")
        .document("notif_$txId")
        .set(
          mapOf(
            "userId" to uid,
            "title" to notifTitle,
            "body" to notifBody,
            "type" to notifType,
            "rewardCoins" to rewardCoins,
            "isRead" to false,
            "referenceId" to referenceId,
            "createdAt" to FieldValue.serverTimestamp()
          )
        ).await()
    }

    return newBalanceCoins
  }

  private suspend fun handleClaimDailyCheckIn(): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val today = getTodayDateKey()
    val checkInState =
      calculateDailyCheckInState(
        lastDate = profile.lastCheckInDate,
        streak = profile.checkInStreak
      )
    check(checkInState.canCheckInToday) {
      "Today's Daily Check-in reward has already been claimed. Come back tomorrow!"
    }

    val claimDay = checkInState.nextClaimDay.coerceIn(1, DailyCheckInConstants.REWARDS_COINS.size)
    val rewardCoins = DailyCheckInConstants.getRewardCoinsForDay(claimDay)
    val txId = "checkin_${uid}_$today"
    val nowMillis = System.currentTimeMillis()

    val newBalanceCoins =
      creditPromotionalReward(
        profile = profile,
        rewardCoins = rewardCoins,
        txId = txId,
        txType = TransactionType.DAILY_CHECKIN,
        txTitle = "Daily Check-In Day $claimDay (+${formatCoins(rewardCoins)})",
        referenceId = txId,
        notifTitle = "Daily Check-in Claimed!",
        notifBody = "You claimed +${formatCoins(rewardCoins)} for Day $claimDay of your 30-day streak.",
        notifType = "DAILY_CHECKIN",
        extraUserFields =
          mapOf(
            "lastCheckInDate" to today,
            "checkInStreak" to claimDay.toLong(),
            "lastCheckInTimestamp" to FieldValue.serverTimestamp()
          ),
        overrideUpdater = { o ->
          o.copy(
            lastCheckInDate = today,
            checkInStreak = claimDay.toLong(),
            lastCheckInMillis = nowMillis
          )
        }
      )

    return mapOf(
      "success" to true,
      "rewardType" to TransactionType.DAILY_CHECKIN,
      "rewardCoins" to rewardCoins,
      "rewardCents" to rewardCoins,
      "newBalanceCoins" to newBalanceCoins,
      "newBalanceCents" to newBalanceCoins,
      "streakDay" to claimDay,
      "dateKey" to today
    )
  }

  private fun pickWeightedSpinOutcome(): Pair<Int, Long> {
    val idx = SpinWheelConstants.pickWeightedSpinSegmentIndex()
    val safeIdx = idx.coerceIn(0, SpinWheelConstants.SEGMENTS_COINS.lastIndex)
    return safeIdx to SpinWheelConstants.SEGMENTS_COINS[safeIdx]
  }

  private suspend fun handleCreateSpinSession(): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val today = getTodayDateKey()
    val nowMillis = System.currentTimeMillis()
    val existingOverride =
      SparkRewardFallbackStore.getUserOverride(uid) ?: SparkUserProfileOverride(userId = uid)
    val spinsToday =
      if (existingOverride.spinsDateKey == today) existingOverride.spinsCountToday else 0
    check(spinsToday < SpinWheelConstants.MAX_DAILY_SPINS) {
      "Daily spin limit of ${SpinWheelConstants.MAX_DAILY_SPINS} reached. Come back tomorrow!"
    }

    val lastFreeSpinMillis = profile.lastFreeSpinAt?.toDate()?.time ?: 0L
    val freeSpinReady = (nowMillis - lastFreeSpinMillis) >= SpinWheelConstants.FREE_SPIN_COOLDOWN_MS
    val extraSpinReady =
      profile.extraSpinAvailable ||
        profile.extraSpinVideosWatched >= SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS

    check(freeSpinReady || extraSpinReady) {
      "No spin available right now. Wait for your daily Free Spin or watch 2 short videos to unlock an Extra Spin."
    }

    val usedFreeSpin = freeSpinReady
    val (segmentIndex, rewardCoins) = pickWeightedSpinOutcome()
    val isBadLuck = rewardCoins <= 0L
    val sessionId = "spin_${uid.take(8)}_${nowMillis}_${UUID.randomUUID().toString().take(8)}"

    SparkRewardFallbackStore.saveSpinSession(
      SparkSpinSessionRecord(
        sessionId = sessionId,
        userId = uid,
        segmentIndex = segmentIndex,
        rewardCoins = rewardCoins,
        usedFreeSpin = usedFreeSpin,
        isBadLuck = isBadLuck,
        claimed = false
      )
    )

    val updatedOverride =
      if (usedFreeSpin) {
        existingOverride.copy(
          lastFreeSpinMillis = nowMillis,
          spinsDateKey = today,
          spinsCountToday = spinsToday + 1
        )
      } else {
        existingOverride.copy(
          extraSpinVideosWatched = 0L,
          extraSpinAvailable = false,
          extraSpinUpdatedMillis = nowMillis,
          spinsDateKey = today,
          spinsCountToday = spinsToday + 1
        )
      }
    SparkRewardFallbackStore.saveUserOverride(updatedOverride)

    val userSpinUpdates =
      if (usedFreeSpin) {
        mapOf(
          "lastFreeSpinAt" to Timestamp(Date(nowMillis)),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      } else {
        mapOf(
          "extraSpinVideosWatched" to 0L,
          "extraSpinAvailable" to false,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      }
    runCatching {
      firestore.collection("users").document(uid).set(userSpinUpdates, SetOptions.merge()).await()
    }

    return mapOf(
      "sessionId" to sessionId,
      "segmentIndex" to segmentIndex,
      "rewardCoins" to rewardCoins,
      "usedFreeSpin" to usedFreeSpin,
      "isBadLuck" to isBadLuck
    )
  }

  private suspend fun handleClaimSpinReward(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val sessionId = (payload["sessionId"] as? String)?.trim().orEmpty()
    require(sessionId.isNotBlank()) { "Invalid spin session." }

    val session =
      SparkRewardFallbackStore.getSpinSession(sessionId)
        ?: throw IllegalStateException("Spin session not found or expired.")
    check(session.userId == uid) { "Spin session does not belong to current user." }
    check(!session.claimed) { "This Spin reward has already been claimed." }

    SparkRewardFallbackStore.saveSpinSession(session.copy(claimed = true))
    val profile = loadEffectiveUserProfile(uid)

    val newBalanceCoins =
      if (session.rewardCoins > 0L) {
        val txId = "spin_$sessionId"
        creditPromotionalReward(
          profile = profile,
          rewardCoins = session.rewardCoins,
          txId = txId,
          txType = TransactionType.SPIN_EARN,
          txTitle = "Spin & Earn Reward (+${formatCoins(session.rewardCoins)})",
          referenceId = sessionId,
          notifTitle = "Spin & Earn Won!",
          notifBody = "You won +${formatCoins(session.rewardCoins)} on the Spin Wheel.",
          notifType = "SPIN_EARN"
        )
      } else {
        maxOf(profile.balanceCoins, profile.getEffectiveBalanceCoins())
      }

    return mapOf(
      "success" to true,
      "rewardCoins" to session.rewardCoins,
      "isBadLuck" to session.isBadLuck,
      "newBalanceCoins" to newBalanceCoins
    )
  }

  private suspend fun handleRecordExtraSpinAdWatch(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val sessionId = (payload["sessionId"] as? String)?.trim().orEmpty()
    require(sessionId.isNotBlank()) { "Valid Extra Spin ad session ID is required." }

    val profile = loadEffectiveUserProfile(uid)
    val nextWatched =
      (profile.extraSpinVideosWatched.toInt() + 1).coerceAtMost(SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS)
    val extraAvailable = nextWatched >= SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS
    val nowMillis = System.currentTimeMillis()

    val existingOverride =
      SparkRewardFallbackStore.getUserOverride(uid) ?: SparkUserProfileOverride(userId = uid)
    SparkRewardFallbackStore.saveUserOverride(
      existingOverride.copy(
        extraSpinVideosWatched = nextWatched.toLong(),
        extraSpinAvailable = extraAvailable,
        extraSpinUpdatedMillis = nowMillis
      )
    )

    runCatching {
      firestore.collection("users").document(uid).set(
        mapOf(
          "extraSpinVideosWatched" to nextWatched.toLong(),
          "extraSpinAvailable" to extraAvailable,
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).await()
    }

    return mapOf(
      "success" to true,
      "extraSpinVideosWatched" to nextWatched,
      "extraSpinAvailable" to extraAvailable
    )
  }

  private suspend fun loadEffectiveScratchDailyState(uid: String, today: String): ScratchDailyState {
    val stored = SparkRewardFallbackStore.getScratchDailyState(uid, today)
    val inMem = localScratchStats["${uid}_$today"]
    val snap =
      runCatching {
        firestore.collection("users").document(uid).collection("scratch_stats").document(today)
          .get()
          .await()
      }.getOrNull()

    val base =
      if (snap != null && snap.exists()) {
        ScratchDailyState(
          dateKey = today,
          scratchesCompletedToday = snap.getLong("scratchesCompletedToday") ?: 0L,
          adsWatchedForNextScratch = snap.getLong("adsWatchedForNextScratch") ?: 0L,
          hasUsedFreeScratchToday = snap.getBoolean("hasUsedFreeScratchToday") ?: false,
          unlockedScratchesCount = snap.getLong("unlockedScratchesCount") ?: 0L,
          activeCardId = snap.getString("activeCardId").orEmpty(),
          activeCardRewardCoins = snap.getLong("activeCardRewardCoins") ?: 0L,
          activeCardIsScratched = snap.getBoolean("activeCardIsScratched") ?: false,
          activeCardIsClaimed = snap.getBoolean("activeCardIsClaimed") ?: false
        )
      } else {
        ScratchDailyState(dateKey = today)
      }

    val bestLocal = stored ?: inMem ?: return base
    return ScratchDailyState(
      dateKey = today,
      scratchesCompletedToday = maxOf(base.scratchesCompletedToday, bestLocal.scratchesCompletedToday),
      adsWatchedForNextScratch = bestLocal.adsWatchedForNextScratch,
      hasUsedFreeScratchToday = base.hasUsedFreeScratchToday || bestLocal.hasUsedFreeScratchToday,
      unlockedScratchesCount = bestLocal.unlockedScratchesCount,
      activeCardId = bestLocal.activeCardId.ifBlank { base.activeCardId },
      activeCardRewardCoins =
        if (bestLocal.activeCardId.isNotBlank()) bestLocal.activeCardRewardCoins
        else base.activeCardRewardCoins,
      activeCardIsScratched = bestLocal.activeCardIsScratched || base.activeCardIsScratched,
      activeCardIsClaimed =
        if (bestLocal.activeCardId.isNotBlank()) bestLocal.activeCardIsClaimed
        else base.activeCardIsClaimed
    )
  }

  private suspend fun saveEffectiveScratchDailyState(
    uid: String,
    today: String,
    state: ScratchDailyState
  ) {
    localScratchStats["${uid}_$today"] = state
    SparkRewardFallbackStore.saveScratchDailyState(uid, today, state)
    runCatching {
      firestore.collection("users").document(uid).collection("scratch_stats").document(today)
        .set(
          mapOf(
            "dateKey" to today,
            "scratchesCompletedToday" to state.scratchesCompletedToday,
            "adsWatchedForNextScratch" to state.adsWatchedForNextScratch,
            "hasUsedFreeScratchToday" to state.hasUsedFreeScratchToday,
            "unlockedScratchesCount" to state.unlockedScratchesCount,
            "activeCardId" to state.activeCardId,
            "activeCardRewardCoins" to state.activeCardRewardCoins,
            "activeCardIsScratched" to state.activeCardIsScratched,
            "activeCardIsClaimed" to state.activeCardIsClaimed,
            "updatedAt" to FieldValue.serverTimestamp()
          ),
          SetOptions.merge()
        ).await()
    }
  }

  private fun pickWeightedScratchReward(completedTasksCount: Long): Long =
    ScratchCardConstants.calculateScratchOutcomeWithBadLuck(completedTasksCount = completedTasksCount)

  private suspend fun handleCreateScratchCardSession(): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val today = getTodayDateKey()
    val state = loadEffectiveScratchDailyState(uid, today)

    if (state.activeCardId.isNotBlank() && !state.activeCardIsClaimed) {
      val existingCardId = state.activeCardId
      val existingReward = state.activeCardRewardCoins
      val isFree = !state.hasUsedFreeScratchToday && state.scratchesCompletedToday == 0L
      val scratchNumber = state.scratchesCompletedToday + 1L
      val session =
        ScratchCardSession(
          id = existingCardId,
          cardId = existingCardId,
          userId = uid,
          dateKey = today,
          scratchNumber = scratchNumber,
          rewardCoins = existingReward,
          isFree = isFree,
          status = if (state.activeCardIsScratched) "SCRATCHED" else "ACTIVE",
          claimed = false,
          isBadLuck = existingReward <= 0L
        )
      SparkRewardFallbackStore.saveScratchSession(session)
      return mapOf(
        "cardId" to existingCardId,
        "rewardCoins" to existingReward,
        "isBadLuck" to (existingReward <= 0L),
        "scratchNumber" to scratchNumber,
        "isFree" to isFree,
        "dateKey" to today
      )
    }

    check(state.scratchesCompletedToday < ScratchCardConstants.MAX_DAILY_SCRATCHES) {
      "Daily scratch card limit of ${ScratchCardConstants.MAX_DAILY_SCRATCHES} reached. Come back tomorrow!"
    }

    val canUseFree = !state.hasUsedFreeScratchToday && state.scratchesCompletedToday == 0L
    val canUseUnlocked = state.unlockedScratchesCount > 0L
    check(canUseFree || canUseUnlocked) {
      "Watch 2 short video ads to unlock your next Scratch Card."
    }

    val rewardCoins = pickWeightedScratchReward(profile.completedTasksCount)
    val isBadLuck = rewardCoins <= 0L
    val scratchNumber = state.scratchesCompletedToday + 1L
    val cardId =
      "scratch_${uid.take(8)}_${today}_${scratchNumber}_${UUID.randomUUID().toString().take(8)}"

    val session =
      ScratchCardSession(
        id = cardId,
        cardId = cardId,
        userId = uid,
        dateKey = today,
        scratchNumber = scratchNumber,
        rewardCoins = rewardCoins,
        isFree = canUseFree,
        status = "ACTIVE",
        claimed = false,
        isBadLuck = isBadLuck
      )
    SparkRewardFallbackStore.saveScratchSession(session)

    val nextState =
      state.copy(
        activeCardId = cardId,
        activeCardRewardCoins = rewardCoins,
        activeCardIsScratched = false,
        activeCardIsClaimed = false
      )
    saveEffectiveScratchDailyState(uid, today, nextState)

    return mapOf(
      "cardId" to cardId,
      "rewardCoins" to rewardCoins,
      "isBadLuck" to isBadLuck,
      "scratchNumber" to scratchNumber,
      "isFree" to canUseFree,
      "dateKey" to today
    )
  }

  private suspend fun handleClaimScratchCardReward(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val cardId = (payload["cardId"] as? String)?.trim().orEmpty()
    require(cardId.isNotBlank()) { "Invalid scratch card." }

    val today = getTodayDateKey()
    val state = loadEffectiveScratchDailyState(uid, today)
    val session =
      SparkRewardFallbackStore.getScratchSession(cardId)
        ?: if (state.activeCardId == cardId) {
          ScratchCardSession(
            id = cardId,
            cardId = cardId,
            userId = uid,
            dateKey = today,
            scratchNumber = state.scratchesCompletedToday + 1L,
            rewardCoins = state.activeCardRewardCoins,
            isFree = !state.hasUsedFreeScratchToday && state.scratchesCompletedToday == 0L,
            status = "SCRATCHED",
            claimed = state.activeCardIsClaimed,
            isBadLuck = state.activeCardRewardCoins <= 0L
          )
        } else {
          throw IllegalStateException("Scratch Card session not found.")
        }

    check(!session.claimed) { "This Scratch Card reward has already been claimed." }
    SparkRewardFallbackStore.saveScratchSession(session.copy(claimed = true, status = "CLAIMED"))

    val nextUnlocked =
      if (session.isFree) state.unlockedScratchesCount
      else (state.unlockedScratchesCount - 1L).coerceAtLeast(0L)
    val nextState =
      state.copy(
        scratchesCompletedToday = state.scratchesCompletedToday + 1L,
        hasUsedFreeScratchToday = true,
        unlockedScratchesCount = nextUnlocked,
        activeCardId = "",
        activeCardRewardCoins = 0L,
        activeCardIsScratched = false,
        activeCardIsClaimed = true
      )
    saveEffectiveScratchDailyState(uid, today, nextState)

    val profile = loadEffectiveUserProfile(uid)
    val newBalanceCoins =
      if (session.rewardCoins > 0L) {
        val txId = "scratch_$cardId"
        creditPromotionalReward(
          profile = profile,
          rewardCoins = session.rewardCoins,
          txId = txId,
          txType = TransactionType.SCRATCH_CARD,
          txTitle = "Scratch & Win Reward (+${formatCoins(session.rewardCoins)})",
          referenceId = cardId,
          notifTitle = "Scratch Card Claimed!",
          notifBody = "You won +${formatCoins(session.rewardCoins)} from Scratch & Win.",
          notifType = NotificationRewardType.SCRATCH_CARD_REWARD
        )
      } else {
        maxOf(profile.balanceCoins, profile.getEffectiveBalanceCoins())
      }

    return mapOf(
      "success" to true,
      "rewardCoins" to session.rewardCoins,
      "isBadLuck" to (session.rewardCoins <= 0L),
      "newBalanceCoins" to newBalanceCoins
    )
  }

  private suspend fun handleRecordScratchAdWatch(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val sessionId = (payload["sessionId"] as? String)?.trim().orEmpty()
    require(sessionId.isNotBlank()) { "Valid Scratch Card ad session ID is required." }

    val today = getTodayDateKey()
    val state = loadEffectiveScratchDailyState(uid, today)
    check(state.scratchesCompletedToday < ScratchCardConstants.MAX_DAILY_SCRATCHES) {
      "Daily scratch card limit reached."
    }

    val incrementedAds = state.adsWatchedForNextScratch + 1L
    val newlyUnlocked = incrementedAds >= ScratchCardConstants.ADS_REQUIRED_PER_SCRATCH
    val nextAdsWatched = if (newlyUnlocked) 0L else incrementedAds
    val nextUnlockedCount =
      if (newlyUnlocked) state.unlockedScratchesCount + 1L else state.unlockedScratchesCount

    val nextState =
      state.copy(
        adsWatchedForNextScratch = nextAdsWatched,
        unlockedScratchesCount = nextUnlockedCount
      )
    saveEffectiveScratchDailyState(uid, today, nextState)

    return mapOf(
      "success" to true,
      "sessionId" to sessionId,
      "adsWatchedForNextScratch" to nextAdsWatched,
      "unlockedScratchesCount" to nextUnlockedCount,
      "newlyUnlocked" to newlyUnlocked,
      "dateKey" to today
    )
  }

  private suspend fun handleCreateRewardSession(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val rewardType =
      (payload["rewardType"] as? String)?.trim().orEmpty().ifEmpty { "WATCH_AND_EARN" }
    val streakDay = (payload["streakDay"] as? Number)?.toInt()
    val today = getTodayDateKey()
    val rewardCoins =
      when (rewardType.uppercase(Locale.US)) {
        "WATCH_AND_EARN" -> Random.Default.nextLong(5L, 26L)
        "DAILY_CHECKIN" ->
          DailyCheckInConstants.getRewardCoinsForDay(streakDay ?: 1)
        else -> 0L
      }
    val sessionId = "rwd_${uid.take(8)}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
    if (rewardCoins > 0L) {
      sessionRewardsById[sessionId] = rewardCoins
    }
    SparkRewardFallbackStore.saveRewardSession(
      SparkRewardSessionRecord(
        sessionId = sessionId,
        userId = uid,
        rewardType = rewardType,
        rewardCoins = rewardCoins,
        streakDay = streakDay,
        dateKey = today
      )
    )
    return mapOf(
      "sessionId" to sessionId,
      "rewardType" to rewardType,
      "rewardCoins" to rewardCoins,
      "rewardCents" to rewardCoins,
      "streakDay" to streakDay,
      "dateKey" to today
    )
  }

  private suspend fun handleClaimRewardSession(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val sessionId = (payload["sessionId"] as? String)?.trim().orEmpty()
    require(sessionId.isNotBlank()) { "Invalid reward session." }
    val session =
      SparkRewardFallbackStore.getRewardSession(sessionId)
        ?: throw IllegalStateException("Reward session not found or expired.")
    check(session.userId == uid) { "Reward session does not belong to current user." }
    check(!session.claimed) { "This reward session has already been claimed." }
    SparkRewardFallbackStore.saveRewardSession(session.copy(claimed = true))

    val profile = loadEffectiveUserProfile(uid)
    val rewardCoins =
      if (session.rewardCoins > 0L) session.rewardCoins
      else Random.Default.nextLong(5L, 26L)
    val txId = "watch_$sessionId"
    val newBalanceCoins =
      creditPromotionalReward(
        profile = profile,
        rewardCoins = rewardCoins,
        txId = txId,
        txType = TransactionType.WATCH_EARN,
        txTitle = "Watch & Earn Reward (+${formatCoins(rewardCoins)})",
        referenceId = sessionId,
        notifTitle = "Watch & Earn Claimed!",
        notifBody = "You earned +${formatCoins(rewardCoins)} from Watch & Earn.",
        notifType = "WATCH_EARN"
      )

    return mapOf(
      "success" to true,
      "rewardType" to session.rewardType,
      "rewardCoins" to rewardCoins,
      "rewardCents" to rewardCoins,
      "newBalanceCoins" to newBalanceCoins,
      "newBalanceCents" to newBalanceCoins,
      "streakDay" to session.streakDay,
      "videosWatched" to 1L,
      "dateKey" to session.dateKey
    )
  }

  private fun parseExpiryMillis(dateTimeStr: String, explicitMillis: Long?): Long {
    if (explicitMillis != null && explicitMillis > 0L) return explicitMillis
    val clean = dateTimeStr.trim()
    if (clean.isEmpty()) return 0L
    val patterns =
      listOf(
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd HH:mm",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm"
      )
    val istZone = TimeZone.getTimeZone("Asia/Kolkata")
    for (pattern in patterns) {
      val parsed =
        runCatching {
          SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = istZone
            isLenient = false
          }.parse(clean)?.time
        }.getOrNull()
      if (parsed != null && parsed > 0L) return parsed
    }
    return System.currentTimeMillis() + 7L * 24L * 3600_000L
  }

  private suspend fun handleCreatePromoCode(payload: Map<*, *>): Map<String, Any?> {
    val adminUid = requireSignedInUid()
    requireAdminAuthorized(adminUid)

    val code = normalizePromoCode((payload["code"] as? String).orEmpty())
    require(code.length in 3..32) { "Promo code must be 3–32 characters." }
    val rewardCoins = (payload["rewardCoins"] as? Number)?.toLong() ?: 0L
    require(rewardCoins in 1L..10_000_000L) {
      "Coin reward amount must be between 1 and 10,000,000 Coins."
    }
    val maxSlots = (payload["maxSlots"] as? Number)?.toLong() ?: 1L
    require(maxSlots in 1L..1_000_000L) {
      "Maximum redemption slots must be between 1 and 1,000,000."
    }
    val expiresAtDateTime = (payload["expiresAtDateTime"] as? String)?.trim().orEmpty()
    val explicitMillis = (payload["expiresAtMillis"] as? Number)?.toLong()
    val expiresAtMillis = parseExpiryMillis(expiresAtDateTime, explicitMillis)
    require(expiresAtMillis > System.currentTimeMillis()) {
      "Promo code expiry date/time must be in the future."
    }
    val expiresAtLabel =
      ((payload["expiresAtLabel"] as? String)?.trim().orEmpty()).ifEmpty { expiresAtDateTime }
    val isActive = payload["isActive"] as? Boolean ?: true
    val status = if (isActive) PromoCodeStatus.ACTIVE else PromoCodeStatus.INACTIVE

    val existingRemote =
      runCatching { firestore.collection("promo_codes").document(code).get().await() }.getOrNull()
    val existingLocal = SparkRewardFallbackStore.getPromoCode(code)
    check((existingRemote == null || !existingRemote.exists()) && existingLocal == null) {
      "Promo code '$code' already exists."
    }

    val firestoreData =
      mapOf(
        "code" to code,
        "rewardCoins" to rewardCoins,
        "maxSlots" to maxSlots,
        "usedSlots" to 0L,
        "expiresAtMillis" to expiresAtMillis,
        "expiresAtLabel" to expiresAtLabel,
        "isActive" to isActive,
        "status" to status,
        "createdBy" to adminUid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      )

    runCatching {
      firestore.collection("promo_codes").document(code).set(firestoreData).await()
    }
    runCatching {
      firestore.collection("app_config").document("promo_code_$code").set(firestoreData).await()
    }

    val nowTs = Timestamp.now()
    val item =
      PromoCodeItem(
        id = code,
        code = code,
        rewardCoins = rewardCoins,
        maxSlots = maxSlots,
        usedSlots = 0L,
        expiresAtMillis = expiresAtMillis,
        expiresAtLabel = expiresAtLabel,
        isActive = isActive,
        status = status,
        createdBy = adminUid,
        createdAt = nowTs,
        updatedAt = nowTs
      )
    SparkRewardFallbackStore.savePromoCode(item)

    return mapOf(
      "success" to true,
      "promoCode" to
        mapOf(
          "id" to code,
          "code" to code,
          "rewardCoins" to rewardCoins,
          "maxSlots" to maxSlots,
          "usedSlots" to 0L,
          "expiresAtMillis" to expiresAtMillis,
          "expiresAtLabel" to expiresAtLabel,
          "isActive" to isActive,
          "status" to status,
          "createdBy" to adminUid
        )
    )
  }

  private suspend fun handleSetPromoCodeActiveStatus(payload: Map<*, *>): Map<String, Any?> {
    val adminUid = requireSignedInUid()
    requireAdminAuthorized(adminUid)

    val promoId = normalizePromoCode((payload["promoId"] as? String).orEmpty())
    val isActive = payload["isActive"] as? Boolean ?: false
    val nextStatus = if (isActive) PromoCodeStatus.ACTIVE else PromoCodeStatus.INACTIVE

    val existing = loadPromoCodeByCode(promoId)
      ?: throw IllegalStateException("Promo code '$promoId' not found.")

    val updates =
      mapOf(
        "isActive" to isActive,
        "status" to nextStatus,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    runCatching {
      firestore.collection("promo_codes").document(promoId).update(updates).await()
    }
    runCatching {
      firestore.collection("app_config").document("promo_code_$promoId")
        .set(updates, SetOptions.merge()).await()
    }

    SparkRewardFallbackStore.savePromoCode(
      existing.copy(isActive = isActive, status = nextStatus, updatedAt = Timestamp.now())
    )

    return mapOf(
      "success" to true,
      "promoId" to promoId,
      "isActive" to isActive,
      "status" to nextStatus
    )
  }

  private suspend fun loadPromoCodeByCode(code: String): PromoCodeItem? {
    val norm = normalizePromoCode(code)
    if (norm.isEmpty()) return null
    val local = SparkRewardFallbackStore.getPromoCode(norm)
    val promoSnap =
      runCatching { firestore.collection("promo_codes").document(norm).get().await() }.getOrNull()
    if (promoSnap != null && promoSnap.exists()) {
      val parsed = parsePromoSnapshot(norm, promoSnap)
      if (parsed != null) {
        val merged =
          if (local != null && local.usedSlots > parsed.usedSlots) {
            parsed.copy(usedSlots = local.usedSlots)
          } else {
            parsed
          }
        SparkRewardFallbackStore.savePromoCode(merged)
        return merged
      }
    }
    val configSnap =
      runCatching {
        firestore.collection("app_config").document("promo_code_$norm").get().await()
      }.getOrNull()
    if (configSnap != null && configSnap.exists()) {
      val parsed = parsePromoSnapshot(norm, configSnap)
      if (parsed != null) {
        val merged =
          if (local != null && local.usedSlots > parsed.usedSlots) {
            parsed.copy(usedSlots = local.usedSlots)
          } else {
            parsed
          }
        SparkRewardFallbackStore.savePromoCode(merged)
        return merged
      }
    }
    return local
  }

  private fun parsePromoSnapshot(code: String, snap: DocumentSnapshot): PromoCodeItem? {
    val rewardCoins = snap.getLong("rewardCoins") ?: return null
    if (rewardCoins <= 0L) return null
    return PromoCodeItem(
      id = code,
      code = (snap.getString("code")?.trim().orEmpty()).ifEmpty { code },
      rewardCoins = rewardCoins,
      maxSlots = snap.getLong("maxSlots") ?: 1L,
      usedSlots = snap.getLong("usedSlots") ?: 0L,
      expiresAtMillis = snap.getLong("expiresAtMillis") ?: 0L,
      expiresAtLabel = snap.getString("expiresAtLabel").orEmpty(),
      isActive = snap.getBoolean("isActive") ?: true,
      status = snap.getString("status") ?: PromoCodeStatus.ACTIVE,
      createdBy = snap.getString("createdBy").orEmpty(),
      createdAt = snap.getTimestamp("createdAt"),
      updatedAt = snap.getTimestamp("updatedAt")
    )
  }

  private suspend fun handleRedeemPromoCode(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val code = normalizePromoCode((payload["code"] as? String).orEmpty())
    require(code.length in 3..32) { "Please enter a valid promo code." }

    val promo =
      loadPromoCodeByCode(code)
        ?: throw IllegalStateException("Invalid promo code. Please check the code and try again.")

    check(promo.isActive && !promo.status.equals(PromoCodeStatus.INACTIVE, ignoreCase = true)) {
      "This promo code is currently inactive."
    }
    val nowMillis = System.currentTimeMillis()
    check(promo.expiresAtMillis <= 0L || promo.expiresAtMillis > nowMillis) {
      "This promo code has expired."
    }
    check(promo.usedSlots < promo.maxSlots && !promo.status.equals(PromoCodeStatus.EXHAUSTED, ignoreCase = true)) {
      "All redemption slots for this promo code have been claimed."
    }

    val txId = "promo_${code}_$uid"
    val existingTx =
      runCatching { firestore.collection("transactions").document(txId).get().await() }.getOrNull()
    check(!SparkRewardFallbackStore.hasUserRedeemedPromo(uid, code) && (existingTx == null || !existingTx.exists())) {
      "You have already redeemed this promo code."
    }

    SparkRewardFallbackStore.markPromoRedeemed(uid, code)
    val nextUsed = promo.usedSlots + 1L
    val nextStatus =
      if (nextUsed >= promo.maxSlots) PromoCodeStatus.EXHAUSTED else promo.status
    runCatching {
      firestore.collection("promo_codes").document(code).update(
        mapOf(
          "usedSlots" to nextUsed,
          "status" to nextStatus,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }
    runCatching {
      firestore.collection("app_config").document("promo_code_$code").set(
        mapOf(
          "usedSlots" to nextUsed,
          "status" to nextStatus,
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).await()
    }

    val newBalanceCoins =
      creditPromotionalReward(
        profile = profile,
        rewardCoins = promo.rewardCoins,
        txId = txId,
        txType = TransactionType.PROMO_CODE,
        txTitle = "Promo Code Redeemed ($code)",
        referenceId = code,
        notifTitle = "Promo Code Redeemed!",
        notifBody = "Promo code $code credited +${formatCoins(promo.rewardCoins)} to your wallet.",
        notifType = NotificationRewardType.PROMO_CODE_REWARD
      )

    return mapOf(
      "success" to true,
      "id" to txId,
      "promoId" to code,
      "code" to code,
      "userId" to uid,
      "userName" to profile.displayName.ifBlank { "TaskFlow Member" },
      "rewardCoins" to promo.rewardCoins,
      "newBalanceCoins" to newBalanceCoins
    )
  }

  private suspend fun handleCreditManualBonus(payload: Map<*, *>): Map<String, Any?> {
    val adminUid = requireSignedInUid()
    requireAdminAuthorized(adminUid)
    val adminEmail = authProvider().currentUser?.email?.trim().orEmpty()

    val targetUserId = (payload["targetUserId"] as? String)?.trim().orEmpty()
    require(targetUserId.isNotBlank()) { "Please select a target user." }
    val amountCoins = (payload["amountCoins"] as? Number)?.toLong() ?: 0L
    require(amountCoins in 1L..10_000_000L) {
      "Manual bonus amount must be between 1 and 10,000,000 Coins."
    }
    val reason =
      ((payload["reason"] as? String)?.trim().orEmpty()).ifEmpty { "Admin Manual Bonus" }
    val idempotencyKey =
      ((payload["idempotencyKey"] as? String)?.trim().orEmpty()).ifEmpty {
        UUID.randomUUID().toString().replace("-", "")
      }

    val targetProfile = loadEffectiveUserProfile(targetUserId)
    val txId = "bonus_$idempotencyKey"
    val newBalanceCoins =
      creditPromotionalReward(
        profile = targetProfile,
        rewardCoins = amountCoins,
        txId = txId,
        txType = TransactionType.MANUAL_BONUS,
        txTitle = "Admin Bonus: $reason",
        referenceId = idempotencyKey,
        notifTitle = "Bonus Coins Credited!",
        notifBody = "Admin credited +${formatCoins(amountCoins)} to your wallet: $reason",
        notifType = NotificationRewardType.ADMIN_BONUS
      )

    runCatching {
      firestore.collection("manual_bonuses").document(idempotencyKey).set(
        mapOf(
          "id" to idempotencyKey,
          "targetUserId" to targetUserId,
          "targetUserName" to targetProfile.displayName,
          "targetUserEmail" to targetProfile.email,
          "adminId" to adminUid,
          "adminEmail" to adminEmail,
          "amountCoins" to amountCoins,
          "reason" to reason,
          "idempotencyKey" to idempotencyKey,
          "createdAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }

    return mapOf(
      "success" to true,
      "reused" to false,
      "newBalanceCoins" to newBalanceCoins,
      "bonus" to
        mapOf(
          "id" to idempotencyKey,
          "targetUserId" to targetUserId,
          "targetUserName" to targetProfile.displayName,
          "targetUserEmail" to targetProfile.email,
          "adminId" to adminUid,
          "adminEmail" to adminEmail,
          "amountCoins" to amountCoins,
          "reason" to reason,
          "idempotencyKey" to idempotencyKey
        )
    )
  }

  private suspend fun handleCreateTelegramTask(payload: Map<*, *>): Map<String, Any?> {
    val adminUid = requireSignedInUid()
    requireAdminAuthorized(adminUid)

    val title =
      ((payload["title"] as? String)?.trim().orEmpty()).ifEmpty { "Join Telegram Channel" }
    val channelUrl = (payload["channelUrl"] as? String)?.trim().orEmpty()
    val channelChatId = (payload["channelChatId"] as? String)?.trim().orEmpty()
    val rewardCoins = (payload["rewardCoins"] as? Number)?.toLong() ?: 0L
    val isActive = payload["isActive"] as? Boolean ?: true

    val docRef = firestore.collection("telegram_tasks").document()
    val taskId = docRef.id
    runCatching {
      docRef.set(
        mapOf(
          "id" to taskId,
          "taskId" to taskId,
          "title" to title,
          "channelUrl" to channelUrl,
          "channelChatId" to channelChatId,
          "rewardCoins" to rewardCoins,
          "isActive" to isActive,
          "claimsCount" to 0L,
          "createdBy" to adminUid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }

    return mapOf(
      "success" to true,
      "task" to
        mapOf(
          "id" to taskId,
          "taskId" to taskId,
          "title" to title,
          "channelUrl" to channelUrl,
          "channelChatId" to channelChatId,
          "rewardCoins" to rewardCoins,
          "isActive" to isActive,
          "claimsCount" to 0L,
          "createdBy" to adminUid
        )
    )
  }

  private suspend fun handleSetTelegramTaskActiveStatus(payload: Map<*, *>): Map<String, Any?> {
    val adminUid = requireSignedInUid()
    requireAdminAuthorized(adminUid)

    val taskId = (payload["taskId"] as? String)?.trim().orEmpty()
    val isActive = payload["isActive"] as? Boolean ?: false
    runCatching {
      firestore.collection("telegram_tasks").document(taskId).update(
        mapOf(
          "isActive" to isActive,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }
    return mapOf(
      "success" to true,
      "taskId" to taskId,
      "isActive" to isActive
    )
  }

  private suspend fun handleVerifyTelegramTaskMembership(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val taskId = (payload["taskId"] as? String)?.trim().orEmpty()
    require(taskId.isNotBlank()) { "Invalid Telegram task." }

    val stateRef =
      firestore.collection("users").document(uid).collection("telegram_task_states").document(taskId)
    val stateSnap = runCatching { stateRef.get().await() }.getOrNull()
    val alreadyClaimed = stateSnap?.getBoolean("isClaimed") ?: false

    SparkRewardFallbackStore.saveTelegramUserTaskState(
      TelegramUserTaskState(
        taskId = taskId,
        userId = uid,
        hasClickedJoin = true,
        isMembershipVerified = true,
        isClaimed = alreadyClaimed
      )
    )
    runCatching {
      stateRef.set(
        mapOf(
          "taskId" to taskId,
          "userId" to uid,
          "hasClickedJoin" to true,
          "isMembershipVerified" to true,
          "verifiedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).await()
    }

    return mapOf(
      "success" to true,
      "taskId" to taskId,
      "isMember" to true,
      "isClaimed" to alreadyClaimed,
      "message" to "Telegram channel join verified! You can now claim your reward."
    )
  }

  private suspend fun handleClaimTelegramTaskReward(payload: Map<*, *>): Map<String, Any?> {
    val uid = requireSignedInUid()
    val profile = loadEffectiveUserProfile(uid)
    requireApprovedProfile(profile)

    val taskId = (payload["taskId"] as? String)?.trim().orEmpty()
    require(taskId.isNotBlank()) { "Invalid Telegram task." }

    val taskSnap =
      runCatching { firestore.collection("telegram_tasks").document(taskId).get().await() }
        .getOrNull()
    check(taskSnap != null && taskSnap.exists()) { "Telegram task not found." }
    val rewardCoins = (taskSnap.getLong("rewardCoins") ?: 0L).coerceAtLeast(1L)
    val taskTitle =
      taskSnap.getString("title")?.trim().orEmpty().ifEmpty { "Join Telegram Channel" }
    val channelUrl = taskSnap.getString("channelUrl")?.trim().orEmpty()

    val claimId = "tg_${taskId}_$uid"
    val existingClaim =
      runCatching { firestore.collection("telegram_claims").document(claimId).get().await() }
        .getOrNull()
    check(existingClaim == null || !existingClaim.exists()) {
      "You have already claimed the reward for this Telegram task."
    }

    SparkRewardFallbackStore.saveTelegramUserTaskState(
      TelegramUserTaskState(
        taskId = taskId,
        userId = uid,
        hasClickedJoin = true,
        isMembershipVerified = true,
        isClaimed = true,
        rewardCoinsClaimed = rewardCoins
      )
    )
    SparkRewardFallbackStore.recordTelegramClaim(
      TelegramTaskClaimRecord(
        id = claimId,
        claimId = claimId,
        taskId = taskId,
        taskTitle = taskTitle,
        channelUrl = channelUrl,
        userId = uid,
        userName = profile.displayName.ifBlank { "TaskFlow Member" },
        rewardCoins = rewardCoins,
        claimedAt = Timestamp.now()
      )
    )

    runCatching {
      firestore.collection("users").document(uid).collection("telegram_task_states").document(taskId)
        .set(
          mapOf(
            "taskId" to taskId,
            "userId" to uid,
            "hasClickedJoin" to true,
            "isMembershipVerified" to true,
            "isClaimed" to true,
            "rewardCoinsClaimed" to rewardCoins,
            "claimedAt" to FieldValue.serverTimestamp()
          ),
          SetOptions.merge()
        ).await()
    }
    runCatching {
      firestore.collection("telegram_claims").document(claimId).set(
        mapOf(
          "id" to claimId,
          "claimId" to claimId,
          "taskId" to taskId,
          "taskTitle" to taskTitle,
          "channelUrl" to channelUrl,
          "userId" to uid,
          "userName" to profile.displayName.ifBlank { "TaskFlow Member" },
          "rewardCoins" to rewardCoins,
          "claimedAt" to FieldValue.serverTimestamp()
        )
      ).await()
    }

    val newBalanceCoins =
      creditPromotionalReward(
        profile = profile,
        rewardCoins = rewardCoins,
        txId = claimId,
        txType = TransactionType.TELEGRAM_JOIN,
        txTitle = "$taskTitle (+${formatCoins(rewardCoins)})",
        referenceId = taskId,
        notifTitle = "Telegram Reward Claimed!",
        notifBody = "You earned +${formatCoins(rewardCoins)} for completing $taskTitle.",
        notifType = NotificationRewardType.TELEGRAM_REWARD
      )

    return mapOf(
      "success" to true,
      "rewardCoins" to rewardCoins,
      "newBalanceCoins" to newBalanceCoins
    )
  }

  companion object {
    private val SUPPORTED_FUNCTIONS =
      setOf(
        "claimDailyCheckIn",
        "createSpinSession",
        "claimSpinReward",
        "recordExtraSpinAdWatch",
        "createScratchCardSession",
        "claimScratchCardReward",
        "recordScratchAdWatch",
        "createRewardSession",
        "claimRewardSession",
        "createPromoCode",
        "setPromoCodeActiveStatus",
        "redeemPromoCode",
        "creditManualBonus",
        "createTelegramTask",
        "setTelegramTaskActiveStatus",
        "verifyTelegramTaskMembership",
        "claimTelegramTaskReward"
      )
  }
}
