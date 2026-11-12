package com.example.athu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.athu.data.TotpAccount
import com.example.athu.ui.theme.*
import com.example.athu.util.TotpGenerator

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share

/**
 * Sleek stadium pill card for TOTP 2FA accounts matching the reference screenshot:
 * - Rounded pill shape (26.dp)
 * - Dynamic glowing timer ring around borders (Green -> Orange -> Red)
 * - Brand Avatar on the left
 * - Account name and issuer in center
 * - Chain Link / copy action icon on the right (or checkmark in selection mode)
 * - Tap to expand for large code display, 30s timer ring, share, edit, and delete
 * - Long-press to select for batch deletion
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountCard(
    account: TotpAccount,
    timeRemaining: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    var isExpanded by remember { mutableStateOf(false) }

    // Collapse if selection mode activates
    LaunchedEffect(isSelectionMode) {
        if (isSelectionMode) isExpanded = false
    }

    val currentCode = remember(account.secretKey, timeRemaining) {
        TotpGenerator.generateCode(account.secretKey)
    }

    // Dynamic light of ring that surrounds every TOTP card: starts Green (30-15s) -> Orange (14-6s) -> Red (5-0s)
    val targetRingColor = when {
        timeRemaining <= 5 -> Color(0xFFEF4444) // Warning Red
        timeRemaining <= 15 -> Color(0xFFF59E0B) // Radiant Orange
        else -> Color(0xFF10B981) // Crisp Emerald Green
    }

    val animatedRingColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = tween(400),
        label = "totpBorderRingColor"
    )

    val animatedTimerColor = animatedRingColor

    val animatedProgress by animateFloatAsState(
        targetValue = (timeRemaining / 30f).coerceIn(0f, 1f),
        animationSpec = tween(500),
        label = "timerProgress"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(26.dp))
            .combinedClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isSelectionMode) {
                        onToggleSelect()
                    } else {
                        isExpanded = !isExpanded
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${account.accountName} code is $currentCode, $timeRemaining seconds remaining"
            },
        shape = RoundedCornerShape(26.dp),
        color = if (isSelected) Color(0xFF2E151E) else FrostedPillBackground,
        border = if (isSelected) BorderStroke(2.dp, CherryRedPrimary) else BorderStroke(1.5.dp, animatedRingColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Main Stadium Pill Row (Matches reference screenshot)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Left: Brand Emblem
                val brandName = if (account.issuer.isNotBlank()) account.issuer else account.accountName
                BrandAvatar(title = brandName)

                Spacer(modifier = Modifier.width(14.dp))

                // 2. Middle: Account name & subtitle
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.accountName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (account.issuer.isNotBlank()) account.issuer else "2FA Authenticator",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 13.sp,
                        color = M3TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isSelectionMode) {
                    // Inline quick code hint
                    Text(
                        text = "${currentCode.take(3)} ${currentCode.takeLast(3)}",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = animatedTimerColor,
                        modifier = Modifier.padding(end = 4.dp)
                    )

                    // 3. Right: Link action icon for instant copy
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCopyCode(currentCode)
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Link,
                            contentDescription = "Copy code for ${account.accountName}",
                            tint = Color(0xFF8F95A5),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    // Selection checkmark badge
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) CherryRedPrimary else Color(0x22FFFFFF)
                            )
                            .border(
                                1.5.dp,
                                if (isSelected) CherryRedVibrant else Color(0x55FFFFFF),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Expandable details with full timer & large code
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF13141C),
                        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onCopyCode(currentCode)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${currentCode.take(3)} ${currentCode.takeLast(3)}",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White
                                )
                                Text(
                                    text = "$timeRemaining s remaining (Tap to copy)",
                                    fontSize = 12.sp,
                                    color = animatedTimerColor
                                )
                            }

                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.size(36.dp),
                                    color = animatedTimerColor,
                                    trackColor = Color(0x22FFFFFF),
                                    strokeWidth = 3.dp
                                )
                                Icon(
                                    imageVector = AppIcons.ContentCopy,
                                    contentDescription = "Copy code",
                                    tint = animatedTimerColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Share, Edit & Delete actions
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShare()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share verification code",
                                modifier = Modifier.size(16.dp),
                                tint = Color(0xFF7CB6FF)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share", color = Color(0xFF7CB6FF), fontSize = 13.sp)
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onEdit()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = M3TextSecondary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit", color = M3TextSecondary, fontSize = 13.sp)
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDelete()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}