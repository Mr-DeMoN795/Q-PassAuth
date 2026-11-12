package com.example.athu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.example.athu.data.PasswordEntry
import com.example.athu.ui.theme.*

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check

import androidx.compose.material.icons.filled.Share

/**
 * Sleek stadium pill card matching the reference screenshot:
 * - Rounded pill shape (26.dp)
 * - Brand Avatar on the left (Netflix, Proton, Google, etc.)
 * - Title and username/email in the center
 * - Chain Link action icon on the right for instant copy (or selection checkmark in selection mode)
 * - Tap to expand for full password reveal, edit, delete, and details
 * - Long-press to select for batch deletion
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PasswordCard(
    password: PasswordEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyPassword: (String) -> Unit,
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    var isExpanded by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }

    // Collapse if selection mode activates
    LaunchedEffect(isSelectionMode) {
        if (isSelectionMode) isExpanded = false
    }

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
                contentDescription = "Password for ${password.title}, user ${password.username}"
            },
        shape = RoundedCornerShape(26.dp),
        color = if (isSelected) Color(0xFF2E151E) else FrostedPillBackground,
        border = if (isSelected) BorderStroke(1.5.dp, CherryRedPrimary) else BorderStroke(1.dp, FrostedPillBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Main Stadium Pill Row (Always visible, exactly like the screenshot)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Left: Circular Brand Emblem Avatar
                BrandAvatar(title = password.title)

                Spacer(modifier = Modifier.width(14.dp))

                // 2. Middle: Title & Subtitle (email / username)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = password.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (password.username.isNotBlank()) password.username else if (password.url.isNotBlank()) password.url else "Saved Password",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 13.sp,
                        color = M3TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 3. Right: Selection checkmark badge or Chain Link Icon
                if (isSelectionMode) {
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
                } else {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCopyPassword(password.password)
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Link,
                            contentDescription = "Copy password for ${password.title}",
                            tint = Color(0xFF8F95A5),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Expandable Details (Animated visibility when tapped)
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
                    // Password reveal row
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF13141C),
                        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showPassword) password.password else "••••••••••••••••",
                                fontSize = if (showPassword) 14.sp else 18.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = if (showPassword) FontFamily.Monospace else FontFamily.Default,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showPassword = !showPassword
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showPassword) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password",
                                        tint = EmberOrangeLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onCopyPassword(password.password)
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ContentCopy,
                                        contentDescription = "Copy password",
                                        tint = EmberOrangeLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Optional URL
                    if (password.url.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = password.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7CB6FF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Optional Notes
                    if (password.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = password.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = M3TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Action buttons (Edit & Delete)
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
                                contentDescription = "Share credentials",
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