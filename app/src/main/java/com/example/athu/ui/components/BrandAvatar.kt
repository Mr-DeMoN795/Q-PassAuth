package com.example.athu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Renders high-fidelity brand avatars matching the reference screenshot:
 * - Netflix ("N" on deep dark red/black circle)
 * - Proton VPN (Glowing cyan/purple triangle emblem on dark circle)
 * - Google (Multi-colored G on dark circle)
 * - Smart monogram fallback for any other service/account
 */
@Composable
fun BrandAvatar(
    title: String,
    modifier: Modifier = Modifier
) {
    val cleanTitle = title.trim().lowercase()

    Box(
        modifier = modifier
            .size(46.dp)
            .background(Color(0xFF0F1016), shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            cleanTitle.contains("netflix") -> {
                NetflixBrandIcon()
            }
            cleanTitle.contains("proton") -> {
                ProtonBrandIcon()
            }
            cleanTitle.contains("google") || cleanTitle.contains("gmail") -> {
                GoogleBrandIcon()
            }
            cleanTitle.contains("github") -> {
                GenericMonogramIcon("GH", Brush.linearGradient(listOf(Color(0xFF24292E), Color(0xFF57606A))))
            }
            cleanTitle.contains("spotify") -> {
                GenericMonogramIcon("S", Brush.linearGradient(listOf(Color(0xFF1DB954), Color(0xFF108437))))
            }
            cleanTitle.contains("amazon") -> {
                GenericMonogramIcon("a", Brush.linearGradient(listOf(Color(0xFFFF9900), Color(0xFFCC7A00))))
            }
            cleanTitle.contains("apple") || cleanTitle.contains("icloud") -> {
                GenericMonogramIcon("", Brush.linearGradient(listOf(Color(0xFF888888), Color(0xFF333333))))
            }
            cleanTitle.contains("discord") -> {
                GenericMonogramIcon("D", Brush.linearGradient(listOf(Color(0xFF5865F2), Color(0xFF3C45A5))))
            }
            cleanTitle.contains("microsoft") || cleanTitle.contains("outlook") -> {
                GenericMonogramIcon("M", Brush.linearGradient(listOf(Color(0xFF00A4EF), Color(0xFF0078D7))))
            }
            else -> {
                val initial = title.trim().take(1).uppercase().ifEmpty { "P" }
                val hash = title.hashCode()
                val color1 = Color(
                    red = ((hash and 0xFF0000) shr 16) / 255f * 0.7f + 0.3f,
                    green = ((hash and 0x00FF00) shr 8) / 255f * 0.7f + 0.3f,
                    blue = (hash and 0x0000FF) / 255f * 0.7f + 0.3f
                )
                val color2 = Color(
                    red = color1.red * 0.5f,
                    green = color1.green * 0.5f,
                    blue = color1.blue * 0.5f
                )
                GenericMonogramIcon(initial, Brush.linearGradient(listOf(color1, color2)))
            }
        }
    }
}

@Composable
private fun NetflixBrandIcon() {
    Canvas(modifier = Modifier.size(26.dp, 28.dp)) {
        val w = size.width
        val h = size.height

        val redPrimary = Color(0xFFE50914)
        val redDark = Color(0xFFB81D24)
        val colWidth = w * 0.28f

        // Left vertical column
        drawRect(
            color = redDark,
            topLeft = Offset(0f, 0f),
            size = androidx.compose.ui.geometry.Size(colWidth, h)
        )

        // Right vertical column
        drawRect(
            color = redDark,
            topLeft = Offset(w - colWidth, 0f),
            size = androidx.compose.ui.geometry.Size(colWidth, h)
        )

        // Diagonal ribbon in bright red
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(colWidth, 0f)
            lineTo(w, h)
            lineTo(w - colWidth, h)
            close()
        }
        drawPath(path, color = redPrimary)
    }
}

@Composable
private fun ProtonBrandIcon() {
    Canvas(modifier = Modifier.size(24.dp, 24.dp)) {
        val w = size.width
        val h = size.height

        // Proton folding triangle ribbon
        val path1 = Path().apply {
            moveTo(w * 0.15f, h * 0.85f)
            lineTo(w * 0.5f, h * 0.15f)
            lineTo(w * 0.85f, h * 0.85f)
            close()
        }
        drawPath(
            path1,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF6D4AFF), Color(0xFF8364FF), Color(0xFF00D1FF)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        // Inner folding cut
        val path2 = Path().apply {
            moveTo(w * 0.35f, h * 0.85f)
            lineTo(w * 0.5f, h * 0.55f)
            lineTo(w * 0.65f, h * 0.85f)
            close()
        }
        drawPath(path2, color = Color(0xFF0F1016))
    }
}

@Composable
private fun GoogleBrandIcon() {
    Canvas(modifier = Modifier.size(22.dp, 22.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.width / 2f - 2f
        val strokeW = 4.2f

        // Red arc (top)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 190f,
            sweepAngle = 120f,
            useCenter = false,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
        // Yellow arc (left)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 130f,
            sweepAngle = 70f,
            useCenter = false,
            style = Stroke(width = strokeW)
        )
        // Green arc (bottom)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 40f,
            sweepAngle = 90f,
            useCenter = false,
            style = Stroke(width = strokeW)
        )
        // Blue arc & crossbar (right)
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = 320f,
            sweepAngle = 80f,
            useCenter = false,
            style = Stroke(width = strokeW)
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(center.x - 1f, center.y),
            end = Offset(size.width - 2f, center.y),
            strokeWidth = strokeW,
            cap = StrokeCap.Square
        )
    }
}

@Composable
private fun GenericMonogramIcon(letter: String, brush: Brush) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}
