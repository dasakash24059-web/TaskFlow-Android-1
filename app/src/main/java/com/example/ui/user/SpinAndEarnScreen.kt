package com.example.ui.user

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SpinEarnUiState
import com.example.data.model.SpinSessionOutcome
import com.example.data.model.SpinWheelConstants
import com.example.data.model.formatCoins
import com.example.ui.components.NeonBackgroundBox
import com.example.ui.components.NeonGlassCard
import com.example.ui.theme.taskFlowColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SpinPrize(
  val coins: Long,
  val label: String,
  val color: Color,
  val isBadLuck: Boolean = coins <= 0L
)

val PRIZES: List<SpinPrize> =
  listOf(
    SpinPrize(5L, "5 TF", Color(0xFF1E3A8A)),
    SpinPrize(10L, "10 TF", Color(0xFF475569)),
    SpinPrize(20L, "20 TF", Color(0xFF2563EB)),
    SpinPrize(30L, "30 TF", Color(0xFFD97706)),
    SpinPrize(40L, "40 TF", Color(0xFF92400E)),
    SpinPrize(50L, "50 TF", Color(0xFF334155)),
    SpinPrize(100L, "100 TF", Color(0xFF1D4ED8)),
    SpinPrize(125L, "125 TF", Color(0xFFB45309)),
    SpinPrize(500L, "500 TF", Color(0xFF7C3AED)),
    SpinPrize(0L, "BAD LUCK", Color(0xFFB91C1C), isBadLuck = true)
  )

/**
 * Computes the exact clockwise target rotation so that the center of [segmentIndex]
 * aligns with the top pointer at 270° in Compose Canvas drawArc coordinates (where 0° is 3 o'clock).
 */
fun calculateTargetWheelRotation(
  currentRotation: Float,
  segmentIndex: Int,
  segmentCount: Int = PRIZES.size,
  fullRotations: Int = 6
): Float {
  val sweepAngle = 360f / segmentCount.coerceAtLeast(1)
  val segmentCenter = (segmentIndex.mod(segmentCount)) * sweepAngle + (sweepAngle / 2f)
  val targetMod = (270f - segmentCenter + 360f) % 360f
  val currentMod = ((currentRotation % 360f) + 360f) % 360f
  val delta = (targetMod - currentMod + 360f) % 360f
  return currentRotation + (360f * fullRotations) + delta
}

private fun formatCooldownDuration(remainingMs: Long): String {
  if (remainingMs <= 0L) return "00:00:00"
  val totalSeconds = remainingMs / 1000L
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

@Composable
fun SpinAndEarnScreen(
  onBack: () -> Unit,
  spinState: SpinEarnUiState = SpinEarnUiState(freeSpinAvailable = true),
  onStartSpin: ((onOutcomeReady: (SpinSessionOutcome) -> Unit) -> Unit)? = null,
  onWheelAnimationFinished: () -> Unit = {},
  onWatchExtraSpinVideo: () -> Unit = {},
  onClaimSpinRewardWithAd: () -> Unit = {},
  onClaimReward: (Long) -> Unit = {},
  onDismissBadLuck: () -> Unit = {},
  onShowRewardedAd: (onAdCompleted: () -> Unit) -> Unit = { it() },
  onShowInterstitialAd: (onAdCompleted: () -> Unit) -> Unit = { it() }
) {
  BackHandler(onBack = onBack)
  val tfColors = taskFlowColors()

  val rotation = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()

  // Live 1-second ticker for the 24-hour Free Spin cooldown display
  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(spinState.freeSpinNextAvailableAtMillis, spinState.freeSpinAvailable) {
    while (!spinState.freeSpinAvailable && spinState.freeSpinNextAvailableAtMillis > System.currentTimeMillis()) {
      nowMillis = System.currentTimeMillis()
      delay(1_000L)
    }
    nowMillis = System.currentTimeMillis()
  }

  val remainingCooldownMs =
    (spinState.freeSpinNextAvailableAtMillis - nowMillis).coerceAtLeast(0L)
  val isFreeSpinReady =
    spinState.freeSpinAvailable ||
      (spinState.freeSpinNextAvailableAtMillis > 0L && remainingCooldownMs == 0L)
  val isExtraSpinReady =
    spinState.extraSpinAvailable ||
      spinState.extraSpinVideosWatched >= SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS
  val canSpinNow =
    (isFreeSpinReady || isExtraSpinReady) &&
      !spinState.isSpinning &&
      !spinState.isReadyToClaim &&
      !spinState.isBadLuckResult &&
      !spinState.isLoadingAd &&
      !spinState.isClaiming

  val triggerWheelSpin: () -> Unit = {
    if (canSpinNow) {
      if (onStartSpin != null) {
        onStartSpin { outcome ->
          scope.launch {
            val targetRotation =
              calculateTargetWheelRotation(
                currentRotation = rotation.value,
                segmentIndex = outcome.segmentIndex,
                segmentCount = PRIZES.size
              )
            rotation.animateTo(
              targetValue = targetRotation,
              animationSpec = tween(durationMillis = 3600, easing = FastOutSlowInEasing)
            )
            onWheelAnimationFinished()
          }
        }
      } else {
        // Fallback for isolated preview/tests without ViewModel callback
        scope.launch {
          val idx = 0
          val targetRotation =
            calculateTargetWheelRotation(
              currentRotation = rotation.value,
              segmentIndex = idx,
              segmentCount = PRIZES.size
            )
          rotation.animateTo(
            targetValue = targetRotation,
            animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
          )
          onClaimReward(PRIZES[idx].coins)
        }
      }
    }
  }

  // Bad Luck Popup shown after wheel stops on the BAD LUCK (0 TF) segment
  if (spinState.isBadLuckResult) {
    AlertDialog(
      onDismissRequest = onDismissBadLuck,
      modifier = Modifier.testTag("spin_bad_luck_dialog"),
      shape = RoundedCornerShape(24.dp),
      containerColor = MaterialTheme.colorScheme.surface,
      title = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
            modifier = Modifier.size(64.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(34.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = "Bad Luck! Try Again",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("spin_bad_luck_title")
          )
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Text(
                text = "WHEEL STOPPED ON BAD LUCK",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "0 TF Coins",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("spin_bad_luck_zero_coins_text")
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Watch 2 videos to unlock an Extra Spin and try again!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = onDismissBadLuck,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("spin_bad_luck_try_again_button")
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Try Again",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
          )
        }
      }
    )
  }

  // Result / Claim Dialog shown after wheel stops on the server-selected coin segment
  if (spinState.isReadyToClaim && (spinState.selectedRewardCoins ?: 0L) > 0L) {
    val rewardCoins = spinState.selectedRewardCoins ?: 0L
    AlertDialog(
      onDismissRequest = { /* Prevent accidental dismissal before claiming */ },
      modifier = Modifier.testTag("spin_result_claim_dialog"),
      shape = RoundedCornerShape(24.dp),
      containerColor = MaterialTheme.colorScheme.surface,
      title = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Surface(
            shape = CircleShape,
            color = tfColors.rewardBadgeBg,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, tfColors.rewardBadgeBorder),
            modifier = Modifier.size(64.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = tfColors.goldAccent,
                modifier = Modifier.size(36.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = "Congratulations!",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
          )
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = tfColors.rewardBadgeBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, tfColors.rewardBadgeBorder),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Text(
                text = "WHEEL STOPPED ON",
                style = MaterialTheme.typography.labelSmall,
                color = tfColors.rewardBadgeText,
                fontWeight = FontWeight.SemiBold
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "+${formatCoins(rewardCoins)}",
                style = MaterialTheme.typography.headlineMedium,
                color = tfColors.goldText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("spin_result_coins_text")
              )
            }
          }

          if (!spinState.errorMessage.isNullOrBlank()) {
            Text(
              text = spinState.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              textAlign = TextAlign.Center
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (onStartSpin != null) {
              onClaimSpinRewardWithAd()
            } else {
              onClaimReward(rewardCoins)
            }
          },
          enabled = !spinState.isLoadingAd && !spinState.isClaiming,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tfColors.claimContainer,
              contentColor = tfColors.claimContent
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("claim_spin_reward_button")
        ) {
          if (spinState.isLoadingAd || spinState.isClaiming) {
            CircularProgressIndicator(
              color = tfColors.claimContent,
              strokeWidth = 2.dp,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Crediting Reward...",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold
            )
          } else {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Claim +${formatCoins(rewardCoins)}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = tfColors.claimContent
            )
          }
        }
      }
    )
  }

  NeonBackgroundBox {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .testTag("spin_and_earn_screen"),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      // Top Navigation Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        IconButton(
          onClick = onBack,
          modifier =
            Modifier.clip(CircleShape)
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
              .testTag("spin_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onSurface
          )
        }
        Text(
          text = "Spin & Earn",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          fontWeight = FontWeight.SemiBold
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = if (isFreeSpinReady) tfColors.statusConfirmedBg else tfColors.rewardBadgeBg,
          border =
            androidx.compose.foundation.BorderStroke(
              1.dp,
              if (isFreeSpinReady) tfColors.statusConfirmedBorder else tfColors.rewardBadgeBorder
            )
        ) {
          Text(
            text =
              when {
                isFreeSpinReady -> "1 Free Spin Ready"
                isExtraSpinReady -> "Extra Spin Ready"
                else -> "${spinState.extraSpinVideosWatched} / 2 Videos"
              },
            style = MaterialTheme.typography.labelMedium,
            color = if (isFreeSpinReady) tfColors.statusConfirmedFg else tfColors.rewardBadgeText,
            fontWeight = FontWeight.SemiBold,
            modifier =
              Modifier.padding(horizontal = 10.dp, vertical = 5.dp).testTag("spin_status_badge")
          )
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Prize Wheel Section
      Box(
        modifier = Modifier.size(310.dp).padding(8.dp),
        contentAlignment = Alignment.Center
      ) {
        // Outer Metallic / Navy Ring
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawCircle(
            brush =
              Brush.sweepGradient(
                colors =
                  listOf(
                    Color(0xFF1E3A8A),
                    Color(0xFF334155),
                    Color(0xFFD97706),
                    Color(0xFFF59E0B),
                    Color(0xFF1E3A8A)
                  )
              ),
            radius = size.width / 2f,
            style = Stroke(width = 8.dp.toPx())
          )
        }

        // Rotating Wheel Canvas
        Box(
          modifier = Modifier.size(280.dp).rotate(rotation.value),
          contentAlignment = Alignment.Center
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasSize = size.width
            val center = Offset(canvasSize / 2f, canvasSize / 2f)
            val radius = canvasSize / 2f
            val sweepAngle = 360f / PRIZES.size

            val textPaint =
              android.graphics.Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 11.5.sp.toPx()
                typeface =
                  android.graphics.Typeface.create(
                    android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD
                  )
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
                setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK)
              }

            PRIZES.forEachIndexed { index, prize ->
              val startAngle = index * sweepAngle
              drawArc(
                color = prize.color,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = true,
                size = Size(canvasSize, canvasSize)
              )
              drawArc(
                color = Color.White.copy(alpha = 0.35f),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = true,
                size = Size(canvasSize, canvasSize),
                style = Stroke(width = 1.5.dp.toPx())
              )

              val midAngleRad = Math.toRadians((startAngle + sweepAngle / 2f).toDouble())
              val textRadius = radius * 0.67f
              val textX = center.x + (textRadius * cos(midAngleRad)).toFloat()
              val textY =
                center.y + (textRadius * sin(midAngleRad)).toFloat() + (textPaint.textSize / 3f)

              drawContext.canvas.nativeCanvas.save()
              drawContext.canvas.nativeCanvas.rotate(
                (startAngle + sweepAngle / 2f + 90f),
                textX,
                textY
              )
              val sliceText = if (prize.isBadLuck) "BAD LUCK" else "${prize.coins}"
              drawContext.canvas.nativeCanvas.drawText(sliceText, textX, textY, textPaint)
              drawContext.canvas.nativeCanvas.restore()
            }
          }
        }

        // Center Spin Button / Hub
        Surface(
          shape = CircleShape,
          color = Color(0xFF1E3A8A),
          border = androidx.compose.foundation.BorderStroke(3.dp, Color(0xFFFBBF24)),
          modifier =
            Modifier.size(74.dp)
              .clip(CircleShape)
              .clickable(enabled = canSpinNow) { triggerWheelSpin() }
              .testTag("spin_wheel_center_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Spin Wheel",
                tint = if (canSpinNow) Color(0xFFFDE047) else Color(0xFF94A3B8),
                modifier = Modifier.size(24.dp)
              )
              Text(
                text = "SPIN",
                style = MaterialTheme.typography.labelSmall,
                color = if (canSpinNow) Color.White else Color(0xFF94A3B8),
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
              )
            }
          }
        }

        // Top Pointer Indicator (aligned at 270° = 12 o'clock)
        Canvas(
          modifier = Modifier.align(Alignment.TopCenter).size(28.dp)
        ) {
          val path =
            Path().apply {
              moveTo(size.width / 2f, size.height)
              lineTo(0f, 0f)
              lineTo(size.width, 0f)
              close()
            }
          drawPath(path = path, color = Color(0xFFF59E0B))
          drawPath(path = path, color = Color(0xFF0F172A), style = Stroke(width = 2.dp.toPx()))
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Spin Status & Extra Spin Card
      NeonGlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        backgroundColor = MaterialTheme.colorScheme.surface
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text(
            text = "Spin Access & Rewards (5–500 TF • 10 Segments)",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
          )

          if (isFreeSpinReady) {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = tfColors.statusConfirmedBg,
              border = androidx.compose.foundation.BorderStroke(1.dp, tfColors.statusConfirmedBorder),
              modifier = Modifier.fillMaxWidth().testTag("free_spin_ready_banner")
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.CheckCircle,
                  contentDescription = null,
                  tint = tfColors.goldAccent,
                  modifier = Modifier.size(22.dp)
                )
                Column {
                  Text(
                    text = "Daily Free Spin Available!",
                    style = MaterialTheme.typography.titleSmall,
                    color = tfColors.statusConfirmedFg,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text(
                    text = "1 Free Spin every 24 hours.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          } else {
            // 24-Hour Free Spin Cooldown Banner
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tfColors.isDark) 0.45f else 0.55f),
              border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxWidth().testTag("free_spin_cooldown_banner")
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.AccessTime,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(22.dp)
                )
                Column {
                  Text(
                    text = "Next Free Spin in ${formatCooldownDuration(remainingCooldownMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text(
                    text = "Watch 2 short videos below to unlock 1 Extra Spin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }

            // Extra Spin (2 Rewarded Videos -> 1 Extra Spin)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "Extra Spin Progress",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  fontWeight = FontWeight.SemiBold
                )
                Text(
                  text =
                    if (isExtraSpinReady) {
                      "2 / 2 Videos Completed ✓"
                    } else {
                      "${spinState.extraSpinVideosWatched} / ${SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS} Videos Completed"
                    },
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isExtraSpinReady) tfColors.goldText else tfColors.goldAccent,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.testTag("extra_spin_progress_text")
                )
              }

              if (!isExtraSpinReady) {
                Button(
                  onClick = { onWatchExtraSpinVideo() },
                  enabled = !spinState.isLoadingAd && !spinState.isSpinning && !spinState.isClaiming,
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.primary,
                      contentColor = MaterialTheme.colorScheme.onPrimary,
                      disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                      disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(48.dp)
                      .testTag("watch_extra_spin_video_button")
                ) {
                  if (spinState.isLoadingAd) {
                    CircularProgressIndicator(
                      color = MaterialTheme.colorScheme.onPrimary,
                      strokeWidth = 2.dp,
                      modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Loading Video...", fontWeight = FontWeight.SemiBold)
                  } else {
                    Icon(
                      Icons.Default.PlayArrow,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text =
                        "Watch Video for Extra Spin (${spinState.extraSpinVideosWatched} / ${SpinWheelConstants.EXTRA_SPIN_REQUIRED_VIDEOS})",
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }
              }
            }
          }

          if (!spinState.statusMessage.isNullOrBlank()) {
            Text(
              text = spinState.statusMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold
            )
          }

          if (!spinState.errorMessage.isNullOrBlank()) {
            Text(
              text = spinState.errorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
              fontWeight = FontWeight.SemiBold
            )
          }

          Button(
            onClick = { triggerWheelSpin() },
            enabled = canSpinNow,
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = tfColors.charcoalContainer,
                contentColor = tfColors.charcoalContent,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
              ),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("spin_now_main_button")
          ) {
            Text(
              text =
                when {
                  spinState.isSpinning -> "SPINNING..."
                  isFreeSpinReady -> "SPIN NOW (FREE)"
                  isExtraSpinReady -> "USE EXTRA SPIN NOW"
                  else -> "WATCH 2 VIDEOS TO UNLOCK SPIN"
                },
              fontWeight = FontWeight.SemiBold,
              fontSize = 15.sp,
              color = if (canSpinNow) tfColors.charcoalContent else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}
