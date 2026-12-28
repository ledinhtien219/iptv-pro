package com.turboiptv.app.ui.discovery

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.turboiptv.app.data.FootballMatchFinderService
import com.turboiptv.app.data.FreeEpgPreset
import com.turboiptv.app.data.MatchChannelReasonType
import com.turboiptv.app.data.MatchFinderResult
import com.turboiptv.app.data.MatchedChannelCandidate
import com.turboiptv.app.model.Channel
import com.turboiptv.app.model.ChannelHealth
import com.turboiptv.app.ui.components.ChannelLogoTile
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboLiveRed
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

data class MatchFinderUiState(
  val query: String = "",
  val isLoading: Boolean = false,
  val result: MatchFinderResult? = null,
  val errorMessage: String? = null,
)

private val MatchLiveGreen = Color(0xFF22C55E)
private val MatchGold = Color(0xFFF59E0B)
private val MatchFavPink = Color(0xFFFB7185)

@Composable
fun MatchFinderDialog(
  state: MatchFinderUiState,
  epgProgramCount: Int,
  isLoadingEpg: Boolean,
  onSearchTeam: (String) -> Unit,
  onSelectFixtureIndex: (Int) -> Unit,
  onPlayChannel: (Channel) -> Unit,
  onOpenMultiViewScan: (List<Channel>) -> Unit,
  onLoadEpgPreset: (FreeEpgPreset) -> Unit,
  onDismiss: () -> Unit,
) {
  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
  var inputText by remember(state.query) { mutableStateOf(state.query) }
  val firstChipFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    delay(80L)
    runCatching { firstChipFocus.requestFocus() }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xB8000000))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )
        .then(if (isLandscape) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding().navigationBarsPadding())
        .padding(
          horizontal = if (isLandscape) 14.dp else 10.dp,
          vertical = if (isLandscape) 8.dp else 16.dp,
        ),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(if (isLandscape) 7.dp else 9.dp),
        modifier = Modifier
          .fillMaxWidth(0.98f)
          .fillMaxHeight(if (isLandscape) 0.96f else 0.92f)
          .clip(RoundedCornerShape(16.dp))
          .background(TurboSurfaceCard)
          .border(1.dp, Color(0xFF243A52), RoundedCornerShape(16.dp))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(horizontal = 12.dp, vertical = 10.dp),
      ) {
        // Top Header (+ inline Search in Landscape so vertical height is maximized!)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            modifier = Modifier
              .size(30.dp)
              .clip(RoundedCornerShape(9.dp))
              .background(Color(0xFF10313F))
              .border(1.dp, TurboCyan.copy(alpha = 0.6f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.SportsSoccer,
              contentDescription = null,
              tint = TurboCyanBright,
              modifier = Modifier.size(18.dp),
            )
          }

          if (isLandscape) {
            Text(
              text = "Tìm trận đấu",
              color = TurboTextPrimary,
              fontSize = 14.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            TeamSearchRow(
              inputText = inputText,
              onInputChange = { inputText = it },
              onSubmit = {
                val target = inputText.trim().ifBlank { "MU" }
                inputText = target
                onSearchTeam(target)
              },
              modifier = Modifier.weight(1f),
            )
          } else {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Tìm trận đấu & Kênh đang phát",
                color = TurboTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Gõ đội bóng (MU, Arsenal, Real, VN...) để tra lịch + soi 4 kênh",
                color = TurboTextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          val closeInt = remember { MutableInteractionSource() }
          val closeFocused by closeInt.collectIsFocusedAsState()
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(if (closeFocused) TurboCyan else Color(0xFF162230))
              .border(1.dp, if (closeFocused) Color.White else Color(0xFF283C52), CircleShape)
              .clickable(interactionSource = closeInt, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Đóng",
              tint = if (closeFocused) TurboOnCyan else TurboTextPrimary,
              modifier = Modifier.size(17.dp),
            )
          }
        }

        if (!isLandscape) {
          TeamSearchRow(
            inputText = inputText,
            onInputChange = { inputText = it },
            onSubmit = {
              val target = inputText.trim().ifBlank { "MU" }
              inputText = target
              onSearchTeam(target)
            },
            modifier = Modifier.fillMaxWidth(),
          )
        }

        // Quick Popular Team Chips (1-tap on Phone & D-pad friendly on Android TV!)
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(horizontal = 1.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          itemsIndexed(FootballMatchFinderService.POPULAR_TEAMS, key = { _, t -> t.sportsDbId }) { idx, team ->
            val isSelected = state.result?.teamName.equals(team.canonicalName, ignoreCase = true)
            val chipInt = remember { MutableInteractionSource() }
            val chipFocused by chipInt.collectIsFocusedAsState()
            Box(
              modifier = Modifier
                .then(if (idx == 0) Modifier.focusRequester(firstChipFocus) else Modifier)
                .clip(RoundedCornerShape(14.dp))
                .background(
                  when {
                    chipFocused -> TurboCyanBright
                    isSelected -> TurboCyan
                    else -> Color(0xFF131D2A)
                  },
                )
                .border(
                  width = if (chipFocused) 1.6.dp else 1.dp,
                  color = when {
                    chipFocused -> Color.White
                    isSelected -> TurboCyanBright
                    else -> Color(0xFF233448)
                  },
                  shape = RoundedCornerShape(14.dp),
                )
                .clickable(interactionSource = chipInt, indication = null) {
                  inputText = team.shortLabel
                  onSearchTeam(team.shortLabel)
                }
                .padding(horizontal = 11.dp, vertical = 4.dp),
            ) {
              Text(
                text = team.shortLabel,
                color = if (isSelected || chipFocused) TurboOnCyan else TurboTextPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (isSelected || chipFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }
        }

        // Body Content
        when {
          state.isLoading -> {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                CircularProgressIndicator(color = TurboCyanBright, strokeWidth = 2.6.dp, modifier = Modifier.size(30.dp))
                Text(
                  text = "Đang tra lịch thi đấu & đối chiếu kênh trong app...",
                  color = TurboTextSecondary,
                  fontSize = 12.5.sp,
                )
              }
            }
          }

          state.result == null -> {
            Column(
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              QuickEpgPresetBar(
                epgProgramCount = epgProgramCount,
                isLoadingEpg = isLoadingEpg,
                onLoadEpgPreset = onLoadEpgPreset,
              )
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f),
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.padding(horizontal = 20.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SportsSoccer,
                    contentDescription = null,
                    tint = TurboCyan.copy(alpha = 0.65f),
                    modifier = Modifier.size(36.dp),
                  )
                  Text(
                    text = state.errorMessage ?: "Chọn nhanh 1 đội bóng phía trên (như MU) hoặc nhập tên đội bất kỳ để tìm kênh phát sóng.",
                    color = TurboTextSecondary,
                    fontSize = 12.5.sp,
                  )
                }
              }
            }
          }

          isLandscape -> {
            // LANDSCAPE / ANDROID TV 2-COLUMN SPLIT:
            // Left (44%): Match Card + Quick EPG + Big "Soi 4 kênh" CTA
            // Right (56%): Full-height Candidate Channels List (5-6 channels visible immediately!)
            val res = state.result
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                  .weight(0.44f)
                  .fillMaxHeight(),
              ) {
                MatchScheduleCard(
                  result = res,
                  onSelectFixtureIndex = onSelectFixtureIndex,
                )
                MultiViewScanCtaButton(
                  candidates = res.candidates,
                  onOpenMultiViewScan = onOpenMultiViewScan,
                )
                Spacer(Modifier.weight(1f))
                QuickEpgPresetBar(
                  epgProgramCount = epgProgramCount,
                  isLoadingEpg = isLoadingEpg,
                  onLoadEpgPreset = onLoadEpgPreset,
                )
              }

              Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                  .weight(0.56f)
                  .fillMaxHeight(),
              ) {
                Text(
                  text = "Kênh ứng viên trong app (${res.candidates.size}) • Bấm để xem ngay",
                  color = TurboCyanBright,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                )
                CandidateChannelList(
                  candidates = res.candidates,
                  onPlayChannel = onPlayChannel,
                  modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                )
              }
            }
          }

          else -> {
            // PORTRAIT PHONE LAYOUT
            val res = state.result
            Column(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              QuickEpgPresetBar(
                epgProgramCount = epgProgramCount,
                isLoadingEpg = isLoadingEpg,
                onLoadEpgPreset = onLoadEpgPreset,
              )
              MatchScheduleCard(
                result = res,
                onSelectFixtureIndex = onSelectFixtureIndex,
              )
              MultiViewScanCtaButton(
                candidates = res.candidates,
                onOpenMultiViewScan = onOpenMultiViewScan,
              )
              CandidateChannelList(
                candidates = res.candidates,
                onPlayChannel = onPlayChannel,
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TeamSearchRow(
  inputText: String,
  onInputChange: (String) -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = modifier,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .weight(1f)
        .height(35.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Color(0xFF0D141F))
        .border(1.dp, Color(0xFF23354A), RoundedCornerShape(10.dp))
        .padding(horizontal = 9.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = null,
        tint = TurboTextMuted,
        modifier = Modifier.size(15.dp),
      )
      Spacer(Modifier.width(6.dp))
      Box(modifier = Modifier.weight(1f)) {
        if (inputText.isEmpty()) {
          Text(
            text = "VD: MU, Man United, Arsenal, Real, Barca, Việt Nam...",
            color = TurboTextMuted,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = inputText,
          onValueChange = onInputChange,
          singleLine = true,
          textStyle = TextStyle(color = TurboTextPrimary, fontSize = 12.5.sp),
          cursorBrush = SolidColor(TurboCyanBright),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (inputText.isNotEmpty()) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Xóa",
          tint = TurboTextMuted,
          modifier = Modifier
            .size(15.dp)
            .clickable { onInputChange("") },
        )
      }
    }

    val searchBtnInt = remember { MutableInteractionSource() }
    val searchBtnFocused by searchBtnInt.collectIsFocusedAsState()
    Box(
      modifier = Modifier
        .height(35.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
        .border(if (searchBtnFocused) 2.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
        .clickable(interactionSource = searchBtnInt, indication = null, onClick = onSubmit)
        .padding(horizontal = 13.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "Tìm trận",
        color = TurboOnCyan,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
      )
    }
  }
}

@Composable
private fun QuickEpgPresetBar(
  epgProgramCount: Int,
  isLoadingEpg: Boolean,
  onLoadEpgPreset: (FreeEpgPreset) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(Color(0xFF0E1622))
      .border(1.dp, Color(0xFF1C2C3F), RoundedCornerShape(10.dp))
      .padding(horizontal = 9.dp, vertical = 6.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Tv,
      contentDescription = null,
      tint = if (epgProgramCount > 0) MatchLiveGreen else TurboCyanBright,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = when {
        isLoadingEpg -> "Đang tải EPG..."
        epgProgramCount > 0 -> "EPG: $epgProgramCount"
        else -> "EPG nhanh:"
      },
      color = if (epgProgramCount > 0) Color(0xFF86EFAC) else TurboTextSecondary,
      fontSize = 10.5.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier.weight(1f),
    ) {
      items(FootballMatchFinderService.FREE_EPG_PRESETS, key = { it.id }) { preset ->
        val pInt = remember { MutableInteractionSource() }
        val pFocused by pInt.collectIsFocusedAsState()
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (pFocused) TurboCyan else Color(0xFF162434))
            .border(1.dp, if (pFocused) Color.White else Color(0xFF283E56), RoundedCornerShape(9.dp))
            .clickable(interactionSource = pInt, indication = null) {
              onLoadEpgPreset(preset)
            }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = preset.label,
            color = if (pFocused) TurboOnCyan else TurboCyanBright,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun MatchScheduleCard(
  result: MatchFinderResult,
  onSelectFixtureIndex: (Int) -> Unit,
) {
  val activeFixture = result.fixtures.getOrNull(result.selectedFixtureIndex)
  if (activeFixture != null) {
    Column(
      verticalArrangement = Arrangement.spacedBy(5.dp),
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(Color(0xFF0E1B2A))
        .border(
          width = 1.dp,
          color = if (activeFixture.isLiveNow) TurboLiveRed.copy(alpha = 0.8f) else TurboCyan.copy(alpha = 0.45f),
          shape = RoundedCornerShape(12.dp),
        )
        .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (activeFixture.isLiveNow) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(5.dp))
              .background(TurboLiveRed)
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("LIVE", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
          }
        } else {
          Icon(
            imageVector = Icons.Rounded.Schedule,
            contentDescription = null,
            tint = TurboCyanBright,
            modifier = Modifier.size(14.dp),
          )
        }
        Text(
          text = activeFixture.title + (activeFixture.scoreText?.let { " ($it)" } ?: ""),
          color = TurboTextPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = activeFixture.league.ifBlank { "Bóng đá quốc tế" },
          color = Color(0xFFFDE68A),
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = activeFixture.localKickoffDisplay(),
          color = if (activeFixture.isLiveNow) Color(0xFFFF8A80) else TurboCyanBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }

      if (activeFixture.tvStations.isNotEmpty()) {
        Text(
          text = "Đài quốc tế: ${activeFixture.tvStations.take(4).joinToString(", ")}",
          color = TurboTextSecondary,
          fontSize = 10.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (result.fixtures.size > 1) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          itemsIndexed(result.fixtures, key = { idx, f -> "${f.eventId}_$idx" }) { idx, f ->
            val sel = idx == result.selectedFixtureIndex
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (sel) TurboCyan else Color(0xFF142436))
                .clickable { onSelectFixtureIndex(idx) }
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text(
                text = "${f.title} (${f.localKickoffDisplay().substringBefore(" (")})",
                color = if (sel) TurboOnCyan else TurboTextSecondary,
                fontSize = 10.sp,
                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  } else if (!result.notice.isNullOrBlank()) {
    Text(
      text = result.notice,
      color = Color(0xFFFDE68A),
      fontSize = 11.sp,
    )
  }
}

@Composable
private fun MultiViewScanCtaButton(
  candidates: List<MatchedChannelCandidate>,
  onOpenMultiViewScan: (List<Channel>) -> Unit,
) {
  val scanCount = candidates.size.coerceAtMost(4)
  if (scanCount < 2) return
  val scanInt = remember { MutableInteractionSource() }
  val scanFocused by scanInt.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(11.dp))
      .background(
        Brush.horizontalGradient(
          colors = listOf(Color(0xFF0EA5E9), TurboCyan, Color(0xFF06B6D4)),
        ),
      )
      .border(if (scanFocused) 2.dp else 0.dp, Color.White, RoundedCornerShape(11.dp))
      .clickable(interactionSource = scanInt, indication = null) {
        onOpenMultiViewScan(candidates.take(4).map { it.channel })
      }
      .padding(horizontal = 10.dp, vertical = 9.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.GridView,
      contentDescription = null,
      tint = TurboOnCyan,
      modifier = Modifier.size(16.dp),
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = "Soi $scanCount kênh cùng lúc (Chia $scanCount MH)",
      color = TurboOnCyan,
      fontSize = 12.sp,
      fontWeight = FontWeight.ExtraBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CandidateChannelList(
  candidates: List<MatchedChannelCandidate>,
  onPlayChannel: (Channel) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (candidates.isEmpty()) {
    Box(
      modifier = modifier,
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "Không tìm thấy kênh thể thao phù hợp trong danh sách hiện tại.",
        color = TurboTextMuted,
        fontSize = 12.5.sp,
      )
    }
  } else {
    LazyColumn(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = modifier,
    ) {
      items(candidates, key = { it.channel.id }) { candidate ->
        CandidateChannelRow(
          candidate = candidate,
          onClick = { onPlayChannel(candidate.channel) },
        )
      }
    }
  }
}

@Composable
private fun CandidateChannelRow(
  candidate: MatchedChannelCandidate,
  onClick: () -> Unit,
) {
  val ch = candidate.channel
  val rowInt = remember { MutableInteractionSource() }
  val focused by rowInt.collectIsFocusedAsState()
  val isOnline = ch.healthStatus == ChannelHealth.ONLINE

  val badgeColor = when (candidate.reasonType) {
    MatchChannelReasonType.EPG_EXACT -> MatchLiveGreen
    MatchChannelReasonType.BROADCASTER_MATCH -> TurboCyanBright
    MatchChannelReasonType.CLUB_CHANNEL -> MatchGold
    MatchChannelReasonType.LEAGUE_RIGHTS -> Color(0xFF93C5FD)
    MatchChannelReasonType.SPORTS_FALLBACK -> TurboTextMuted
  }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .background(if (focused) Color(0xFF163547) else Color(0xFF0E1622))
      .border(
        width = if (focused) 1.6.dp else 1.dp,
        color = when {
          focused -> Color.White
          candidate.reasonType == MatchChannelReasonType.EPG_EXACT -> MatchLiveGreen.copy(alpha = 0.7f)
          isOnline -> MatchLiveGreen.copy(alpha = 0.4f)
          else -> Color(0xFF1D2C3E)
        },
        shape = RoundedCornerShape(10.dp),
      )
      .clickable(interactionSource = rowInt, indication = null, onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 6.dp),
  ) {
    Box {
      ChannelLogoTile(
        channel = ch,
        isSelected = false,
        width = 42.dp,
        height = 34.dp,
      )
      if (isOnline) {
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(2.dp)
            .size(7.dp)
            .clip(CircleShape)
            .background(MatchLiveGreen)
            .border(1.dp, Color(0xFF0B141D), CircleShape),
        )
      }
    }

    Column(modifier = Modifier.weight(1f)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (ch.isFavorite) {
          Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = MatchFavPink,
            modifier = Modifier.size(11.dp),
          )
        }
        Text(
          text = ch.name,
          color = if (focused) TurboCyanBright else TurboTextPrimary,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = candidate.reasonLabel,
        color = badgeColor,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    Box(
      modifier = Modifier
        .size(26.dp)
        .clip(CircleShape)
        .background(if (focused) TurboCyan else Color(0xFF162738)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.PlayArrow,
        contentDescription = "Phát kênh",
        tint = if (focused) TurboOnCyan else TurboCyanBright,
        modifier = Modifier.size(16.dp),
      )
    }
  }
}
