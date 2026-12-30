package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ArrowDirection
import com.example.data.model.PosterTemplate
import com.example.ui.theme.PosterDisplayFontFamily
import com.example.ui.theme.UiSansFontFamily
import com.example.util.QrCodeGenerator

@Composable
fun PosterPreviewCard(
    title: String,
    address: String,
    dailyHours: String,
    highlights: List<String>,
    template: PosterTemplate,
    arrow: ArrowDirection,
    qrContent: String,
    isUnlocked: Boolean,
    expiryLabel: String?,
    modifier: Modifier = Modifier
) {
    val qrBitmap = remember(qrContent, isUnlocked) {
        if (isUnlocked && qrContent.isNotBlank()) {
            QrCodeGenerator.generateBitmap(
                content = qrContent,
                sizePx = 420,
                quietZoneModules = 2
            ).asImageBitmap()
        } else {
            QrCodeGenerator.generateBlurredPreviewBitmap(sizePx = 420).asImageBitmap()
        }
    }
    val bandTextColor = if (template.accentBandColor.luminance() > 0.6f) Color.Black else Color.White

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(8.5f / 11f),
        shape = RoundedCornerShape(14.dp),
        color = template.backgroundColor,
        shadowElevation = 6.dp,
        border = BorderStroke(5.dp, template.borderColor)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top roadside banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(template.accentBandColor)
                        .padding(vertical = 7.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SCAN FOR GPS",
                        fontFamily = PosterDisplayFontFamily,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp,
                        color = bandTextColor,
                        maxLines = 1
                    )
                }

                // Giant distance-legible headline
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = title.ifBlank { "GARAGE SALE" }.uppercase(),
                        fontFamily = PosterDisplayFontFamily,
                        fontSize = when {
                            title.length <= 13 -> 28.sp
                            title.length <= 20 -> 23.sp
                            else -> 18.sp
                        },
                        lineHeight = when {
                            title.length <= 13 -> 30.sp
                            title.length <= 20 -> 25.sp
                            else -> 21.sp
                        },
                        color = template.headlineColor,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = dailyHours.ifBlank { "Fri–Sun · 8AM – 3PM" },
                        fontFamily = UiSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = template.bodyColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    Text(
                        text = address.ifBlank { "Add street address for GPS" },
                        fontFamily = UiSansFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = template.headlineColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // High-contrast QR container with generous quiet zone
                Box(
                    modifier = Modifier
                        .size(146.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(2.dp, template.borderColor, RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = if (isUnlocked) {
                            "Scannable garage sale QR code"
                        } else {
                            "Blurred locked QR code preview"
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (!isUnlocked) Modifier.blur(10.dp) else Modifier)
                    )
                    if (!isUnlocked) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "QR LOCKED",
                                    fontFamily = PosterDisplayFontFamily,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Arrow + Highlights + Expiry footer
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (arrow != ArrowDirection.NONE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = arrow.symbol,
                                fontFamily = PosterDisplayFontFamily,
                                fontSize = 32.sp,
                                lineHeight = 32.sp,
                                color = template.headlineColor
                            )
                            Text(
                                text = arrow.label.uppercase(),
                                fontFamily = PosterDisplayFontFamily,
                                fontSize = 12.sp,
                                color = template.headlineColor
                            )
                        }
                    }

                    if (highlights.isNotEmpty()) {
                        Text(
                            text = highlights.take(4).joinToString("  •  "),
                            fontFamily = UiSansFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = template.bodyColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = expiryLabel ?: "DRAFT · Unlock 3-Day QR ($3.99)",
                        fontFamily = UiSansFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 9.sp,
                        color = template.bodyColor.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }

            // Diagonal preview watermark when unpaid
            if (!isUnlocked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 74.dp)
                        .rotate(-16f)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "PREVIEW · $3.99 TO PRINT",
                        fontFamily = PosterDisplayFontFamily,
                        fontSize = 11.sp,
                        color = Color.White,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
