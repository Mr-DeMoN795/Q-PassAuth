package com.example.athu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.athu.ui.theme.*

/**
 * Renders the 3D glossy Red Lock badge shown on Line 1 of the hero banner.
 */
@Composable
fun Lock3DBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(38.dp)
            .width(52.dp)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x40FFFFFF), Color(0x20FFA07A))
                ),
                shape = RoundedCornerShape(19.dp)
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x66FFFFFF), Color(0x22FFFFFF))
                ),
                shape = RoundedCornerShape(19.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(22.dp, 24.dp)) {
            val width = size.width
            val height = size.height

            // 1. Shackle (Chrome curved handle)
            val shackleWidth = width * 0.55f
            val shackleHeight = height * 0.45f
            val shackleLeft = (width - shackleWidth) / 2f
            val shackleTop = 1f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFE0E0E0), Color(0xFF888888)),
                    startY = shackleTop,
                    endY = shackleTop + shackleHeight
                ),
                topLeft = Offset(shackleLeft, shackleTop),
                size = Size(shackleWidth, shackleHeight),
                cornerRadius = CornerRadius(shackleWidth / 2f, shackleWidth / 2f),
                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
            )

            // 2. Lock Body (Glossy coral-red metallic)
            val bodyTop = height * 0.38f
            val bodyHeight = height * 0.62f
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF5252),
                        Color(0xFFD32F2F),
                        Color(0xFF8B0000)
                    ),
                    start = Offset(0f, bodyTop),
                    end = Offset(width, height)
                ),
                topLeft = Offset(0f, bodyTop),
                size = Size(width, bodyHeight),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Body Highlight rim
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x80FFFFFF), Color(0x10FFFFFF)),
                    startY = bodyTop,
                    endY = height
                ),
                topLeft = Offset(1f, bodyTop + 1f),
                size = Size(width - 2f, bodyHeight - 2f),
                cornerRadius = CornerRadius(5f, 5f),
                style = Stroke(width = 1.2f)
            )

            // 3. Keyhole
            val center = Offset(width / 2f, bodyTop + bodyHeight * 0.42f)
            drawCircle(
                color = Color(0xFF2B0B0E),
                radius = 2.4f,
                center = center
            )
            drawLine(
                color = Color(0xFF2B0B0E),
                start = Offset(center.x, center.y),
                end = Offset(center.x, center.y + 4.5f),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Renders the Double Metallic Vault / Safe capsule badge shown on Line 2 of the hero banner.
 */
@Composable
fun DoubleVaultBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(38.dp)
            .width(82.dp)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x40FFFFFF), Color(0x20FF8A65))
                ),
                shape = RoundedCornerShape(19.dp)
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x66FFFFFF), Color(0x22FFFFFF))
                ),
                shape = RoundedCornerShape(19.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SingleSafeIcon()
            SingleSafeIcon()
        }
    }
}

@Composable
private fun SingleSafeIcon() {
    Canvas(modifier = Modifier.size(24.dp, 24.dp)) {
        val w = size.width
        val h = size.height

        // Outer Metallic Safe Box
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE57373),
                    Color(0xFFC62828),
                    Color(0xFF6A1B1A)
                ),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset(1f, 1f),
            size = Size(w - 2f, h - 2f),
            cornerRadius = CornerRadius(4.5f, 4.5f)
        )

        // Inner safe rim bevel
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0x88FFFFFF), Color(0x15FFFFFF)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset(2.5f, 2.5f),
            size = Size(w - 5f, h - 5f),
            cornerRadius = CornerRadius(3.5f, 3.5f),
            style = Stroke(width = 1f)
        )

        // Safe Corner Rivets
        val rivetColor = Color(0xAAFFFFFF)
        val rivetOffset = 4.5f
        drawCircle(rivetColor, radius = 0.8f, center = Offset(rivetOffset, rivetOffset))
        drawCircle(rivetColor, radius = 0.8f, center = Offset(w - rivetOffset, rivetOffset))
        drawCircle(rivetColor, radius = 0.8f, center = Offset(rivetOffset, h - rivetOffset))
        drawCircle(rivetColor, radius = 0.8f, center = Offset(w - rivetOffset, h - rivetOffset))

        // Center Combination Dial Wheel (Metallic Silver)
        val center = Offset(w / 2f, h / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFD6D6D6), Color(0xFF757575)),
                center = center,
                radius = 6f
            ),
            radius = 5.2f,
            center = center
        )
        // Dial Center Spoke
        drawCircle(
            color = Color(0xFF424242),
            radius = 1.8f,
            center = center
        )
        // 3 Dial Handles
        for (i in 0..2) {
            val angle = (i * 120.0) * (Math.PI / 180.0)
            val spokeEnd = Offset(
                center.x + (6.5f * kotlin.math.cos(angle)).toFloat(),
                center.y + (6.5f * kotlin.math.sin(angle)).toFloat()
            )
            drawLine(
                color = Color(0xFFE0E0E0),
                start = center,
                end = spokeEnd,
                strokeWidth = 1.2f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Renders the glowing cyber "@" / Internet globe sphere badge shown on Line 3.
 */
@Composable
fun GlobeCyberBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(38.dp)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x5500E5FF), Color(0x30FF7043), Color(0x20000000))
                ),
                shape = CircleShape
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x8000E5FF), Color(0x22FFFFFF))
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.width / 2f - 2f

            // Globe sphere background
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF18FFFF),
                        Color(0xFF00B0FF),
                        Color(0xFF002244)
                    ),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )

            // Outer Orbit Ring (Glowing Teal / Cyan)
            drawOval(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFE0F7FA), Color(0xFF00E5FF), Color(0x0000E5FF))
                ),
                topLeft = Offset(1f, size.height * 0.35f),
                size = Size(size.width - 2f, size.height * 0.3f),
                style = Stroke(width = 1.6f)
            )

            // "@" center symbol
            drawCircle(
                color = Color.White,
                radius = 2.2f,
                center = center
            )
            drawArc(
                color = Color.White,
                startAngle = 0f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(center.x - 4f, center.y - 4f),
                size = Size(8f, 8f),
                style = Stroke(width = 1.4f, cap = StrokeCap.Round)
            )
        }
    }
}

/**
 * Complete 3-line Hero typographic banner matching the reference screenshot:
 *
 * Keep [🔒]
 * [🗄️🗄️] Your Life
 * Safe [🌐]
 */
@Composable
fun HeroKeepYourLifeSafeHeader(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Line 1: "Keep" + Lock Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Keep",
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = (-0.5).sp
            )
            Lock3DBadge()
        }

        // Line 2: Vault Capsule + "Your Life"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DoubleVaultBadge()
            Text(
                text = "Your Life",
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = (-0.5).sp
            )
        }

        // Line 3: "Safe" + Globe Badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Safe",
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = (-0.5).sp
            )
            GlobeCyberBadge()
        }
    }
}
