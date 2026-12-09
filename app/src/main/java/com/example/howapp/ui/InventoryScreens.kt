package com.example.howapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.data.map.EquipmentCatalog
import com.example.howapp.data.map.EquipmentDef
import com.example.howapp.data.map.EquipmentEntity
import com.example.howapp.data.map.EquipmentSlot
import com.example.howapp.data.map.PillDef
import com.example.howapp.data.map.PillEffectEntity
import com.example.howapp.ui.theme.*

// ============================== TRANG BỊ ==============================

@Composable
fun EquipmentSection(
    owned: List<EquipmentEntity>,
    linhThach: Int,
    onToggleEquip: (Long) -> Unit,
    onUpgrade: (Long) -> Unit,
    onOpenShop: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("TRANG BỊ", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Mỗi vị trí mang được một món. Cường hoá bằng Linh Thạch.",
                    color = Color.Gray, fontSize = 9.sp
                )
            }
            Button(
                onClick = onOpenShop,
                colors = ButtonDefaults.buttonColors(containerColor = GoldTien),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("BÁCH BẢO LÂU", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Bốn ô vị trí, luôn hiện đủ để thấy ngay chỗ nào còn trống.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EquipmentSlot.entries.forEach { slot ->
                val worn = owned.firstOrNull { it.equipped && it.slot == slot.name }
                SlotChip(slot, worn, Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(12.dp))

        if (owned.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🗡️", fontSize = 40.sp)
                    Text("Chưa có trang bị nào", color = Color.Gray, fontSize = 13.sp)
                    Text("Vào Bách Bảo Lâu để mua bằng Linh Thạch", color = Color.Gray, fontSize = 11.sp)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(owned, key = { it.uid }) { item ->
                    OwnedEquipmentRow(item, linhThach, onToggleEquip, onUpgrade)
                }
                item { Spacer(Modifier.height(90.dp)) }
            }
        }
    }
}

@Composable
private fun SlotChip(slot: EquipmentSlot, worn: EquipmentEntity?, modifier: Modifier = Modifier) {
    val def = worn?.def
    val accent = if (def != null) rarityColor(def.rarity) else Color.Gray
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = if (def != null) 0.12f else 0.04f))
            .border(1.dp, accent.copy(alpha = if (def != null) 0.5f else 0.15f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(slot.emoji, fontSize = 18.sp)
        Text(slot.displayName, color = Color.Gray, fontSize = 7.sp)
        Text(
            def?.displayName ?: "— trống —",
            color = if (def != null) Color.White else Color.DarkGray,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2
        )
        if (worn != null && worn.upgradeLevel > 0) {
            Text("+${worn.upgradeLevel}", color = GoldTien, fontSize = 9.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun OwnedEquipmentRow(
    item: EquipmentEntity,
    linhThach: Int,
    onToggleEquip: (Long) -> Unit,
    onUpgrade: (Long) -> Unit
) {
    val def = item.def ?: return
    val accent = rarityColor(def.rarity)
    val maxed = item.upgradeLevel >= EquipmentDef.MAX_UPGRADE_LEVEL
    val upgradeCost = def.upgradeCost(item.upgradeLevel)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (item.equipped) accent.copy(0.10f) else Color.White.copy(0.04f))
            .border(1.dp, accent.copy(if (item.equipped) 0.5f else 0.18f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).background(accent.copy(0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(def.slot.emoji, fontSize = 18.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(def.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (item.upgradeLevel > 0) {
                        Spacer(Modifier.width(4.dp))
                        Text("+${item.upgradeLevel}", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    }
                }
                Text(
                    def.bonusesAt(item.upgradeLevel).entries
                        .joinToString(" · ") { "+${"%.1f".format(it.value)} ${it.key}" },
                    color = accent, fontSize = 10.sp
                )
            }
            Switch(
                checked = item.equipped,
                onCheckedChange = { onToggleEquip(item.uid) },
                colors = SwitchDefaults.colors(checkedTrackColor = accent)
            )
        }

        Spacer(Modifier.height(8.dp))

        if (maxed) {
            Text("Đã cường hoá tới giới hạn", color = Color.Gray, fontSize = 10.sp)
        } else {
            val affordable = linhThach >= upgradeCost
            Button(
                onClick = { onUpgrade(item.uid) },
                enabled = affordable,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent.copy(0.8f),
                    disabledContainerColor = Color.White.copy(0.06f)
                ),
                modifier = Modifier.fillMaxWidth().height(36.dp)
            ) {
                Icon(
                    Icons.Default.ArrowUpward, null,
                    tint = if (affordable) Color.Black else Color.Gray,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "CƯỜNG HOÁ LÊN +${item.upgradeLevel + 1}  ·  💎 $upgradeCost",
                    color = if (affordable) Color.Black else Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================== BÁCH BẢO LÂU ==============================

@Composable
fun EquipmentShopDialog(
    linhThach: Int,
    playerLevel: Int,
    onBuy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgDark,
        confirmButton = { TextButton(onClick = onDismiss) { Text("RỜI ĐI", color = GoldTien) } },
        title = {
            Column {
                Text("BÁCH BẢO LÂU", color = GoldTien, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("💎 $linhThach Linh Thạch · Cảnh giới cấp $playerLevel", color = Color.Gray, fontSize = 10.sp)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EquipmentSlot.entries.forEach { slot ->
                    item(key = "header_${slot.name}") {
                        Text(
                            "${slot.emoji} ${slot.displayName}",
                            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(EquipmentCatalog.forSlot(slot), key = { it.id }) { def ->
                        ShopRow(def, linhThach, playerLevel, onBuy)
                    }
                }
            }
        }
    )
}

@Composable
private fun ShopRow(def: EquipmentDef, linhThach: Int, playerLevel: Int, onBuy: (String) -> Unit) {
    val accent = rarityColor(def.rarity)
    val levelLocked = playerLevel < def.requiredLevel
    val affordable = linhThach >= def.priceLinhThach
    val buyable = !levelLocked && affordable

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(if (buyable) 0.08f else 0.03f))
            .border(1.dp, accent.copy(if (buyable) 0.4f else 0.12f), RoundedCornerShape(10.dp))
            .clickable(enabled = buyable) { onBuy(def.id) }
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (levelLocked) {
                        Icon(Icons.Default.Lock, null, tint = Color.Gray, modifier = Modifier.size(11.dp))
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        def.displayName,
                        color = if (buyable) Color.White else Color.Gray,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    def.statBonuses.entries.joinToString(" · ") { "+${it.value.toInt()} ${it.key}" },
                    color = accent, fontSize = 9.sp
                )
                Text(def.loreText, color = Color.Gray, fontSize = 8.sp, maxLines = 2)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "💎 ${def.priceLinhThach}",
                    color = if (affordable) GoldTien else RedBlood,
                    fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                if (levelLocked) {
                    Text("cần cấp ${def.requiredLevel}", color = Color.Gray, fontSize = 8.sp)
                } else if (buyable) {
                    Text("chạm để mua", color = Color.Gray, fontSize = 8.sp)
                }
            }
        }
    }
}

// ============================== ĐAN DƯỢC & LÔ ĐỈNH ==============================

@Composable
fun PillSection(
    stockOf: (PillDef) -> Int,
    effects: PillEffectEntity,
    onOpenFurnace: () -> Unit,
    onConsume: (PillDef) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("ĐAN DƯỢC", color = GoldTien, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Dược lực dành cho lần hành động tới, dùng lúc nào cũng được.", color = Color.Gray, fontSize = 9.sp)
            }
            Button(
                onClick = onOpenFurnace,
                colors = ButtonDefaults.buttonColors(containerColor = GoldTien),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("LÔ ĐỈNH", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Dược lực đang chờ phát tác — hiện lên trên để biết đang có gì trong người.
        val active = buildList {
            if (effects.expBoostActive) add(PillDef.TU_KHI_DAN)
            if (effects.captureBoostActive) add(PillDef.NGUNG_THAN_DAN)
            if (effects.tribulationShieldActive) add(PillDef.PHA_CANH_DAN)
        }
        if (active.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(GreenLife.copy(0.10f))
                    .border(1.dp, GreenLife.copy(0.4f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Text("DƯỢC LỰC ĐANG CÓ", color = GreenLife, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                active.forEach {
                    Text("${it.emoji} ${it.displayName} — ${it.effectText}", color = Color.White, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(PillDef.entries) { pill ->
                val count = stockOf(pill)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(if (count > 0) 0.06f else 0.02f))
                        .border(1.dp, Color.White.copy(0.1f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(pill.emoji, fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            pill.displayName,
                            color = if (count > 0) Color.White else Color.Gray,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold
                        )
                        Text(pill.effectText, color = GoldTien, fontSize = 9.sp)
                        Text("Còn lại: $count", color = Color.Gray, fontSize = 9.sp)
                    }
                    Button(
                        onClick = { onConsume(pill) },
                        enabled = count > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PurpleQi,
                            disabledContainerColor = Color.White.copy(0.06f)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(
                            "DÙNG",
                            color = if (count > 0) Color.White else Color.Gray,
                            fontSize = 10.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(90.dp)) }
        }
    }
}

@Composable
fun FurnaceDialog(
    linhThach: Int,
    yeuDan: Int,
    playerLevel: Int,
    onCraft: (PillDef) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgDark,
        confirmButton = { TextButton(onClick = onDismiss) { Text("TẮT LÒ", color = GoldTien) } },
        title = {
            Column {
                Text("LÔ ĐỈNH", color = GoldTien, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("🔮 $yeuDan Yêu Đan · 💎 $linhThach Linh Thạch", color = Color.Gray, fontSize = 10.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillDef.entries.forEach { pill ->
                    val levelLocked = playerLevel < pill.requiredLevel
                    val enough = yeuDan >= pill.costYeuDan && linhThach >= pill.costLinhThach
                    val craftable = !levelLocked && enough

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(if (craftable) 0.07f else 0.03f))
                            .border(
                                1.dp,
                                (if (craftable) GoldTien else Color.White).copy(if (craftable) 0.4f else 0.1f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = craftable) { onCraft(pill) }
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pill.emoji, fontSize = 20.sp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (levelLocked) {
                                        Icon(Icons.Default.Lock, null, tint = Color.Gray, modifier = Modifier.size(11.dp))
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        pill.displayName,
                                        color = if (craftable) Color.White else Color.Gray,
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(pill.effectText, color = GoldTien, fontSize = 9.sp)
                                Text(pill.loreText, color = Color.Gray, fontSize = 8.sp, maxLines = 2)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "🔮 ${pill.costYeuDan}",
                                    color = if (yeuDan >= pill.costYeuDan) GoldTien else RedBlood,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "💎 ${pill.costLinhThach}",
                                    color = if (linhThach >= pill.costLinhThach) GoldTien else RedBlood,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold
                                )
                                if (levelLocked) {
                                    Text("cần cấp ${pill.requiredLevel}", color = Color.Gray, fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}
