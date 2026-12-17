package com.example.howapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.howapp.R
import com.example.howapp.ui.theme.CyanEnergy

private val GnaviSheetBg = Color(0xFF202227)
private val GnaviBlue = Color(0xFF3B82F6)
private val MiOrange = Color(0xFFFF5A24)
private val MockPhoneBg = Color(0xFFF6F7F9)
private val MockSkeleton = Color(0xFFDDE1E7)

/**
 * Hộp thoại hướng dẫn 5 bước trích xuất tệp `wearablelog` từ Mi Fitness (kiểu Gnavi),
 * giúp tự động lấy Auth Key (32 hex) & địa chỉ MAC Bluetooth của Mi Band 9 mà không cần gõ tay.
 */
@Composable
fun GnaviGuideDialog(
    initialStep: Int = 1,
    miFitnessInstalled: Boolean,
    onDismiss: () -> Unit,
    onOpenMiFitness: () -> Unit,
    onPickLogFile: () -> Unit
) {
    var currentStep by rememberSaveable { mutableIntStateOf(initialStep.coerceIn(1, 5)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(24.dp),
            color = GnaviSheetBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header: Tiêu đề + nút đóng 48dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.gnavi_wizard_title),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.1f)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("gnavi_wizard_close")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Đóng hướng dẫn",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Thanh chọn nhanh bước 1..5
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (currentStep > 1) currentStep-- },
                        enabled = currentStep > 1,
                        modifier = Modifier.testTag("gnavi_wizard_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Bước trước",
                            tint = if (currentStep > 1) Color.White else Color.Gray
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (step in 1..5) {
                            val selected = step == currentStep
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) GnaviBlue else Color.White.copy(alpha = 0.12f))
                                    .clickable { currentStep = step }
                                    .testTag("gnavi_wizard_dot_$step"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = step.toString(),
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { if (currentStep < 5) currentStep++ },
                        enabled = currentStep < 5,
                        modifier = Modifier.testTag("gnavi_wizard_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Bước tiếp theo",
                            tint = if (currentStep < 5) Color.White else Color.Gray
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Khung minh họa màn hình điện thoại giống Mi Fitness / Download
                MockPhonePreview(step = currentStep)

                Spacer(Modifier.height(14.dp))

                // Mô tả bước hiện tại
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(GnaviBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = currentStep.toString(),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stepDescription(currentStep),
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 19.sp
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Hai nút hành động đáy giống Gnavi
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentStep < 5) {
                        TextButton(
                            onClick = { currentStep = 5 },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_wizard_saved_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.gnavi_wizard_saved_log),
                                color = GnaviBlue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = onOpenMiFitness,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_wizard_open_mifit_btn")
                        ) {
                            Text(
                                text = if (miFitnessInstalled) stringResource(R.string.gnavi_btn_open_mi_fitness)
                                else "Cài Mi Fitness",
                                color = GnaviBlue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onOpenMiFitness,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_wizard_open_mifit_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.gnavi_btn_open_mi_fitness),
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onPickLogFile,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gnavi_wizard_pick_log_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = GnaviBlue)
                        ) {
                            Text(
                                text = stringResource(R.string.gnavi_wizard_pick_log),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun stepDescription(step: Int): String = when (step) {
    1 -> "Mở Mi Fitness → chọn tab Hồ sơ ở góc dưới bên phải"
    2 -> "Kéo xuống và chọn Giới thiệu ứng dụng này"
    3 -> "Chạm nhanh vào logo Mi Fitness khoảng 6 lần"
    4 -> "Bấm OK để lưu nhật ký vào Download/wearablelog"
    else -> "Chọn tệp nhật ký (*log.zip) mới nhất để tự trích xuất Auth Key & MAC"
}

@Composable
private fun MockPhonePreview(step: Int) {
    val bgColor = if (step == 4) Color(0xFFBDC0C7) else MockPhoneBg
    Surface(
        modifier = Modifier
            .width(248.dp)
            .height(312.dp),
        shape = RoundedCornerShape(26.dp),
        color = bgColor,
        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Fake status bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("9:41", color = Color(0xFF1E293B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Box(
                    Modifier
                        .width(20.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF1E293B))
                )
            }

            Spacer(Modifier.height(6.dp))

            when (step) {
                1 -> Step1ProfileTabPreview(Modifier.weight(1f))
                2 -> Step2AboutItemPreview(Modifier.weight(1f))
                3 -> Step3TapLogo6xPreview(Modifier.weight(1f))
                4 -> Step4SaveDialogPreview(Modifier.weight(1f))
                else -> Step5WearableLogPreview(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Step1ProfileTabPreview(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(MockSkeleton))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.width(86.dp).height(8.dp).clip(CircleShape).background(MockSkeleton))
                Box(Modifier.width(116.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                repeat(5) { idx ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    when (idx) {
                                        0 -> GnaviBlue
                                        1 -> Color(0xFF8B5CF6)
                                        2 -> Color(0xFF14B8A6)
                                        3 -> Color(0xFF22C55E)
                                        else -> Color(0xFFF59E0B)
                                    }
                                )
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(110.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(MockSkeleton))
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(2.dp, GnaviBlue, RoundedCornerShape(10.dp))
                    .background(GnaviBlue.copy(alpha = 0.08f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = MiOrange, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(3.dp))
                Text("Hồ sơ", color = MiOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(2.dp))
                Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color(0xFF111827), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun Step2AboutItemPreview(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.SpaceBetween) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) { idx ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(14.dp).clip(CircleShape).background(
                                if (idx % 2 == 0) Color(0xFF22C55E) else Color(0xFF8B5CF6)
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(120.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(2.dp, GnaviBlue, RoundedCornerShape(10.dp))
                        .background(GnaviBlue.copy(alpha = 0.06f))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = CyanEnergy, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Giới thiệu ứng dụng này",
                        color = Color(0xFF111827),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color(0xFF111827), modifier = Modifier.size(15.dp))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { Box(Modifier.size(14.dp).clip(CircleShape).background(MockSkeleton)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Person, contentDescription = null, tint = MiOrange, modifier = Modifier.size(16.dp))
                Text("Hồ sơ", color = MiOrange, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Step3TapLogo6xPreview(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "← Giới thiệu ứng dụng này",
            color = Color(0xFF111827),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(2.dp, GnaviBlue, RoundedCornerShape(18.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(8.dp, MiOrange, CircleShape)
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(GnaviBlue)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("×6", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mi Fitness", color = Color(0xFF1E293B), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color(0xFF111827), modifier = Modifier.size(16.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(120.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
            Box(Modifier.width(156.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
            Box(Modifier.width(140.dp).height(6.dp).clip(CircleShape).background(MockSkeleton))
        }
    }
}

@Composable
private fun Step4SaveDialogPreview(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "← Giới thiệu ứng dụng này",
                color = Color(0xFF1F2937),
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).border(5.dp, MiOrange, CircleShape))
            }
            Text("Mi Fitness", color = Color(0xFF334155), fontSize = 10.sp)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tập tin nhật ký được chuyển đến /storage/emulated/0/Download/wearablelog",
                    color = Color(0xFF111827),
                    fontSize = 9.sp,
                    lineHeight = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF1F5F9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Hủy", color = Color(0xFF334155), fontSize = 10.sp)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(2.dp, GnaviBlue, RoundedCornerShape(14.dp))
                            .background(MiOrange),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("OK", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(2.dp))
                        Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Step5WearableLogPreview(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("wearablelog", color = Color(0xFF111827), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) {
                Box(Modifier.width(46.dp).height(10.dp).clip(CircleShape).background(MockSkeleton))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MockZipTile("1797359...log.zip", "Hôm qua", highlighted = false, modifier = Modifier.weight(1f))
            MockZipTile("1797445...log.zip", "Hôm nay", highlighted = false, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MockZipTile("1797532...log.zip", "Mới nhất", highlighted = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MockZipTile(
    fileName: String,
    timeLabel: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (highlighted) 2.dp else 1.dp,
                color = if (highlighted) GnaviBlue else Color(0xFFE2E8F0),
                shape = RoundedCornerShape(12.dp)
            )
            .background(Color.White)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Description,
            contentDescription = null,
            tint = if (highlighted) GnaviBlue else Color(0xFF475569),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = fileName,
            color = Color(0xFF334155),
            fontSize = 8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = timeLabel,
                color = if (highlighted) GnaviBlue else Color(0xFF94A3B8),
                fontSize = 8.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal
            )
            if (highlighted) {
                Spacer(Modifier.width(2.dp))
                Icon(Icons.Default.TouchApp, contentDescription = null, tint = Color(0xFF111827), modifier = Modifier.size(12.dp))
            }
        }
    }
}
