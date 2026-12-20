package com.invxder.cesium

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import org.mozilla.geckoview.GeckoSession
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val session: GeckoSession,
    val title: String = "Cesium",
    val url: String = "",
    val isHome: Boolean = true,
    val isPrivate: Boolean = false
)

@Composable
fun TabsOverlay(
    visible: Boolean,
    strings: CesiumStrings,
    tabs: List<BrowserTab>,
    activeTabIndex: Int,
    hazeState: HazeState,
    ecoMode: Boolean,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onAddTab: () -> Unit,
    onAddPrivateTab: () -> Unit,
    onCloseAllTabs: () -> Unit,
    onDismiss: () -> Unit
) {
    val glassDarkTint = Color(0xFF0E1118).copy(alpha = 0.36f)
    val privatePurple = Color(0xFFA855F7)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 340, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f)),
        exit = fadeOut(tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.94f, animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(24.dp), isOnWebPage = false, ecoMode = ecoMode)
                        .background(if (!ecoMode) glassDarkTint else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = strings.tabsTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 9.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = tabs.size.toString(), color = Color.White.copy(alpha = 0.95f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
                        val isSelected = index == activeTabIndex
                        val cardBaseBg = when {
                            tab.isPrivate && ecoMode -> Color(0xFF1F1630)
                            tab.isPrivate -> Color(0xFF2E1065).copy(alpha = 0.52f)
                            ecoMode -> Color(0xFF141720)
                            else -> glassDarkTint
                        }
                        val cardBorderColor = when {
                            isSelected && tab.isPrivate -> privatePurple.copy(alpha = 0.85f)
                            isSelected -> Color.White.copy(alpha = 0.55f)
                            tab.isPrivate -> privatePurple.copy(alpha = 0.40f)
                            else -> Color.Transparent
                        }

                        val cardModifier = if (ecoMode) {
                            Modifier
                                .animateItem(fadeInSpec = tween(300), fadeOutSpec = tween(220), placementSpec = spring(dampingRatio = 0.9f, stiffness = 240f))
                                .height(155.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBaseBg)
                        } else {
                            Modifier
                                .animateItem(fadeInSpec = tween(300), fadeOutSpec = tween(220), placementSpec = spring(dampingRatio = 0.9f, stiffness = 240f))
                                .height(155.dp)
                                .hyperBlur(hazeState = hazeState, shape = RoundedCornerShape(24.dp), isOnWebPage = false, ecoMode = false)
                                .background(cardBaseBg)
                        }

                        Box(
                            modifier = cardModifier
                                .then(if (cardBorderColor != Color.Transparent) Modifier.border(1.2.dp, cardBorderColor, RoundedCornerShape(24.dp)) else Modifier)
                                .clickable { onSelectTab(index) }
                                .padding(14.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (tab.isPrivate) privatePurple.copy(alpha = 0.28f)
                                                    else if (isSelected) Color.White.copy(alpha = 0.18f)
                                                    else Color.White.copy(alpha = 0.08f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    tab.isPrivate -> Icons.Rounded.VisibilityOff
                                                    tab.isHome -> Icons.Rounded.Home
                                                    else -> Icons.Rounded.Public
                                                },
                                                contentDescription = null,
                                                tint = if (tab.isPrivate) Color(0xFFD8B4FE) else if (isSelected) Color.White else Color.White.copy(alpha = 0.75f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        if (tab.isPrivate) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(privatePurple.copy(alpha = 0.25f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Index",
                                                    color = Color(0xFFE9D5FF),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onCloseTab(index) }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Rounded.Close, "Close tab", tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                                    }
                                }
                                Column {
                                    val displayTitle = when {
                                        tab.isHome && tab.isPrivate -> strings.privateTabTitle
                                        tab.isHome -> "Cesium"
                                        else -> tab.title.ifBlank { tab.url }
                                    }
                                    Text(text = displayTitle, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (!tab.isHome && tab.url.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(text = tab.url.removePrefix("https://").removePrefix("http://"), color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 72.dp)
                        .height(54.dp)
                        .hyperBlur(hazeState = hazeState, shape = CircleShape, isOnWebPage = false, ecoMode = ecoMode)
                        .background(if (!ecoMode) glassDarkTint else Color.Transparent)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { onCloseAllTabs() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, strings.closeAllTabs, tint = Color(0xFFF87171), modifier = Modifier.size(19.dp))
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(privatePurple.copy(alpha = 0.26f))
                            .border(0.8.dp, privatePurple.copy(alpha = 0.55f), CircleShape)
                            .clickable { onAddPrivateTab() }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, null, tint = Color(0xFFE9D5FF), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(text = "Index", color = Color(0xFFF3E8FF), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable { onAddTab() }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = strings.newTab, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}