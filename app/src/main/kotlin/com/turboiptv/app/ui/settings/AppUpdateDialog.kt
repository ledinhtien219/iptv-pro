package com.turboiptv.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turboiptv.app.BuildConfig
import com.turboiptv.app.data.AppUpdateManager
import com.turboiptv.app.data.AppUpdateUiState
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

@Composable
fun AppUpdateDialog(
  state: AppUpdateUiState,
  onDownloadAndInstall: () -> Unit,
  onInstallDownloaded: () -> Unit,
  onCancelDownload: () -> Unit,
  onOpenReleasePage: (String) -> Unit,
  onSkipVersion: () -> Unit,
  onDismiss: () -> Unit,
) {
  val release = state.availableRelease ?: return
  val isDownloaded = !state.isDownloading && !state.downloadedApkPath.isNullOrBlank()
  val hasApkAsset = !release.apkDownloadUrl.isNullOrBlank()
  val primaryFocus = remember { FocusRequester() }

  LaunchedEffect(release.versionName) {
    delay(80L)
    runCatching { primaryFocus.requestFocus() }
  }

  AlertDialog(
    onDismissRequest = {
      if (!state.isDownloading) onDismiss()
    },
    containerColor = TurboSurfaceCard,
    titleContentColor = TurboTextPrimary,
    textContentColor = TurboTextSecondary,
    icon = {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = TurboCyanBright,
        modifier = Modifier.size(30.dp),
      )
    },
    title = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Có bản cập nhật mới",
          color = TurboTextPrimary,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(Color(0xFF152232))
              .padding(horizontal = 8.dp, vertical = 3.dp),
          ) {
            Text(
              text = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
              color = TurboCyanBright,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
          val sizeText = AppUpdateManager.formatBytes(release.apkSizeBytes)
          if (sizeText.isNotEmpty()) {
            Text(
              text = sizeText,
              color = TurboTextMuted,
              fontSize = 12.sp,
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Release title & changelog
        val notes = release.changelog.ifBlank {
          "Cải thiện hiệu năng, độ ổn định phát sóng và cập nhật tính năng mới."
        }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp, max = 200.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0E1520))
            .border(1.dp, Color(0xFF1D2B3B), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        ) {
          Text(
            text = release.title,
            color = TurboTextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = notes,
            color = TurboTextSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
          )
        }

        // Download progress bar
        if (state.isDownloading) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val pct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (state.totalBytes > 0L) "Đang tải APK ($pct%)" else "Đang tải APK...",
                color = TurboCyanBright,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
              )
              val progressBytes = if (state.totalBytes > 0L) {
                "${AppUpdateManager.formatBytes(state.downloadedBytes)} / ${AppUpdateManager.formatBytes(state.totalBytes)}"
              } else {
                AppUpdateManager.formatBytes(state.downloadedBytes)
              }
              Text(
                text = progressBytes,
                color = TurboTextSecondary,
                fontSize = 11.5.sp,
              )
            }
            if (state.totalBytes > 0L) {
              LinearProgressIndicator(
                progress = { state.downloadProgress.coerceIn(0f, 1f) },
                color = TurboCyanBright,
                trackColor = Color(0xFF1B2736),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp)),
              )
            } else {
              LinearProgressIndicator(
                color = TurboCyanBright,
                trackColor = Color(0xFF1B2736),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp)),
              )
            }
          }
        }

        // Error message if download failed
        if (!state.errorMessage.isNullOrBlank()) {
          Text(
            text = state.errorMessage,
            color = Color(0xFFFF6B70),
            fontSize = 12.sp,
            lineHeight = 16.sp,
          )
        }

        // Primary CTA button (large, D-pad & touch friendly)
        if (!state.isDownloading) {
          val ctaInt = remember { MutableInteractionSource() }
          val ctaFocused by ctaInt.collectIsFocusedAsState()
          val ctaShape = RoundedCornerShape(14.dp)
          val ctaLabel = when {
            isDownloaded -> "Cài đặt v${release.versionName} ngay"
            hasApkAsset -> "Tải & Cập nhật ngay"
            else -> "Mở trang tải GitHub"
          }
          val ctaIcon = when {
            isDownloaded -> Icons.Rounded.InstallMobile
            hasApkAsset -> Icons.Rounded.Download
            else -> Icons.Rounded.OpenInBrowser
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .fillMaxWidth()
              .height(44.dp)
              .focusRequester(primaryFocus)
              .clip(ctaShape)
              .background(if (ctaFocused) TurboCyanBright else TurboCyan)
              .border(
                width = if (ctaFocused) 2.5.dp else 0.dp,
                color = if (ctaFocused) Color.White else Color.Transparent,
                shape = ctaShape,
              )
              .clickable(interactionSource = ctaInt, indication = null) {
                when {
                  isDownloaded -> onInstallDownloaded()
                  hasApkAsset -> onDownloadAndInstall()
                  else -> onOpenReleasePage(release.releasePageUrl)
                }
              }
              .padding(horizontal = 16.dp),
          ) {
            Icon(
              imageVector = ctaIcon,
              contentDescription = null,
              tint = TurboOnCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = ctaLabel,
              color = TurboOnCyan,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    },
    confirmButton = {
      if (state.isDownloading) {
        TextButton(onClick = onCancelDownload) {
          Text("Hủy tải", color = Color(0xFFFF6B70), fontWeight = FontWeight.SemiBold)
        }
      } else {
        TextButton(onClick = onDismiss) {
          Text("Để sau", color = TurboTextSecondary)
        }
      }
    },
    dismissButton = {
      if (!state.isDownloading) {
        TextButton(onClick = onSkipVersion) {
          Text("Bỏ qua bản này", color = TurboTextMuted)
        }
      }
    },
  )
}
