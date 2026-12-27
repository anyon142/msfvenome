package com.agy.devhub.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agy.devhub.UiKit

object MsfColors {
    var themeTick by mutableIntStateOf(0)
        private set

    fun notifyChanged() {
        themeTick++
    }

    val BgCanvas get() = run { themeTick; Color(UiKit.BG_CANVAS) }
    val BgBar get() = run { themeTick; Color(UiKit.BG_BAR) }
    val BgCard get() = run { themeTick; Color(UiKit.BG_CARD) }
    val BgCardAlt get() = run { themeTick; Color(UiKit.BG_CARD_ALT) }
    val Border get() = run { themeTick; Color(UiKit.BORDER) }
    val BorderStrong get() = run { themeTick; Color(UiKit.BORDER_STRONG) }
    val TextMain get() = run { themeTick; Color(UiKit.TEXT_MAIN) }
    val TextSub get() = run { themeTick; Color(UiKit.TEXT_SUB) }
    val Purple get() = run { themeTick; Color(UiKit.ACCENT_PURPLE) }
    val PurplePrimary get() = run { themeTick; Color(UiKit.ACCENT_BLUE) }
    val Teal get() = run { themeTick; Color(UiKit.ACCENT_GREEN) }
    val Orange get() = run { themeTick; Color(UiKit.ACCENT_ORANGE) }
    val Danger get() = run { themeTick; Color(UiKit.ACCENT_DANGER) }
}

@Composable
fun MsfComposeTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = MsfColors.PurplePrimary,
        secondary = MsfColors.Teal,
        tertiary = MsfColors.Purple,
        background = MsfColors.BgCanvas,
        surface = MsfColors.BgCard,
        surfaceVariant = MsfColors.BgCardAlt,
        onBackground = MsfColors.TextMain,
        onSurface = MsfColors.TextMain,
        onSurfaceVariant = MsfColors.TextSub,
        outline = MsfColors.Border
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun BentoIconBadge(icon: ImageVector, tint: Color, sizeDp: Int = 34) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MsfColors.BgCardAlt)
            .border(1.dp, MsfColors.Border, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size((sizeDp * 0.52f).dp)
        )
    }
}

@Composable
fun BentoActionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    buttonText: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, MsfColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BentoIconBadge(icon = icon, tint = iconTint, sizeDp = 32)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = MsfColors.TextMain,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = MsfColors.TextSub,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MsfColors.BgCardAlt)
                    .border(1.dp, MsfColors.BorderStrong.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = buttonText,
                    color = MsfColors.TextMain,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun BentoToggleCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val borderCol by animateColorAsState(
        targetValue = if (checked) iconTint.copy(alpha = 0.55f) else MsfColors.Border,
        animationSpec = tween(180),
        label = "border"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(16.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, borderCol)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BentoIconBadge(icon = icon, tint = if (checked) iconTint else MsfColors.TextSub, sizeDp = 30)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = MsfColors.TextMain,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = MsfColors.TextSub,
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() },
                modifier = Modifier.height(24.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = iconTint,
                    uncheckedThumbColor = MsfColors.TextSub,
                    uncheckedTrackColor = MsfColors.BgCardAlt,
                    uncheckedBorderColor = MsfColors.BorderStrong
                )
            )
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        color = MsfColors.TextMain.copy(alpha = 0.85f),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 14.dp, bottom = 8.dp, start = 2.dp)
    )
}

@Composable
fun StatusChip(icon: ImageVector, label: String, tint: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MsfColors.BgCardAlt)
            .border(1.dp, MsfColors.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = MsfColors.TextMain,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
