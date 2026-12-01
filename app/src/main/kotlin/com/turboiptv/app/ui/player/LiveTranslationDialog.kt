package com.turboiptv.app.ui.player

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.turboiptv.app.model.LiveTranslationState
import com.turboiptv.app.model.SourceLanguage
import com.turboiptv.app.model.TargetLanguage
import com.turboiptv.app.model.TranslationEngine
import com.turboiptv.app.model.TranslationInputMode
import com.turboiptv.app.model.TranslationSettings
import com.turboiptv.app.ui.components.TurboSwitch
import com.turboiptv.app.ui.components.neonCyanGlow
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboDivider
import com.turboiptv.app.ui.theme.TurboOnCyan
import com.turboiptv.app.ui.theme.TurboSurfaceCard
import com.turboiptv.app.ui.theme.TurboSurfaceCardSelected
import com.turboiptv.app.ui.theme.TurboSurfaceElevated
import com.turboiptv.app.ui.theme.TurboTextMuted
import com.turboiptv.app.ui.theme.TurboTextPrimary
import com.turboiptv.app.ui.theme.TurboTextSecondary
import kotlinx.coroutines.delay

@Composable
fun LiveTranslationDialog(
  settings: TranslationSettings,
  state: LiveTranslationState,
  onUpdateSettings: ((TranslationSettings) -> TranslationSettings) -> Unit,
  onRequestMicPermission: () -> Unit,
  onTestTranslation: () -> Unit,
  onDismiss: () -> Unit,
) {
  val initialFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    delay(60L)
    runCatching { initialFocus.requestFocus() }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    val cardShape = RoundedCornerShape(18.dp)
    Column(
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .widthIn(max = 560.dp)
        .heightIn(max = 640.dp)
        .neonCyanGlow(cornerRadius = 18.dp, alpha = 0.25f, spread = 8.dp)
        .clip(cardShape)
        .background(Color(0xFA0B121C))
        .border(1.2.dp, TurboCyan.copy(alpha = 0.6f), cardShape)
        .padding(16.dp),
    ) {
      // Top Title Bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF122C3A))
            .border(1.dp, TurboCyanBright.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Translate,
            contentDescription = null,
            tint = TurboCyanBright,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(Modifier.width(10.dp))
        val targetDisplay = if (settings.targetLanguage == TargetLanguage.AUTO) {
          "VN→Anh / Ngoại→Việt"
        } else {
          settings.targetLanguage.label
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Dịch thuật trực tiếp",
            color = TurboTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$targetDisplay • Không dùng Micro",
            color = TurboTextSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val closeInt = remember { MutableInteractionSource() }
        val closeFocused by closeInt.collectIsFocusedAsState()
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (closeFocused) TurboCyan else TurboSurfaceElevated)
            .border(
              width = if (closeFocused) 2.dp else 1.dp,
              color = if (closeFocused) Color.White else Color(0xFF283748),
              shape = CircleShape,
            )
            .clickable(interactionSource = closeInt, indication = null, onClick = onDismiss),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Đóng",
            tint = if (closeFocused) TurboOnCyan else TurboTextSecondary,
            modifier = Modifier.size(17.dp),
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      // Scrollable body
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f, fill = false)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(11.dp),
      ) {
        // Live status + optional Mic permission CTA
        val statusText = when {
          state.statusMessage.isNotBlank() -> state.statusMessage
          settings.enabled -> if (settings.targetLanguage == TargetLanguage.AUTO) {
            "Đang bật tự động: Kênh VN → Tiếng Anh • Kênh ngoại → Tiếng Việt"
          } else {
            "Đang hoạt động (${settings.sourceLanguage.label} → ${settings.targetLanguage.label})"
          }
          else -> "Đang tắt • Bật công tắc để dịch tự động (VN→Anh / Ngoại→Việt)"
        }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (settings.enabled) Color(0xFF0E232E) else Color(0xFF101722))
            .border(
              1.dp,
              if (state.needsMicPermission) Color(0xFFF59E0B) else if (settings.enabled) TurboCyan.copy(alpha = 0.5f) else Color(0xFF202D3E),
              RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
          verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(
              imageVector = if (state.isSpeaking) Icons.Rounded.RecordVoiceOver else Icons.Rounded.Translate,
              contentDescription = null,
              tint = if (state.needsMicPermission) Color(0xFFFBBF24) else TurboCyanBright,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = statusText,
              color = if (state.needsMicPermission) Color(0xFFFDE68A) else TurboTextPrimary,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
            )
          }

          if (state.needsMicPermission) {
            val micBtnInt = remember { MutableInteractionSource() }
            val micBtnFocused by micBtnInt.collectIsFocusedAsState()
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (micBtnFocused) Color(0xFFFBBF24) else Color(0xFF2D210B))
                .border(
                  width = if (micBtnFocused) 2.dp else 1.dp,
                  color = if (micBtnFocused) Color.White else Color(0xFFF59E0B),
                  shape = RoundedCornerShape(10.dp),
                )
                .clickable(interactionSource = micBtnInt, indication = null, onClick = onRequestMicPermission)
                .padding(vertical = 8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (micBtnFocused) Color.Black else Color(0xFFFBBF24),
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "Cấp quyền xử lý âm thanh luồng video",
                color = if (micBtnFocused) Color.Black else Color(0xFFFDE68A),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        // Quick 1-Tap AI Engine Selector right at top (zero scroll needed!)
        Row(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          val engineButtons = listOf(
            Triple(TranslationEngine.STANDARD, "Miễn phí", "Tiêu chuẩn"),
            Triple(TranslationEngine.GEMINI_LIVE, "Gemini (A)", "Live Audio"),
            Triple(TranslationEngine.GROQ_WHISPER, "Groq (B)", "Whisper+AI"),
          )
          engineButtons.forEach { (eng, title, sub) ->
            val selected = settings.engine == eng
            val btnInt = remember { MutableInteractionSource() }
            val focused by btnInt.collectIsFocusedAsState()
            val shape = RoundedCornerShape(12.dp)
            val activeAccent = when (eng) {
              TranslationEngine.STANDARD -> TurboCyan
              TranslationEngine.GEMINI_LIVE -> Color(0xFF60A5FA)
              TranslationEngine.GROQ_WHISPER -> Color(0xFFFB923C)
            }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(
                  when {
                    selected -> activeAccent.copy(alpha = 0.22f)
                    focused -> TurboSurfaceCardSelected
                    else -> TurboSurfaceElevated
                  },
                )
                .border(
                  width = if (focused) 2.dp else if (selected) 1.5.dp else 1.dp,
                  color = if (focused) Color.White else if (selected) activeAccent else Color(0xFF28374A),
                  shape = shape,
                )
                .clickable(interactionSource = btnInt, indication = null) {
                  onUpdateSettings { it.copy(engine = eng) }
                }
                .padding(horizontal = 4.dp, vertical = 8.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (eng != TranslationEngine.STANDARD) {
                  Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = if (selected || focused) activeAccent else TurboTextSecondary,
                    modifier = Modifier.size(12.dp),
                  )
                }
                Text(
                  text = title,
                  color = if (selected || focused) Color.White else TurboTextPrimary,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Text(
                text = sub,
                color = if (selected) activeAccent else TurboTextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }

        // Inline API Key & AI Options panel shown immediately when Gemini Live (A) or Groq Whisper (B) is active
        if (settings.engine == TranslationEngine.GEMINI_LIVE) {
          var showGeminiKey by remember { mutableStateOf(false) }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(Color(0xFF0E1B2B))
              .border(1.dp, Color(0xFF284872), RoundedCornerShape(14.dp))
              .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xFF93C5FD), modifier = Modifier.size(15.dp))
              Text(
                text = "Gemini API Key (Phương án A • aistudio.google.com)",
                color = Color(0xFFBFDBFE),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedTextField(
              value = settings.geminiApiKey,
              onValueChange = { key -> onUpdateSettings { it.copy(geminiApiKey = key.trim()) } },
              placeholder = { Text("Dán Gemini API Key (AIza...)", color = TurboTextMuted, fontSize = 12.5.sp) },
              singleLine = true,
              visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                val eyeInt = remember { MutableInteractionSource() }
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = eyeInt, indication = null) { showGeminiKey = !showGeminiKey },
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Hiện/ẩn khóa",
                    tint = TurboTextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TurboCyanBright,
                unfocusedBorderColor = Color(0xFF2D4561),
                focusedTextColor = TurboTextPrimary,
                unfocusedTextColor = TurboTextPrimary,
                cursorColor = TurboCyanBright,
                focusedContainerColor = Color(0xFF09121E),
                unfocusedContainerColor = Color(0xFF09121E),
              ),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            )
            TranslationToggleItem(
              title = "Giọng lồng tiếng AI tự nhiên (Gemini Native)",
              subtitle = "Phát trực tiếp giọng nói AI 24kHz của Gemini thay cho giọng TTS mặc định",
              checked = settings.geminiNativeVoice,
              onCheckedChange = { useNative -> onUpdateSettings { it.copy(geminiNativeVoice = useNative) } },
            )
          }
        } else if (settings.engine == TranslationEngine.GROQ_WHISPER) {
          var showGroqKey by remember { mutableStateOf(false) }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(Color(0xFF1A1510))
              .border(1.dp, Color(0xFF5A3B1E), RoundedCornerShape(14.dp))
              .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xFFFDBA74), modifier = Modifier.size(15.dp))
              Text(
                text = "Groq API Key (Phương án B • console.groq.com)",
                color = Color(0xFFFED7AA),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            OutlinedTextField(
              value = settings.groqApiKey,
              onValueChange = { key -> onUpdateSettings { it.copy(groqApiKey = key.trim()) } },
              placeholder = { Text("Dán Groq API Key (gsk_...)", color = TurboTextMuted, fontSize = 12.5.sp) },
              singleLine = true,
              visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                val eyeInt = remember { MutableInteractionSource() }
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = eyeInt, indication = null) { showGroqKey = !showGroqKey },
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = if (showGroqKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Hiện/ẩn khóa",
                    tint = TurboTextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFFFDBA74),
                unfocusedBorderColor = Color(0xFF4D3620),
                focusedTextColor = TurboTextPrimary,
                unfocusedTextColor = TurboTextPrimary,
                cursorColor = Color(0xFFFDBA74),
                focusedContainerColor = Color(0xFF120E0A),
                unfocusedContainerColor = Color(0xFF120E0A),
              ),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              text = "Whisper Large V3 Turbo + Llama 3.1 8B Instant trực tiếp từ luồng tiếng video (hỗ trợ mọi Android 7–16).",
              color = TurboTextMuted,
              fontSize = 11.sp,
            )
          }
        }

        // Master Enable Toggle (initial TV Remote focus)
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1F2D3E), RoundedCornerShape(14.dp)),
        ) {
          TranslationToggleItem(
            title = "Bật dịch thuật trực tiếp",
            subtitle = if (settings.targetLanguage == TargetLanguage.AUTO) {
              "Kênh Việt Nam → Tiếng Anh • Kênh nước ngoài → Tiếng Việt"
            } else {
              "Tự động dịch từ ${settings.sourceLanguage.label} sang ${settings.targetLanguage.label}"
            },
            checked = settings.enabled,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(enabled = enabled) } },
            modifier = Modifier.focusRequester(initialFocus),
          )
          HorizontalDivider(color = TurboDivider, modifier = Modifier.padding(horizontal = 12.dp))
          TranslationToggleItem(
            title = if (settings.targetLanguage == TargetLanguage.AUTO) "Dịch chữ (Phụ đề trực tiếp)" else "Dịch chữ (Phụ đề ${settings.targetLanguage.label})",
            subtitle = "Hiển thị dòng chữ dịch gọn trong khung hình, không đóng khung",
            checked = settings.showTranslatedSubtitles,
            onCheckedChange = { show -> onUpdateSettings { it.copy(showTranslatedSubtitles = show) } },
          )
          HorizontalDivider(color = TurboDivider, modifier = Modifier.padding(horizontal = 12.dp))
          TranslationToggleItem(
            title = if (settings.targetLanguage == TargetLanguage.AUTO) "Dịch lời nói (Thuyết minh tự động)" else "Dịch lời nói (Thuyết minh ${settings.targetLanguage.label})",
            subtitle = "Đọc bản dịch bằng giọng nói theo thời gian thực",
            checked = settings.speakVietnameseVoice,
            onCheckedChange = { speak -> onUpdateSettings { it.copy(speakVietnameseVoice = speak) } },
          )
          HorizontalDivider(color = TurboDivider, modifier = Modifier.padding(horizontal = 12.dp))
          TranslationToggleItem(
            title = "Giảm âm gốc khi thuyết minh",
            subtitle = "Tự hạ nhỏ tiếng kênh gốc để nghe rõ giọng đọc thuyết minh",
            checked = settings.duckOriginalAudio,
            onCheckedChange = { duck -> onUpdateSettings { it.copy(duckOriginalAudio = duck) } },
          )
        }

        // Source Language Selector
        Text(
          text = "NGÔN NGỮ KÊNH GỐC (ĐẦU VÀO)",
          color = TurboCyanBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
        )
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
        ) {
          items(SourceLanguage.entries, key = { it.name }) { lang ->
            val selected = settings.sourceLanguage == lang
            val chipInt = remember { MutableInteractionSource() }
            val focused by chipInt.collectIsFocusedAsState()
            val shape = RoundedCornerShape(16.dp)
            Box(
              modifier = Modifier
                .clip(shape)
                .background(
                  when {
                    selected -> TurboCyan
                    focused -> TurboSurfaceCardSelected
                    else -> TurboSurfaceElevated
                  },
                )
                .border(
                  width = if (focused) 2.dp else 1.dp,
                  color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF28374A),
                  shape = shape,
                )
                .clickable(interactionSource = chipInt, indication = null) {
                  onUpdateSettings { it.copy(sourceLanguage = lang) }
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
              Text(
                text = lang.label,
                color = if (selected) TurboOnCyan else if (focused) TurboCyanBright else TurboTextPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }

        // Target Output Language Selector (Applies to BOTH Subtitle Text & Voiceover)
        Text(
          text = "DỊCH SANG NGÔN NGỮ (PHỤ ĐỀ CHỮ & LỜI NÓI)",
          color = TurboCyanBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
        )
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
        ) {
          items(TargetLanguage.entries, key = { it.name }) { lang ->
            val selected = settings.targetLanguage == lang
            val chipInt = remember { MutableInteractionSource() }
            val focused by chipInt.collectIsFocusedAsState()
            val shape = RoundedCornerShape(16.dp)
            Box(
              modifier = Modifier
                .clip(shape)
                .background(
                  when {
                    selected -> TurboCyan
                    focused -> TurboSurfaceCardSelected
                    else -> TurboSurfaceElevated
                  },
                )
                .border(
                  width = if (focused) 2.dp else 1.dp,
                  color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF28374A),
                  shape = shape,
                )
                .clickable(interactionSource = chipInt, indication = null) {
                  onUpdateSettings { it.copy(targetLanguage = lang) }
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
              Text(
                text = lang.label,
                color = if (selected) TurboOnCyan else if (focused) TurboCyanBright else TurboTextPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
              )
            }
          }
        }

        // Speech Speed Selector
        Text(
          text = "TỐC ĐỘ GIỌNG ĐỌC THUYẾT MINH",
          color = TurboCyanBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
        )
        val rates = listOf(0.9f to "0.9x", 1.0f to "1.0x", 1.15f to "1.15x", 1.3f to "1.3x", 1.5f to "1.5x")
        Row(
          horizontalArrangement = Arrangement.spacedBy(7.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          rates.forEach { (rateVal, rateLabel) ->
            val selected = kotlin.math.abs(settings.speechRate - rateVal) < 0.04f
            val rateInt = remember { MutableInteractionSource() }
            val focused by rateInt.collectIsFocusedAsState()
            val shape = RoundedCornerShape(12.dp)
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(if (selected) TurboCyan else if (focused) TurboSurfaceCardSelected else TurboSurfaceElevated)
                .border(
                  width = if (focused) 2.dp else 1.dp,
                  color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF28374A),
                  shape = shape,
                )
                .clickable(interactionSource = rateInt, indication = null) {
                  onUpdateSettings { it.copy(speechRate = rateVal) }
                }
                .padding(vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = rateLabel,
                color = if (selected) TurboOnCyan else if (focused) TurboCyanBright else TurboTextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }

        // Audio / Subtitle Source Input Mode (100% Direct Video Stream — ZERO Microphone!)
        Text(
          text = "NGUỒN DỊCH TỪ LUỒNG VIDEO (KHÔNG DÙNG MICRO)",
          color = TurboCyanBright,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.6.sp,
        )
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TurboSurfaceCard)
            .border(1.dp, Color(0xFF1F2D3E), RoundedCornerShape(14.dp)),
        ) {
          val selectableModes = TranslationInputMode.userSelectable
          val effectiveSelectedMode = if (settings.inputMode == TranslationInputMode.MICROPHONE) {
            TranslationInputMode.DIRECT_AUDIO
          } else {
            settings.inputMode
          }
          selectableModes.forEachIndexed { idx, mode ->
            val selected = effectiveSelectedMode == mode
            val rowInt = remember { MutableInteractionSource() }
            val focused by rowInt.collectIsFocusedAsState()
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .fillMaxWidth()
                .background(if (focused) Color(0xFF173444) else if (selected) Color(0xFF0E212B) else Color.Transparent)
                .border(
                  width = if (focused) 1.5.dp else 0.dp,
                  color = if (focused) Color.White else Color.Transparent,
                )
                .clickable(interactionSource = rowInt, indication = null) {
                  onUpdateSettings { it.copy(inputMode = mode) }
                }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = mode.label,
                  color = if (selected || focused) TurboCyanBright else TurboTextPrimary,
                  fontSize = 13.sp,
                  fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                )
                Text(
                  text = mode.subtitle,
                  color = TurboTextMuted,
                  fontSize = 11.sp,
                  maxLines = 2,
                )
              }
              if (selected) {
                Spacer(Modifier.width(8.dp))
                Box(
                  modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(TurboCyanBright),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Đang chọn",
                    tint = TurboOnCyan,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
            if (idx < selectableModes.lastIndex) {
              HorizontalDivider(color = TurboDivider, modifier = Modifier.padding(horizontal = 12.dp))
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))

      // Bottom Footer Action Row: Test Demo + Close
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val testInt = remember { MutableInteractionSource() }
        val testFocused by testInt.collectIsFocusedAsState()
        val testShape = RoundedCornerShape(14.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .weight(1f)
            .height(42.dp)
            .clip(testShape)
            .background(if (testFocused) Color(0xFF193C4C) else Color(0xFF10202C))
            .border(
              width = if (testFocused) 2.dp else 1.dp,
              color = if (testFocused) Color.White else TurboCyan.copy(alpha = 0.65f),
              shape = testShape,
            )
            .clickable(interactionSource = testInt, indication = null, onClick = onTestTranslation)
            .padding(horizontal = 10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = TurboCyanBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text(
            text = if (settings.engine == TranslationEngine.STANDARD) "Thử dịch mẫu" else "Thử dịch AI",
            color = TurboCyanBright,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val doneInt = remember { MutableInteractionSource() }
        val doneFocused by doneInt.collectIsFocusedAsState()
        val doneShape = RoundedCornerShape(14.dp)
        Box(
          modifier = Modifier
            .width(108.dp)
            .height(42.dp)
            .clip(doneShape)
            .background(Brush.horizontalGradient(listOf(TurboCyanBright, TurboCyan)))
            .border(if (doneFocused) 2.2.dp else 0.dp, Color.White, doneShape)
            .clickable(interactionSource = doneInt, indication = null, onClick = onDismiss),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Xong",
            color = TurboOnCyan,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}

@Composable
private fun TranslationToggleItem(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
    modifier = modifier
      .fillMaxWidth()
      .background(if (focused) Color(0xFF173444) else Color.Transparent)
      .border(
        width = if (focused) 1.5.dp else 0.dp,
        color = if (focused) Color.White else Color.Transparent,
      )
      .clickable(interactionSource = interaction, indication = null) { onCheckedChange(!checked) }
      .padding(horizontal = 13.dp, vertical = 10.dp),
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(end = 10.dp),
    ) {
      Text(
        text = title,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = subtitle,
        color = TurboTextMuted,
        fontSize = 11.sp,
        maxLines = 2,
      )
    }
    TurboSwitch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      interactive = false,
    )
  }
}
