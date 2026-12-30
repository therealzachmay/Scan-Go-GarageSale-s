package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.SecureRandom
import kotlin.math.max

const val PASS_DURATION_HOURS = 72L
const val PASS_DURATION_MS = PASS_DURATION_HOURS * 60L * 60L * 1000L
const val PRODUCT_ID_THREE_DAY_PASS = "poster_pass_3day"
const val PRICE_DISPLAY_DEFAULT = "$3.99"

enum class SaleStatus {
    DRAFT,
    ACTIVE,
    PAUSED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): SaleStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class ArrowDirection(val label: String, val symbol: String) {
    NONE("No Arrow", ""),
    LEFT("Turn Left", "←"),
    RIGHT("Turn Right", "→"),
    AHEAD("Straight", "↑"),
    UTURN("Turn Back", "↺");

    companion object {
        fun fromRaw(raw: String?): ArrowDirection =
            entries.firstOrNull { it.name == raw } ?: RIGHT
    }
}

enum class PrintFormat(
    val label: String,
    val dimensionsLabel: String,
    val widthPt: Int,
    val heightPt: Int
) {
    LETTER("US Letter", "8.5 × 11 in", 612, 792),
    TABLOID("Tabloid Poster", "11 × 17 in", 792, 1224),
    HALF_SHEET_2UP("2-Up Flyers", "Two 8.5 × 5.5 in", 612, 792),
    ARROW_SIGN("Corner Arrow", "8.5 × 11 in sign", 792, 612);

    companion object {
        fun fromRaw(raw: String?): PrintFormat =
            entries.firstOrNull { it.name == raw } ?: LETTER
    }
}

enum class PosterTemplate(
    val displayName: String,
    val tagline: String,
    val backgroundColor: Color,
    val accentBandColor: Color,
    val headlineColor: Color,
    val bodyColor: Color,
    val borderColor: Color,
    val qrCardColor: Color,
    val badgeBgColor: Color,
    val badgeTextColor: Color,
    val bgHex: Int,
    val accentHex: Int,
    val headlineHex: Int,
    val bodyHex: Int,
    val borderHex: Int,
    val badgeBgHex: Int,
    val badgeTextHex: Int
) {
    HIGHWAY_AMBER(
        displayName = "Highway Amber",
        tagline = "Max 30 mph contrast",
        backgroundColor = Color(0xFFFFC107),
        accentBandColor = Color(0xFF14181F),
        headlineColor = Color(0xFF14181F),
        bodyColor = Color(0xFF1F2630),
        borderColor = Color(0xFF14181F),
        qrCardColor = Color(0xFFFFFFFF),
        badgeBgColor = Color(0xFF059669),
        badgeTextColor = Color(0xFFFFFFFF),
        bgHex = 0xFFFFC107.toInt(),
        accentHex = 0xFF14181F.toInt(),
        headlineHex = 0xFF14181F.toInt(),
        bodyHex = 0xFF1F2630.toInt(),
        borderHex = 0xFF14181F.toInt(),
        badgeBgHex = 0xFF059669.toInt(),
        badgeTextHex = 0xFFFFFFFF.toInt()
    ),
    STOP_RED(
        displayName = "Stop-Sign Red",
        tagline = "Classic curb stopper",
        backgroundColor = Color(0xFFC81E1E),
        accentBandColor = Color(0xFFFFFFFF),
        headlineColor = Color(0xFFFFFFFF),
        bodyColor = Color(0xFFFEE2E2),
        borderColor = Color(0xFF7F1D1D),
        qrCardColor = Color(0xFFFFFFFF),
        badgeBgColor = Color(0xFF14181F),
        badgeTextColor = Color(0xFFFFFFFF),
        bgHex = 0xFFC81E1E.toInt(),
        accentHex = 0xFFFFFFFF.toInt(),
        headlineHex = 0xFFFFFFFF.toInt(),
        bodyHex = 0xFFFEE2E2.toInt(),
        borderHex = 0xFF7F1D1D.toInt(),
        badgeBgHex = 0xFF14181F.toInt(),
        badgeTextHex = 0xFFFFFFFF.toInt()
    ),
    MODERN_TEAL(
        displayName = "Modern Teal",
        tagline = "Crisp neighborhood look",
        backgroundColor = Color(0xFFFFFFFF),
        accentBandColor = Color(0xFF0F766E),
        headlineColor = Color(0xFF0F172A),
        bodyColor = Color(0xFF334155),
        borderColor = Color(0xFF0F766E),
        qrCardColor = Color(0xFFF0FDFA),
        badgeBgColor = Color(0xFF0F766E),
        badgeTextColor = Color(0xFFFFFFFF),
        bgHex = 0xFFFFFFFF.toInt(),
        accentHex = 0xFF0F766E.toInt(),
        headlineHex = 0xFF0F172A.toInt(),
        bodyHex = 0xFF334155.toInt(),
        borderHex = 0xFF0F766E.toInt(),
        badgeBgHex = 0xFF0F766E.toInt(),
        badgeTextHex = 0xFFFFFFFF.toInt()
    ),
    MARKET_CREAM(
        displayName = "Market Cream",
        tagline = "Warm vintage charm",
        backgroundColor = Color(0xFFFAF3E0),
        accentBandColor = Color(0xFF9A3412),
        headlineColor = Color(0xFF1C1917),
        bodyColor = Color(0xFF44403C),
        borderColor = Color(0xFF9A3412),
        qrCardColor = Color(0xFFFFFFFF),
        badgeBgColor = Color(0xFF9A3412),
        badgeTextColor = Color(0xFFFFFFFF),
        bgHex = 0xFFFAF3E0.toInt(),
        accentHex = 0xFF9A3412.toInt(),
        headlineHex = 0xFF1C1917.toInt(),
        bodyHex = 0xFF44403C.toInt(),
        borderHex = 0xFF9A3412.toInt(),
        badgeBgHex = 0xFF9A3412.toInt(),
        badgeTextHex = 0xFFFFFFFF.toInt()
    ),
    INK_SAVER_BW(
        displayName = "Ink-Saver B&W",
        tagline = "Best for home printers",
        backgroundColor = Color(0xFFFFFFFF),
        accentBandColor = Color(0xFF000000),
        headlineColor = Color(0xFF000000),
        bodyColor = Color(0xFF18181B),
        borderColor = Color(0xFF000000),
        qrCardColor = Color(0xFFFFFFFF),
        badgeBgColor = Color(0xFF000000),
        badgeTextColor = Color(0xFFFFFFFF),
        bgHex = 0xFFFFFFFF.toInt(),
        accentHex = 0xFF000000.toInt(),
        headlineHex = 0xFF000000.toInt(),
        bodyHex = 0xFF18181B.toInt(),
        borderHex = 0xFF000000.toInt(),
        badgeBgHex = 0xFF000000.toInt(),
        badgeTextHex = 0xFFFFFFFF.toInt()
    ),
    ESTATE_GOLD(
        displayName = "Estate Gold",
        tagline = "Curated & estate sales",
        backgroundColor = Color(0xFF0F2537),
        accentBandColor = Color(0xFFD4A23A),
        headlineColor = Color(0xFFFFFFFF),
        bodyColor = Color(0xFFE2E8F0),
        borderColor = Color(0xFFD4A23A),
        qrCardColor = Color(0xFFFFFFFF),
        badgeBgColor = Color(0xFFD4A23A),
        badgeTextColor = Color(0xFF0F2537),
        bgHex = 0xFF0F2537.toInt(),
        accentHex = 0xFFD4A23A.toInt(),
        headlineHex = 0xFFFFFFFF.toInt(),
        bodyHex = 0xFFE2E8F0.toInt(),
        borderHex = 0xFFD4A23A.toInt(),
        badgeBgHex = 0xFFD4A23A.toInt(),
        badgeTextHex = 0xFF0F2537.toInt()
    );

    companion object {
        fun fromRaw(raw: String?): PosterTemplate =
            entries.firstOrNull { it.name == raw } ?: HIGHWAY_AMBER
    }
}

@Keep
@IgnoreExtraProperties
data class GarageSale(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val address: String = "",
    val cityZip: String = "",
    val templateId: String = PosterTemplate.HIGHWAY_AMBER.name,
    val arrowDirection: String = ArrowDirection.RIGHT.name,
    val printFormat: String = PrintFormat.LETTER.name,
    val dailyHours: String = "Fri–Sun · 8AM – 3PM",
    val highlights: List<String> = emptyList(),
    val paymentMethods: List<String> = listOf("Cash", "Venmo"),
    val parkingNote: String = "",
    val status: String = SaleStatus.DRAFT.name,
    val saleCode: String = "",
    val qrToken: String = "",
    val purchaseToken: String? = null,
    val passPurchasedAt: Timestamp? = null,
    val startsAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val scanCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun template(): PosterTemplate = PosterTemplate.fromRaw(templateId)
    fun arrow(): ArrowDirection = ArrowDirection.fromRaw(arrowDirection)
    fun format(): PrintFormat = PrintFormat.fromRaw(printFormat)

    fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): SaleStatus {
        val raw = SaleStatus.fromRaw(status)
        if (raw == SaleStatus.DRAFT) return SaleStatus.DRAFT
        val expMs = expiresAt?.toDate()?.time
        if (expMs != null && nowMs >= expMs) return SaleStatus.EXPIRED
        return raw
    }

    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val expMs = expiresAt?.toDate()?.time ?: return 0L
        return max(0L, expMs - nowMs)
    }

    fun buildQrUrl(baseUrl: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        return "$cleanBase/s/$saleCode?t=$qrToken"
    }
}

@Keep
@IgnoreExtraProperties
data class PublicSale(
    @DocumentId val docId: String = "",
    val ownerUid: String = "",
    val saleCode: String = "",
    val qrToken: String = "",
    val title: String = "",
    val address: String = "",
    val cityZip: String = "",
    val templateId: String = PosterTemplate.HIGHWAY_AMBER.name,
    val dailyHours: String = "",
    val highlights: List<String> = emptyList(),
    val paymentMethods: List<String> = emptyList(),
    val parkingNote: String = "",
    val status: String = SaleStatus.ACTIVE.name,
    val startsAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val scanCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun template(): PosterTemplate = PosterTemplate.fromRaw(templateId)

    fun effectiveStatus(nowMs: Long = System.currentTimeMillis()): SaleStatus {
        val raw = SaleStatus.fromRaw(status)
        val expMs = expiresAt?.toDate()?.time
        if (expMs != null && nowMs >= expMs) return SaleStatus.EXPIRED
        return raw
    }

    fun remainingMillis(nowMs: Long = System.currentTimeMillis()): Long {
        val expMs = expiresAt?.toDate()?.time ?: return 0L
        return max(0L, expMs - nowMs)
    }
}

@Keep
@IgnoreExtraProperties
data class PassPurchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val saleId: String = "",
    val saleCode: String = "",
    val productId: String = PRODUCT_ID_THREE_DAY_PASS,
    val orderId: String = "",
    val purchaseToken: String = "",
    val priceDisplay: String = PRICE_DISPLAY_DEFAULT,
    val source: String = "SANDBOX_PREVIEW",
    @ServerTimestamp val purchasedAt: Timestamp? = null
)

data class LegibilityScore(
    val score: Int,
    val label: String,
    val tip: String
)

object SaleCodeGenerator {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun generateSaleCode(): String {
        val suffix = buildString {
            repeat(6) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
        return "SG-$suffix"
    }

    fun generateQrToken(): String {
        val chars = "abcdefghijkmnpqrstuvwxyz23456789"
        return buildString {
            append("tk_")
            repeat(18) { append(chars[random.nextInt(chars.length)]) }
        }
    }
}

fun calculateLegibilityScore(
    title: String,
    address: String,
    dailyHours: String,
    highlights: List<String>,
    template: PosterTemplate
): LegibilityScore {
    var score = 100
    val tips = mutableListOf<String>()

    val wordCount = title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.size
    when {
        title.isBlank() -> {
            score -= 40
            tips.add("Add a short 2–5 word headline like GARAGE SALE.")
        }
        wordCount > 6 -> {
            score -= 22
            tips.add("Trim headline to 3–5 words so drivers read it at 30 mph.")
        }
        title.length > 32 -> {
            score -= 12
            tips.add("Shorter headlines print bigger and read from farther away.")
        }
    }

    if (address.isBlank()) {
        score -= 25
        tips.add("Add a street address so GPS directions route accurately.")
    }

    if (dailyHours.isBlank()) {
        score -= 10
        tips.add("Include sale days and open hours.")
    }

    if (highlights.size > 5) {
        score -= 8
        tips.add("Keep top highlights under 5 items for clean poster spacing.")
    }

    if (template == PosterTemplate.MARKET_CREAM) {
        score -= 4
        tips.add("Tip: Highway Amber or Stop-Sign Red gives maximum sunlight contrast.")
    }

    val clamped = score.coerceIn(20, 100)
    val label = when {
        clamped >= 90 -> "Street-Ready"
        clamped >= 72 -> "Good Visibility"
        else -> "Needs Tightening"
    }
    val tip = tips.firstOrNull() ?: "Crisp headline, high contrast, and generous QR quiet zone!"
    return LegibilityScore(clamped, label, tip)
}

fun formatRemainingDuration(ms: Long): String {
    if (ms <= 0L) return "Expired"
    val totalMinutes = ms / 60_000L
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "${days}d ${hours}h left"
        hours > 0 -> "${hours}h ${minutes}m left"
        else -> "${minutes.coerceAtLeast(1)}m left"
    }
}
