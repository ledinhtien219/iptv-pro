package com.turboiptv.app.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class StorageRoot(
  val label: String,
  val dir: File,
)

private fun hasFullStorageAccess(context: Context): Boolean {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    Environment.isExternalStorageManager()
  } else {
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
  }
}

private fun discoverStorageRoots(context: Context): List<StorageRoot> {
  val roots = mutableListOf<StorageRoot>()
  val primary = Environment.getExternalStorageDirectory()
  val downloads = File(primary, "Download")
  if (downloads.exists()) roots += StorageRoot("Download", downloads)
  val docs = File(primary, "Documents")
  if (docs.exists()) roots += StorageRoot("Documents", docs)
  if (primary.exists()) roots += StorageRoot("Bộ nhớ trong", primary)

  // Scan USB / external SD drives mounted on Android TV Boxes (/storage/<UUID>, /mnt/usb*, /mnt/media_rw/*)
  val usbCandidates = listOf(File("/storage"), File("/mnt"), File("/mnt/media_rw"))
  val seenPaths = roots.map { it.dir.absolutePath }.toMutableSet()
  usbCandidates.forEach { base ->
    base.listFiles()?.forEach { child ->
      val name = child.name
      if (child.isDirectory &&
        name !in setOf("emulated", "self", "sdcard", "runtime", "pass_through", "installer", "user", "asec", "obb", "expand", "vendor") &&
        child.canRead() &&
        seenPaths.add(child.absolutePath)
      ) {
        roots += StorageRoot("USB: $name", child)
      }
    }
  }

  // Always include app external folder (always accessible with zero permission needed!)
  context.getExternalFilesDir(null)?.let { appExt ->
    if (seenPaths.add(appExt.absolutePath)) {
      roots += StorageRoot("Thư mục App", appExt)
    }
  }
  return roots
}

private fun isM3uCandidate(file: File): Boolean {
  if (!file.isFile) return false
  val lower = file.name.lowercase()
  return lower.endsWith(".m3u") || lower.endsWith(".m3u8") || lower.endsWith(".txt")
}

private fun quickScanM3uFiles(roots: List<StorageRoot>): List<File> {
  val found = mutableListOf<File>()
  val visited = mutableSetOf<String>()

  fun walk(dir: File, depth: Int) {
    if (depth > 3 || found.size >= 80) return
    val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
    if (!visited.add(key)) return
    val children = runCatching { dir.listFiles() }.getOrNull() ?: return
    for (c in children) {
      if (c.name.startsWith(".")) continue
      if (c.isFile && isM3uCandidate(c)) {
        found += c
      } else if (c.isDirectory && c.name !in setOf("Android", "DCIM", "Pictures", "Movies", "Music", "Alarms", "Notifications", "Ringtones")) {
        walk(c, depth + 1)
      }
    }
  }

  roots.forEach { walk(it.dir, 0) }
  return found.sortedBy { it.name.lowercase() }
}

/**
 * Built-in Android Box / TV File Browser + Quick M3U Scanner + Paste/Path Importer.
 * Works natively on Android TV Boxes even when Android DocumentsUI is missing or broken!
 */
@Composable
fun ImportM3uBoxDialog(
  onDismiss: () -> Unit,
  onPickLocalFile: (filePath: String, replaceList: Boolean) -> Unit,
  onPasteM3uText: (content: String, name: String, replaceList: Boolean) -> Unit,
  onOpenSystemPicker: () -> Unit,
  onRequestLegacyPermission: () -> Unit,
) {
  val context = LocalContext.current
  var activeTab by remember { mutableIntStateOf(0) } // 0 = Duyệt Box/USB, 1 = Quét nhanh .M3U, 2 = Dán / Đường dẫn
  var replaceList by remember { mutableStateOf(false) }
  var refreshTick by remember { mutableIntStateOf(0) }

  val hasPermission = remember(refreshTick) { hasFullStorageAccess(context) }
  val roots = remember(refreshTick) { discoverStorageRoots(context) }
  var currentDir by remember(roots) { mutableStateOf(roots.firstOrNull()?.dir ?: Environment.getExternalStorageDirectory()) }

  var entries by remember { mutableStateOf<List<File>>(emptyList()) }
  var quickFiles by remember { mutableStateOf<List<File>>(emptyList()) }
  var isScanning by remember { mutableStateOf(false) }

  var manualPathOrText by remember { mutableStateOf("") }
  var manualName by remember { mutableStateOf("Danh sách M3U") }

  val firstItemFocus = remember { FocusRequester() }

  LaunchedEffect(currentDir, refreshTick, activeTab) {
    if (activeTab == 0) {
      entries = withContext(Dispatchers.IO) {
        val list = runCatching { currentDir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
        val dirs = list.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
        val files = list.filter { isM3uCandidate(it) }.sortedBy { it.name.lowercase() }
        dirs + files
      }
    } else if (activeTab == 1) {
      isScanning = true
      quickFiles = withContext(Dispatchers.IO) { quickScanM3uFiles(roots) }
      isScanning = false
    }
  }

  LaunchedEffect(Unit) {
    runCatching { firstItemFocus.requestFocus() }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .fillMaxHeight(0.86f)
        .clip(RoundedCornerShape(18.dp))
        .background(TurboSurfaceCard)
        .border(1.2.dp, TurboCyan.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Header
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Nhập tệp .M3U trên Box / Điện thoại",
            color = TurboTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Hỗ trợ bộ nhớ trong, USB Android Box, quét nhanh hoặc dán trực tiếp",
            color = TurboTextSecondary,
            fontSize = 11.5.sp,
          )
        }
        TextButton(onClick = onDismiss) {
          Text("Đóng", color = TurboCyanBright, fontWeight = FontWeight.Bold)
        }
      }

      // Mode Tabs
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        BoxTabButton(
          label = "Duyệt thư mục",
          icon = Icons.Rounded.FolderOpen,
          selected = activeTab == 0,
          onClick = { activeTab = 0 },
          modifier = Modifier
            .weight(1f)
            .focusRequester(firstItemFocus),
        )
        BoxTabButton(
          label = "Quét .M3U",
          icon = Icons.Rounded.Search,
          selected = activeTab == 1,
          onClick = { activeTab = 1 },
          modifier = Modifier.weight(1f),
        )
        BoxTabButton(
          label = "Dán / Đường dẫn",
          icon = Icons.Rounded.ContentPaste,
          selected = activeTab == 2,
          onClick = { activeTab = 2 },
          modifier = Modifier.weight(1f),
        )
      }

      // Permission Banner for Android Box / Phone if full storage access not yet granted
      if (!hasPermission && activeTab != 2) {
        val permInteraction = remember { MutableInteractionSource() }
        val permFocused by permInteraction.collectIsFocusedAsState()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF231B12))
            .border(
              width = if (permFocused) 2.dp else 1.dp,
              color = if (permFocused) TurboCyanBright else Color(0x99F59E0B),
              shape = RoundedCornerShape(12.dp),
            )
            .clickable(interactionSource = permInteraction, indication = null) {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                  val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                  }
                  context.startActivity(intent)
                }.onFailure {
                  runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                  }
                }
              } else {
                onRequestLegacyPermission()
              }
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Security,
            contentDescription = null,
            tint = Color(0xFFFBBF24),
            modifier = Modifier.size(20.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Bấm để cấp quyền đọc tệp trong Box / USB",
              color = Color(0xFFFDE68A),
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "Nếu danh sách tệp trống, hãy cấp quyền rồi bấm Làm mới",
              color = TurboTextSecondary,
              fontSize = 11.sp,
            )
          }
          Text(
            text = "Làm mới",
            color = TurboCyanBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable { refreshTick++ }
              .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      // Main Tab Content
      when (activeTab) {
        0 -> {
          // Quick Storage Root Pills (Download / Documents / Bộ nhớ trong / USB...)
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(roots, key = { it.dir.absolutePath }) { root ->
              val isCurrentRoot = currentDir.absolutePath == root.dir.absolutePath
              val interaction = remember { MutableInteractionSource() }
              val focused by interaction.collectIsFocusedAsState()
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                  .clip(RoundedCornerShape(14.dp))
                  .background(if (isCurrentRoot || focused) Color(0xFF14313F) else TurboSurfaceElevated)
                  .border(
                    width = if (focused) 1.8.dp else 1.dp,
                    color = if (isCurrentRoot || focused) TurboCyanBright else Color(0xFF263547),
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable(interactionSource = interaction, indication = null) {
                    currentDir = root.dir
                  }
                  .padding(horizontal = 11.dp, vertical = 6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SdStorage,
                  contentDescription = null,
                  tint = TurboCyanBright,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = root.label,
                  color = if (isCurrentRoot || focused) TurboCyanBright else TurboTextPrimary,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }

          // Current Path + Back Up Button
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(Color(0xFF0C121B))
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            val parent = currentDir.parentFile
            if (parent != null && parent.canRead()) {
              val backInt = remember { MutableInteractionSource() }
              val backFocused by backInt.collectIsFocusedAsState()
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (backFocused) TurboCyan else TurboSurfaceElevated)
                  .clickable(interactionSource = backInt, indication = null) { currentDir = parent }
                  .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = "Lên thư mục cha",
                  tint = if (backFocused) TurboOnCyan else TurboCyanBright,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  text = "Lùi",
                  color = if (backFocused) TurboOnCyan else TurboTextPrimary,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
            Text(
              text = currentDir.absolutePath,
              color = TurboTextSecondary,
              fontSize = 11.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }

          // Directory & File List
          if (entries.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Thư mục này không có tệp .m3u / .m3u8 nào.\nHãy chọn mục Download / USB bên trên hoặc chuyển tab Quét .M3U.",
                color = TurboTextSecondary,
                fontSize = 13.sp,
              )
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(6.dp),
              contentPadding = PaddingValues(vertical = 2.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              items(entries, key = { it.absolutePath }) { file ->
                FileBrowserRow(
                  file = file,
                  subtitle = if (file.isDirectory) "Thư mục" else "${(file.length() / 1024).coerceAtLeast(1)} KB • Bấm để nhập",
                  onClick = {
                    if (file.isDirectory) {
                      currentDir = file
                    } else {
                      onPickLocalFile(file.absolutePath, replaceList)
                    }
                  },
                )
              }
            }
          }
        }

        1 -> {
          if (isScanning) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Text("Đang quét tìm tệp .m3u / .m3u8 trong Box & USB...", color = TurboCyanBright, fontSize = 13.5.sp)
            }
          } else if (quickFiles.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Không tìm thấy tệp .m3u nào.\nHãy copy tệp vào thư mục Download hoặc USB, cấp quyền đọc tệp rồi thử lại.",
                color = TurboTextSecondary,
                fontSize = 13.sp,
              )
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            ) {
              items(quickFiles, key = { it.absolutePath }) { file ->
                FileBrowserRow(
                  file = file,
                  subtitle = file.parentFile?.absolutePath ?: file.absolutePath,
                  onClick = { onPickLocalFile(file.absolutePath, replaceList) },
                )
              }
            }
          }
        }

        2 -> {
          val tfColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TurboCyanBright,
            unfocusedBorderColor = Color(0xFF2B3B4E),
            focusedTextColor = TurboTextPrimary,
            unfocusedTextColor = TurboTextPrimary,
            focusedLabelColor = TurboCyanBright,
            unfocusedLabelColor = TurboTextSecondary,
            cursorColor = TurboCyanBright,
          )
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
          ) {
            OutlinedTextField(
              value = manualName,
              onValueChange = { manualName = it },
              label = { Text("Tên danh sách") },
              singleLine = true,
              colors = tfColors,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = manualPathOrText,
              onValueChange = { manualPathOrText = it },
              label = { Text("Đường dẫn tệp (/sdcard/Download/vie.m3u) hoặc dán nội dung #EXTM3U") },
              minLines = 4,
              maxLines = 8,
              colors = tfColors,
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
            val importInt = remember { MutableInteractionSource() }
            val importFocused by importInt.collectIsFocusedAsState()
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(if (manualPathOrText.isNotBlank()) TurboCyan else TurboSurfaceElevated)
                .border(
                  width = if (importFocused) 2.dp else 0.dp,
                  color = if (importFocused) Color.White else Color.Transparent,
                  shape = RoundedCornerShape(21.dp),
                )
                .clickable(
                  enabled = manualPathOrText.isNotBlank(),
                  interactionSource = importInt,
                  indication = null,
                ) {
                  val raw = manualPathOrText.trim()
                  if (raw.startsWith("/") && !raw.contains("\n")) {
                    onPickLocalFile(raw, replaceList)
                  } else {
                    onPasteM3uText(raw, manualName.trim().ifBlank { "Danh sách dán" }, replaceList)
                  }
                },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "Nhập ngay",
                color = if (manualPathOrText.isNotBlank()) TurboOnCyan else TurboTextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }

      HorizontalDivider(color = TurboDivider, thickness = 1.dp)

      // Bottom Footer: Replace checkbox + Optional System File Picker fallback
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        val cbInt = remember { MutableInteractionSource() }
        val cbFocused by cbInt.collectIsFocusedAsState()
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (cbFocused) TurboSurfaceCardSelected else Color.Transparent)
            .clickable(interactionSource = cbInt, indication = null) { replaceList = !replaceList }
            .padding(end = 8.dp),
        ) {
          Checkbox(
            checked = replaceList,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
              checkedColor = TurboCyan,
              uncheckedColor = TurboTextSecondary,
              checkmarkColor = TurboOnCyan,
            ),
          )
          Text(
            text = "Thay danh sách cũ",
            color = TurboTextSecondary,
            fontSize = 12.sp,
          )
        }

        val sysInt = remember { MutableInteractionSource() }
        val sysFocused by sysInt.collectIsFocusedAsState()
        Text(
          text = "Mở trình chọn hệ thống ▸",
          color = if (sysFocused) Color.White else TurboCyanBright,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (sysFocused) TurboCyan.copy(alpha = 0.25f) else Color.Transparent)
            .border(
              width = if (sysFocused) 1.dp else 0.dp,
              color = if (sysFocused) TurboCyanBright else Color.Transparent,
              shape = RoundedCornerShape(8.dp),
            )
            .clickable(interactionSource = sysInt, indication = null, onClick = onOpenSystemPicker)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun BoxTabButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(11.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier = modifier
      .height(38.dp)
      .clip(shape)
      .background(if (selected) TurboCyan else if (focused) TurboSurfaceCardSelected else TurboSurfaceElevated)
      .border(
        width = if (focused) 2.dp else 1.dp,
        color = if (focused) Color.White else if (selected) TurboCyanBright else Color(0xFF263547),
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) TurboOnCyan else TurboCyanBright,
      modifier = Modifier.size(16.dp),
    )
    Spacer(Modifier.width(5.dp))
    Text(
      text = label,
      color = if (selected) TurboOnCyan else TurboTextPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun FileBrowserRow(
  file: File,
  subtitle: String,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val focused by interaction.collectIsFocusedAsState()
  val shape = RoundedCornerShape(11.dp)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(if (focused) TurboSurfaceCardSelected else Color(0xFF0E1520))
      .border(
        width = if (focused) 2.dp else 0.8.dp,
        color = if (focused) TurboCyanBright else Color(0xFF1E2B3B),
        shape = shape,
      )
      .clickable(interactionSource = interaction, indication = null, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Icon(
      imageVector = if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
      contentDescription = null,
      tint = if (file.isDirectory) Color(0xFFFBBF24) else TurboCyanBright,
      modifier = Modifier.size(22.dp),
    )
    Spacer(Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = file.name,
        color = if (focused) TurboCyanBright else TurboTextPrimary,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        color = TurboTextSecondary,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
