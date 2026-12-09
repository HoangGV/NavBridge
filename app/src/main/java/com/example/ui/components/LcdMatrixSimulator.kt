package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.LcdFormatter
import com.example.domain.ManeuverType
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LcdCellSlot
import com.example.ui.theme.LcdGlassBackground
import com.example.ui.theme.LcdPixelBright
import com.example.ui.theme.LcdPixelOff
import com.example.ui.theme.LcdPixelOn
import com.example.ui.theme.RecessedSurface
import com.example.ui.theme.RoyalBlue

/**
 * Exact 5x8 HD44780 CGRAM pixel bitmaps for the 6 navigation maneuver arrows.
 * Each Int is a 5-bit row mask (MSB = column 0, LSB = column 4).
 */
object LcdCustomGlyphs {

    val TURN_LEFT = intArrayOf(
        0b00000,
        0b00100,
        0b01100,
        0b11111,
        0b01100,
        0b00100,
        0b00000,
        0b00000
    )

    val TURN_RIGHT = intArrayOf(
        0b00000,
        0b00100,
        0b00110,
        0b11111,
        0b00110,
        0b00100,
        0b00000,
        0b00000
    )

    val GO_STRAIGHT = intArrayOf(
        0b00100,
        0b01110,
        0b10101,
        0b00100,
        0b00100,
        0b00100,
        0b00100,
        0b00000
    )

    val ROUNDABOUT = intArrayOf(
        0b01110,
        0b10001,
        0b11101,
        0b10001,
        0b00001,
        0b10001,
        0b01110,
        0b00000
    )

    val BEAR_LEFT = intArrayOf(
        0b11110,
        0b11000,
        0b10100,
        0b10010,
        0b00001,
        0b00001,
        0b00000,
        0b00000
    )

    val BEAR_RIGHT = intArrayOf(
        0b01111,
        0b00011,
        0b00101,
        0b01001,
        0b10000,
        0b10000,
        0b00000,
        0b00000
    )

    fun bitmapFor(maneuver: ManeuverType): IntArray = when (maneuver) {
        ManeuverType.TURN_LEFT -> TURN_LEFT
        ManeuverType.TURN_RIGHT -> TURN_RIGHT
        ManeuverType.ROUNDABOUT -> ROUNDABOUT
        ManeuverType.GO_STRAIGHT -> GO_STRAIGHT
        ManeuverType.BEAR_LEFT -> BEAR_LEFT
        ManeuverType.BEAR_RIGHT -> BEAR_RIGHT
    }
}

/**
 * Authentic 2-row x 16-column I2C HD44780 LCD Simulator with discrete character cells
 * and 5x8 pixel-art custom arrows for all 6 maneuvers.
 */
@Composable
fun LcdMatrixSimulator(
    row1: String,
    row2: String,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val paddedRow1 = remember(row1) { row1.take(LcdFormatter.LCD_COLS).padEnd(LcdFormatter.LCD_COLS, ' ') }
    val paddedRow2 = remember(row2) { row2.take(LcdFormatter.LCD_COLS).padEnd(LcdFormatter.LCD_COLS, ' ') }

    val glassBrush = remember(isActive) {
        Brush.radialGradient(
            colors = if (isActive) {
                listOf(
                    RoyalBlue.copy(alpha = 0.16f),
                    LcdGlassBackground
                )
            } else {
                listOf(
                    Color(0xFF101522),
                    LcdGlassBackground
                )
            }
        )
    }

    // Hardware LCD bezel frame
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RecessedSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("lcd_matrix_simulator")
    ) {
        // Subtle PCB corner mounting studs for hardware authenticity
        CornerMountingDot(Modifier.align(Alignment.TopStart))
        CornerMountingDot(Modifier.align(Alignment.TopEnd))
        CornerMountingDot(Modifier.align(Alignment.BottomStart))
        CornerMountingDot(Modifier.align(Alignment.BottomEnd))

        // Inner backlit LCD glass viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(glassBrush)
                .border(
                    width = 1.dp,
                    color = if (isActive) RoyalBlue.copy(alpha = 0.38f) else HairlineBorder,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cellGap = 2.dp
                val totalGaps = cellGap * (LcdFormatter.LCD_COLS - 1)
                val cellWidth = (maxWidth - totalGaps) / LcdFormatter.LCD_COLS
                val cellHeight = cellWidth * 1.62f
                val fontSizeSp = with(LocalDensity.current) {
                    (cellWidth.toPx() * 0.96f).toSp()
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LcdCharacterRow(
                        text = paddedRow1,
                        cellHeight = cellHeight,
                        cellGap = cellGap,
                        fontSizeSp = fontSizeSp,
                        isPrimaryRow = true,
                        isActive = isActive,
                        rowTag = "lcd_row_1"
                    )
                    LcdCharacterRow(
                        text = paddedRow2,
                        cellHeight = cellHeight,
                        cellGap = cellGap,
                        fontSizeSp = fontSizeSp,
                        isPrimaryRow = false,
                        isActive = isActive,
                        rowTag = "lcd_row_2"
                    )
                }
            }
        }
    }
}

@Composable
private fun CornerMountingDot(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(HairlineBorder)
    )
}

@Composable
private fun LcdCharacterRow(
    text: String,
    cellHeight: androidx.compose.ui.unit.Dp,
    cellGap: androidx.compose.ui.unit.Dp,
    fontSizeSp: androidx.compose.ui.unit.TextUnit,
    isPrimaryRow: Boolean,
    isActive: Boolean,
    rowTag: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(cellGap),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(rowTag)
    ) {
        for (col in 0 until LcdFormatter.LCD_COLS) {
            val ch = text.getOrElse(col) { ' ' }
            val customManeuver = ManeuverType.fromPreviewChar(ch)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(cellHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(LcdCellSlot)
            ) {
                if (customManeuver != null) {
                    PixelArrowGlyph(
                        maneuver = customManeuver,
                        pixelOnColor = if (isActive) LcdPixelBright else LcdPixelOn.copy(alpha = 0.6f),
                        pixelOffColor = LcdPixelOff,
                        showGridOffPixels = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 1.5.dp, vertical = 2.dp)
                    )
                } else if (ch != ' ') {
                    Text(
                        text = ch.toString(),
                        fontFamily = JetBrainsMono,
                        fontWeight = if (isPrimaryRow) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = fontSizeSp,
                        lineHeight = fontSizeSp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        color = when {
                            !isActive -> LcdPixelOn.copy(alpha = 0.55f)
                            isPrimaryRow -> LcdPixelBright
                            else -> LcdPixelOn
                        }
                    )
                }
            }
        }
    }
}

/**
 * Renders a crisp 5x8 pixel-art maneuver arrow glyph matching HD44780 CGRAM output.
 */
@Composable
fun PixelArrowGlyph(
    maneuver: ManeuverType,
    pixelOnColor: Color,
    pixelOffColor: Color = Color.Transparent,
    showGridOffPixels: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(maneuver) { LcdCustomGlyphs.bitmapFor(maneuver) }

    Canvas(modifier = modifier.aspectRatio(5f / 8f)) {
        val cols = 5
        val rows = 8
        val gapX = size.width * 0.06f
        val gapY = size.height * 0.04f
        val dotW = (size.width - gapX * (cols - 1)) / cols
        val dotH = (size.height - gapY * (rows - 1)) / rows
        val radius = CornerRadius(dotW * 0.18f, dotH * 0.18f)

        for (r in 0 until rows) {
            val rowMask = bitmap[r]
            for (c in 0 until cols) {
                val bitOn = ((rowMask shr (4 - c)) and 1) == 1
                if (bitOn || showGridOffPixels) {
                    val x = c * (dotW + gapX)
                    val y = r * (dotH + gapY)
                    drawRoundRect(
                        color = if (bitOn) pixelOnColor else pixelOffColor,
                        topLeft = Offset(x, y),
                        size = Size(dotW, dotH),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}
