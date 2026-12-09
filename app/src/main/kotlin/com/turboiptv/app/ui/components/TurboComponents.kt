package com.turboiptv.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.turboiptv.app.model.Channel
import com.turboiptv.app.ui.theme.TurboCyan
import com.turboiptv.app.ui.theme.TurboCyanBright
import com.turboiptv.app.ui.theme.TurboCyanGlow
import com.turboiptv.app.ui.theme.TurboSurfaceLogoBox
import com.turboiptv.app.ui.theme.TurboSwitchThumbOff
import com.turboiptv.app.ui.theme.TurboSwitchTrackOff

/**
 * Multi-layer soft neon glow border drawn behind a rounded rectangle (compatible across all Android API levels).
 */
fun Modifier.neonCyanGlow(
  cornerRadius: Dp,
  glowColor: Color = TurboCyanGlow,
  alpha: Float = 0.32f,
  spread: Dp = 8.dp,
): Modifier = composed {
  this.drawBehind {
    val baseRadius = cornerRadius.toPx()
    val spreadPx = spread.toPx()
    val steps = 4
    for (i in steps downTo 1) {
      val fraction = i.toFloat() / steps
      val expand = spreadPx * fraction
      val layerAlpha = (alpha / steps) * (1.25f - fraction * 0.65f)
      drawRoundRect(
        color = glowColor.copy(alpha = layerAlpha.coerceIn(0f, 1f)),
        topLeft = Offset(-expand, -expand),
        size = Size(size.width + expand * 2f, size.height + expand * 2f),
        cornerRadius = CornerRadius(baseRadius + expand * 0.6f, baseRadius + expand * 0.6f),
      )
    }
  }
}

/**
 * Glowing cyan lightning bolt logo matching TurboIPTV header.
 */
@Composable
fun TurboLightningLogo(
  modifier: Modifier = Modifier,
  size: Dp = 28.dp,
) {
  Canvas(modifier = modifier.size(size)) {
    val w = this.size.width
    val h = this.size.height

    // Soft radial neon aura behind the bolt
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          TurboCyanGlow.copy(alpha = 0.42f),
          TurboCyanGlow.copy(alpha = 0.0f),
        ),
        center = Offset(w * 0.5f, h * 0.52f),
        radius = w * 0.72f,
      ),
      radius = w * 0.72f,
      center = Offset(w * 0.5f, h * 0.52f),
    )

    val boltPath = Path().apply {
      moveTo(w * 0.58f, h * 0.06f)
      lineTo(w * 0.22f, h * 0.54f)
      lineTo(w * 0.49f, h * 0.54f)
      lineTo(w * 0.40f, h * 0.94f)
      lineTo(w * 0.79f, h * 0.44f)
      lineTo(w * 0.52f, h * 0.44f)
      close()
    }

    // Outer subtle stroke glow
    drawPath(
      path = boltPath,
      color = TurboCyanBright.copy(alpha = 0.45f),
      style = Stroke(width = w * 0.08f),
    )

    // Crisp bright cyan gradient fill
    drawPath(
      path = boltPath,
      brush = Brush.linearGradient(
        colors = listOf(Color(0xFF7CF6FF), TurboCyanBright, TurboCyan),
        start = Offset(w * 0.5f, 0f),
        end = Offset(w * 0.5f, h),
      ),
    )
  }
}

/**
 * Custom sleek toggle switch matching the Settings mockup.
 */
@Composable
fun TurboSwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  interactive: Boolean = true,
) {
  val trackColor by animateColorAsState(
    targetValue = if (checked) TurboCyan else TurboSwitchTrackOff,
    animationSpec = tween(180),
    label = "switch_track",
  )
  val thumbColor by animateColorAsState(
    targetValue = if (checked) Color.White else TurboSwitchThumbOff,
    animationSpec = tween(180),
    label = "switch_thumb",
  )
  val thumbOffset by animateDpAsState(
    targetValue = if (checked) 22.dp else 0.dp,
    animationSpec = tween(180),
    label = "switch_offset",
  )

  val interactionSource = remember { MutableInteractionSource() }

  Box(
    modifier = modifier
      .then(
        if (checked) {
          Modifier.neonCyanGlow(cornerRadius = 15.dp, alpha = 0.28f, spread = 5.dp)
        } else {
          Modifier
        },
      )
      .width(50.dp)
      .height(28.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(trackColor)
      .then(
        if (interactive) {
          Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = { onCheckedChange(!checked) },
          )
        } else {
          Modifier
        },
      )
      .padding(3.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Box(
      modifier = Modifier
        .offset(x = thumbOffset)
        .size(22.dp)
        .clip(CircleShape)
        .background(thumbColor),
    )
  }
}

/**
 * Channel logo box with Coil image support and rich styled fallback badges matching Vietnamese TV channels.
 */
@Composable
fun ChannelLogoTile(
  channel: Channel,
  isSelected: Boolean,
  modifier: Modifier = Modifier,
  width: androidx.compose.ui.unit.Dp = 58.dp,
  height: androidx.compose.ui.unit.Dp = 46.dp,
) {
  val context = LocalContext.current
  val shape = RoundedCornerShape(if (width < 46.dp) 7.dp else 10.dp)
  val borderColor = if (isSelected) TurboCyan.copy(alpha = 0.55f) else Color(0xFF243345)
  var imageFailed by remember(channel.logoUrl) { mutableStateOf(false) }

  Box(
    modifier = modifier
      .size(width = width, height = height)
      .clip(shape)
      .background(
        Brush.verticalGradient(
          colors = listOf(Color(0xFF1F2B3A), TurboSurfaceLogoBox),
        ),
      )
      .border(1.dp, borderColor, shape),
    contentAlignment = Alignment.Center,
  ) {
    if (!channel.logoUrl.isNullOrBlank() && !imageFailed) {
      val req = remember(channel.logoUrl) {
        ImageRequest.Builder(context)
          .data(channel.logoUrl)
          .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/130.0 Mobile Safari/537.36")
          .crossfade(true)
          .build()
      }
      AsyncImage(
        model = req,
        contentDescription = channel.name,
        contentScale = ContentScale.Fit,
        onError = { imageFailed = true },
        modifier = Modifier
          .fillMaxSize()
          .padding(if (width < 46.dp) 2.dp else 4.dp),
      )
    } else {
      StyledChannelLogoFallback(channel.logoCode)
    }
  }
}

@Composable
private fun StyledChannelLogoFallback(code: String) {
  val upper = code.uppercase()
  when {
    upper.startsWith("VTV") && upper.length >= 4 -> {
      val num = upper.removePrefix("VTV").take(2)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Text("V", color = Color(0xFFE53935), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Text("T", color = Color(0xFF43A047), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Text("V", color = Color(0xFF1E88E5), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Text(num, color = Color(0xFFFFCA28), fontSize = 14.sp, fontWeight = FontWeight.Black)
      }
    }

    upper == "K+SPORT" -> {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 3.dp),
      ) {
        Text("K+", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Box(
          modifier = Modifier
            .padding(start = 2.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF2E7D32))
            .padding(horizontal = 3.dp, vertical = 1.dp),
        ) {
          Text("SPORT 1", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
      }
    }

    upper.startsWith("HTV") -> {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Row {
          Text("H", color = Color(0xFFE53935), fontSize = 12.sp, fontWeight = FontWeight.Black)
          Text("T", color = Color(0xFF43A047), fontSize = 12.sp, fontWeight = FontWeight.Black)
          Text("V", color = Color(0xFF29B6F6), fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        val suffix = upper.removePrefix("HTV").ifBlank { "HD" }
        Text(suffix, color = Color(0xFFD5E1EE), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, lineHeight = 9.sp)
      }
    }

    upper == "VTC3" -> {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
          .size(width = 36.dp, height = 34.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(Color(0xFFEFF4F9)),
      ) {
        Text("VTC", color = Color(0xFF0E1B2B), fontSize = 8.5.sp, fontWeight = FontWeight.Black, lineHeight = 9.sp)
        Text("3", color = Color(0xFF0E1B2B), fontSize = 15.sp, fontWeight = FontWeight.Black, lineHeight = 15.sp)
      }
    }

    upper == "HBO" -> {
      Text("HBO", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
    }

    upper == "K+CINE" -> {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("K+", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        Box(
          modifier = Modifier
            .padding(start = 2.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFFC62828))
            .padding(horizontal = 3.dp, vertical = 1.dp),
        ) {
          Text("CINE", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    else -> {
      Text(
        text = upper.take(5),
        color = TurboCyanBright,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        maxLines = 1,
      )
    }
  }
}
