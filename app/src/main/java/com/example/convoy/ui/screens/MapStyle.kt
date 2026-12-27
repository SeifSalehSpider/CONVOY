package com.example.convoy.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import com.example.convoy.BuildConfig
import com.example.convoy.model.NearbyCategory
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import kotlin.math.max

/**
 * مصدر tiles على شكل ArcGIS REST:
 * الرابط بالترتيب {z}/{y}/{x} (عكس XYTileSource العادي اللي بيستخدم {z}/{x}/{y}).
 */
class ArcGisTileSource(
    name: String,
    private val baseUrl: String,
    minZoom: Int,
    maxZoom: Int,
    private val ext: String,
    copyright: String
) : OnlineTileSourceBase(name, minZoom, maxZoom, 256, ext, arrayOf(baseUrl), copyright) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        return "$baseUrl$z/$y/$x$ext"
    }
}

private const val ESRI_CANVAS = "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/"

/** خلفية داكنة (Esri Dark Gray Canvas) بدون أسماء، والطبقة اللي فوقها فيها الأسماء فقط. */
val DARK_MAP_TILES = ArcGisTileSource(
    "EsriDarkGrayBase",
    ESRI_CANVAS + "World_Dark_Gray_Base/MapServer/tile/",
    0,
    16,
    ".jpg",
    "© Esri, HERE, Garmin, © OpenStreetMap contributors"
)

val DARK_MAP_LABELS = ArcGisTileSource(
    "EsriDarkGrayLabels",
    ESRI_CANVAS + "World_Dark_Gray_Reference/MapServer/tile/",
    0,
    16,
    ".png",
    "© Esri"
)

/**
 * Selected map tile configuration.
 * - "esri" (default): dark Esri Canvas basemap + label overlay (matches the dark neon UI).
 * - "osm": OpenStreetMap Mapnik tiles; intended for development/small-scale use only and
 *   subject to the OSMF tile usage policy.
 */
data class ConvoyMapTiles(
    val base: ITileSource,
    val labels: ITileSource?,
    val attribution: String,
    val attributionUrl: String
)

val CONVOY_MAP_TILES: ConvoyMapTiles = if (BuildConfig.MAP_TILE_SOURCE == "osm") {
    ConvoyMapTiles(
        base = TileSourceFactory.MAPNIK,
        labels = null,
        attribution = "© OpenStreetMap contributors",
        attributionUrl = "https://www.openstreetmap.org/copyright"
    )
} else {
    ConvoyMapTiles(
        base = DARK_MAP_TILES,
        labels = DARK_MAP_LABELS,
        attribution = "© Esri, HERE, Garmin, © OpenStreetMap contributors",
        attributionUrl = "https://www.esri.com/en-us/legal/terms/full-master-agreement"
    )
}

/** ألوان النيون للماركرات (زي الصورة المرجعية). */
val NEON_MEMBER_COLORS = intArrayOf(
    0xFFF43F5E.toInt(), // rose
    0xFF22C55E.toInt(), // green
    0xFF3B82F6.toInt(), // blue
    0xFFF97316.toInt(), // orange
    0xFFA855F7.toInt(), // violet
    0xFF06B6D4.toInt()  // cyan
)

/** لون ثابت لكل عضو حسب الـ userId. */
fun memberColorFor(userId: String): Int =
    NEON_MEMBER_COLORS[Math.floorMod(userId.hashCode(), NEON_MEMBER_COLORS.size)]

private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha shl 24)

/**
 * ماركر عضو دائري: هالة نيون + حلقة ملونة + أول حرف من الاسم + بادج سرعة بالكم/س.
 * المقاس النهائي 136×156dp، مركز الدائرة عند 36% من الارتفاع.
 */
fun createMemberMarker(
    context: Context,
    username: String,
    speedKmh: Int,
    ringColor: Int,
    isLeader: Boolean
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(v: Float) = v * density

    val width = dp(136f)
    val height = dp(156f)
    val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val cx = width / 2f
    val cy = dp(56f)
    val radius = dp(29f)

    // هالة نيون خارجية
    paint.shader = RadialGradient(
        cx, cy, dp(52f),
        intArrayOf(withAlpha(ringColor, 150), withAlpha(ringColor, 55), Color.TRANSPARENT),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, dp(52f), paint)
    paint.shader = null

    // الحلقة الملونة
    paint.color = ringColor
    canvas.drawCircle(cx, cy, radius, paint)

    // القرص الداخلي الداكن
    paint.shader = RadialGradient(
        cx, cy - dp(10f), radius * 1.6f,
        Color.parseColor("#1E293B"), Color.parseColor("#070B14"), Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, cy, radius - dp(4.5f), paint)
    paint.shader = null

    // أول حرف من الاسم
    paint.color = Color.WHITE
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = dp(27f)
    val name = username.trim().ifEmpty { "?" }.take(1).uppercase()
    val fmName = paint.fontMetrics
    canvas.drawText(name, cx, cy - (fmName.ascent + fmName.descent) / 2f, paint)

    // نجمة القائد
    if (isLeader) {
        paint.color = Color.parseColor("#FBBF24")
        paint.textSize = dp(19f)
        canvas.drawText("★", cx + radius * 0.74f, cy - radius * 0.58f, paint)
    }

    // بادج السرعة
    val label = "$speedKmh km/h"
    paint.textSize = dp(12.5f)
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    val textWidth = paint.measureText(label)
    val pillWidth = max(textWidth + dp(24f), dp(68f))
    val pillHeight = dp(26f)
    val pill = RectF(
        cx - pillWidth / 2f,
        dp(116f),
        cx + pillWidth / 2f,
        dp(116f) + pillHeight
    )
    val pillRadius = pillHeight / 2f

    // توهج البادج
    paint.color = withAlpha(ringColor, 110)
    paint.maskFilter = BlurMaskFilter(dp(7f), BlurMaskFilter.Blur.NORMAL)
    canvas.drawRoundRect(pill, pillRadius, pillRadius, paint)
    paint.maskFilter = null

    // خلفية البادج
    paint.color = Color.argb(238, 8, 11, 24)
    canvas.drawRoundRect(pill, pillRadius, pillRadius, paint)

    // إطار البادج
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1.7f)
    paint.color = ringColor
    canvas.drawRoundRect(pill, pillRadius, pillRadius, paint)
    paint.style = Paint.Style.FILL

    // نص السرعة
    paint.color = Color.WHITE
    val fmSpeed = paint.fontMetrics
    canvas.drawText(label, cx, pill.centerY() - (fmSpeed.ascent + fmSpeed.descent) / 2f, paint)

    return BitmapDrawable(context.resources, bitmap)
}

fun createCarMarker(context: Context, ringColor: Int, isLeader: Boolean): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(value: Float) = value * density

    val size = dp(76f)
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f

    paint.shader = RadialGradient(
        center, center, dp(36f),
        intArrayOf(withAlpha(ringColor, 170), withAlpha(ringColor, 55), Color.TRANSPARENT),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(center, center, dp(36f), paint)
    paint.shader = null

    paint.color = Color.parseColor("#09101F")
    canvas.drawCircle(center, center, dp(24f), paint)
    paint.color = ringColor
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(2.5f)
    canvas.drawCircle(center, center, dp(22f), paint)
    paint.style = Paint.Style.FILL

    val body = Path().apply {
        moveTo(center, dp(14f))
        cubicTo(dp(19f), dp(14f), dp(19f), dp(20f), dp(17f), dp(26f))
        lineTo(dp(14f), dp(45f))
        quadTo(dp(13f), dp(50f), dp(19f), dp(51f))
        lineTo(dp(57f), dp(51f))
        quadTo(dp(63f), dp(50f), dp(62f), dp(45f))
        lineTo(dp(59f), dp(26f))
        cubicTo(dp(57f), dp(20f), dp(57f), dp(14f), center, dp(14f))
        close()
    }
    paint.color = ringColor
    canvas.drawPath(body, paint)

    paint.color = Color.parseColor("#152238")
    canvas.drawRoundRect(dp(22f), dp(23f), dp(54f), dp(39f), dp(5f), dp(5f), paint)
    paint.color = Color.parseColor("#BAE6FD")
    canvas.drawRoundRect(dp(23f), dp(20f), dp(53f), dp(29f), dp(4f), dp(4f), paint)
    paint.color = Color.parseColor("#334155")
    canvas.drawRoundRect(dp(23f), dp(34f), dp(53f), dp(43f), dp(3f), dp(3f), paint)

    paint.color = Color.parseColor("#F8FAFC")
    canvas.drawRoundRect(dp(20f), dp(15f), dp(27f), dp(18f), dp(1.5f), dp(1.5f), paint)
    canvas.drawRoundRect(dp(49f), dp(15f), dp(56f), dp(18f), dp(1.5f), dp(1.5f), paint)

    paint.color = Color.parseColor("#020617")
    canvas.drawRoundRect(dp(15f), dp(27f), dp(19f), dp(36f), dp(2f), dp(2f), paint)
    canvas.drawRoundRect(dp(57f), dp(27f), dp(61f), dp(36f), dp(2f), dp(2f), paint)

    if (isLeader) {
        paint.color = Color.parseColor("#FBBF24")
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = dp(17f)
        canvas.drawText("★", dp(62f), dp(19f), paint)
    }
    return BitmapDrawable(context.resources, bitmap)
}

private fun blendColor(base: Int, other: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    val r = (Color.red(base) * (1f - f) + Color.red(other) * f).toInt().coerceIn(0, 255)
    val g = (Color.green(base) * (1f - f) + Color.green(other) * f).toInt().coerceIn(0, 255)
    val b = (Color.blue(base) * (1f - f) + Color.blue(other) * f).toInt().coerceIn(0, 255)
    return Color.rgb(r, g, b)
}

/**
 * Own-location marker: 3D-style car (default) or navigation arrow, both pointing up so the
 * marker can rotate with the live heading. `ringColor` ties the marker to the user's convoy color.
 */
fun createMyLocationMarker(
    context: Context,
    ringColor: Int,
    isLeader: Boolean,
    arrow: Boolean
): BitmapDrawable = if (arrow) {
    createMyLocationArrowMarker(context, ringColor, isLeader)
} else {
    createMyLocationCarMarker(context, ringColor, isLeader)
}

private fun drawLeaderBadge(
    canvas: Canvas,
    paint: Paint,
    cx: Float,
    cy: Float,
    radius: Float,
    density: Float
) {
    paint.shader = null
    paint.style = Paint.Style.FILL
    paint.color = Color.parseColor("#0B1020")
    canvas.drawCircle(cx, cy, radius, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.4f * density
    paint.color = Color.parseColor("#FBBF24")
    canvas.drawCircle(cx, cy, radius, paint)
    paint.style = Paint.Style.FILL
    paint.color = Color.parseColor("#FBBF24")
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = radius * 1.35f
    val fm = paint.fontMetrics
    canvas.drawText("★", cx, cy - (fm.ascent + fm.descent) / 2f, paint)
}

/** رسمة عربية 3D (منظور علوي مجسّم بظل وتدرّجات وزجاج ورفارف وكشافات) لمكان المستخدم. */
private fun createMyLocationCarMarker(
    context: Context,
    ringColor: Int,
    isLeader: Boolean
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(v: Float) = v * density

    val size = dp(112f)
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val cx = size / 2f

    val darkBody = blendColor(ringColor, Color.BLACK, 0.62f)
    val lightBody = blendColor(ringColor, Color.WHITE, 0.52f)
    val glassLight = Color.parseColor("#BAE6FD")
    val glassMid = Color.parseColor("#1E3A5F")
    val glassDark = Color.parseColor("#050B18")

    // هالة نيون خلف العربية
    paint.shader = RadialGradient(
        cx, dp(54f), dp(54f),
        intArrayOf(withAlpha(ringColor, 160), withAlpha(ringColor, 55), Color.TRANSPARENT),
        floatArrayOf(0f, 0.58f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, dp(54f), dp(54f), paint)
    paint.shader = null

    val body = Path().apply {
        moveTo(cx, dp(12f))
        cubicTo(dp(42f), dp(12f), dp(34f), dp(18f), dp(32f), dp(30f))
        lineTo(dp(29f), dp(58f))
        cubicTo(dp(28f), dp(76f), dp(32f), dp(90f), dp(38f), dp(94f))
        lineTo(dp(70f), dp(94f))
        cubicTo(dp(76f), dp(90f), dp(80f), dp(76f), dp(79f), dp(58f))
        lineTo(dp(76f), dp(30f))
        cubicTo(dp(74f), dp(18f), dp(66f), dp(12f), cx, dp(12f))
        close()
    }

    // ظل أرضي ناعم (يعطي إحساس الارتفاع)
    canvas.save()
    canvas.translate(dp(2.5f), dp(4.5f))
    paint.color = Color.parseColor("#AA000000")
    paint.maskFilter = BlurMaskFilter(dp(4.5f), BlurMaskFilter.Blur.NORMAL)
    canvas.drawPath(body, paint)
    paint.maskFilter = null
    canvas.restore()

    // العجلات (خلف الهيكل من الجانبين)
    paint.color = Color.parseColor("#04070D")
    for ((left, top, right, bottom) in listOf(
        listOf(23f, 30f, 34f, 45f),
        listOf(74f, 30f, 85f, 45f),
        listOf(22f, 69f, 35f, 85f),
        listOf(73f, 69f, 86f, 85f)
    )) {
        canvas.drawRoundRect(dp(left), dp(top), dp(right), dp(bottom), dp(3f), dp(3f), paint)
        paint.color = Color.parseColor("#1E293B")
        val inset = if (left < 50f) dp(2.4f) else dp(1.6f)
        canvas.drawRoundRect(
            dp(left) + inset, dp(top + 2.5f), dp(right) - inset, dp(bottom - 2.5f),
            dp(2f), dp(2f), paint
        )
        paint.color = Color.parseColor("#04070D")
    }

    // جسم العربية بطبقة سفلية داكنة = سماكة 3D
    canvas.save()
    canvas.translate(0f, dp(3f))
    paint.color = blendColor(ringColor, Color.BLACK, 0.82f)
    canvas.drawPath(body, paint)
    canvas.restore()

    // جسم معدني بتدرّج أفقي (لمعة على الجنب وبروز في المنتصف)
    paint.shader = LinearGradient(
        dp(28f), 0f, dp(80f), 0f,
        intArrayOf(darkBody, ringColor, lightBody, ringColor, darkBody),
        floatArrayOf(0f, 0.24f, 0.44f, 0.72f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawPath(body, paint)
    paint.shader = null

    // الكبوت الأمامي مع لمعة
    val hood = Path().apply {
        moveTo(dp(36f), dp(35f))
        cubicTo(dp(35f), dp(22f), dp(42f), dp(15.5f), cx, dp(15.5f))
        cubicTo(dp(66f), dp(15.5f), dp(73f), dp(22f), dp(72f), dp(35f))
        close()
    }
    paint.shader = LinearGradient(
        cx, dp(15f), cx, dp(35f),
        intArrayOf(blendColor(ringColor, Color.WHITE, 0.72f), blendColor(ringColor, Color.BLACK, 0.12f)),
        null, Shader.TileMode.CLAMP
    )
    canvas.drawPath(hood, paint)
    paint.shader = null
    // خطوط الكبوت البارزة
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1f)
    paint.strokeCap = Paint.Cap.ROUND
    paint.color = withAlpha(Color.BLACK, 90)
    canvas.drawLine(dp(42f), dp(20f), dp(45f), dp(34f), paint)
    canvas.drawLine(dp(66f), dp(20f), dp(63f), dp(34f), paint)
    paint.color = withAlpha(Color.WHITE, 85)
    canvas.drawLine(dp(43.2f), dp(20f), dp(46.2f), dp(34f), paint)
    canvas.drawLine(dp(64.8f), dp(20f), dp(61.8f), dp(34f), paint)
    paint.style = Paint.Style.FILL

    // فوانيس أمامية متوهجة
    paint.color = withAlpha(Color.parseColor("#67E8F9"), 170)
    paint.maskFilter = BlurMaskFilter(dp(2.5f), BlurMaskFilter.Blur.NORMAL)
    canvas.drawRoundRect(dp(35.5f), dp(17.5f), dp(43f), dp(22f), dp(2f), dp(2f), paint)
    canvas.drawRoundRect(dp(65f), dp(17.5f), dp(72.5f), dp(22f), dp(2f), dp(2f), paint)
    paint.maskFilter = null
    paint.color = Color.parseColor("#F0F9FF")
    canvas.drawRoundRect(dp(36f), dp(18f), dp(42.5f), dp(21f), dp(1.5f), dp(1.5f), paint)
    canvas.drawRoundRect(dp(65.5f), dp(18f), dp(72f), dp(21f), dp(1.5f), dp(1.5f), paint)

    // الزجاج الأمامي (إزاز داكن بلمعة)
    val windshield = Path().apply {
        moveTo(dp(41f), dp(36f))
        quadTo(cx, dp(34.2f), dp(67f), dp(36f))
        lineTo(dp(63.5f), dp(49f))
        quadTo(cx, dp(51.5f), dp(44.5f), dp(49f))
        close()
    }
    paint.shader = LinearGradient(
        dp(42f), dp(35f), dp(66f), dp(50f),
        intArrayOf(glassLight, glassMid, glassDark),
        floatArrayOf(0f, 0.42f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawPath(windshield, paint)
    paint.shader = null
    canvas.save()
    canvas.clipPath(windshield)
    paint.color = withAlpha(Color.WHITE, 75)
    val glare = Path().apply {
        moveTo(dp(44f), dp(34f))
        lineTo(dp(52f), dp(34f))
        lineTo(dp(48f), dp(52f))
        lineTo(dp(40f), dp(52f))
        close()
    }
    canvas.drawPath(glare, paint)
    canvas.restore()
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1.1f)
    paint.color = withAlpha(Color.BLACK, 120)
    canvas.drawPath(windshield, paint)
    paint.style = Paint.Style.FILL

    // الزجاج الخلفي
    val rearGlass = Path().apply {
        moveTo(dp(43f), dp(72f))
        quadTo(cx, dp(73.5f), dp(65f), dp(72f))
        lineTo(dp(68f), dp(82.5f))
        quadTo(cx, dp(84.5f), dp(40f), dp(82.5f))
        close()
    }
    paint.shader = LinearGradient(
        cx, dp(72f), cx, dp(84f),
        intArrayOf(glassMid, glassDark),
        null, Shader.TileMode.CLAMP
    )
    canvas.drawPath(rearGlass, paint)
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1f)
    paint.color = withAlpha(Color.BLACK, 120)
    canvas.drawPath(rearGlass, paint)
    paint.style = Paint.Style.FILL

    // السقف مع فتحة سقف زجاجية وبروز 3D
    paint.color = withAlpha(Color.BLACK, 80)
    canvas.drawRoundRect(dp(40f), dp(53f), dp(68f), dp(73f), dp(6f), dp(6f), paint)
    paint.shader = LinearGradient(
        dp(40f), dp(50f), dp(68f), dp(72f),
        intArrayOf(lightBody, ringColor, blendColor(ringColor, Color.BLACK, 0.3f)),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawRoundRect(dp(40f), dp(51f), dp(68f), dp(71f), dp(5.5f), dp(5.5f), paint)
    paint.shader = null
    paint.color = glassDark
    canvas.drawRoundRect(dp(45f), dp(55f), dp(63f), dp(65f), dp(3.5f), dp(3.5f), paint)
    paint.color = withAlpha(Color.parseColor("#7DD3FC"), 110)
    canvas.drawRoundRect(dp(46f), dp(55.6f), dp(61f), dp(58.8f), dp(1.6f), dp(1.6f), paint)

    // المرايات الجانبية
    paint.color = blendColor(ringColor, Color.WHITE, 0.2f)
    canvas.drawRoundRect(dp(24f), dp(37.5f), dp(33f), dp(42.5f), dp(2.2f), dp(2.2f), paint)
    canvas.drawRoundRect(dp(75f), dp(37.5f), dp(84f), dp(42.5f), dp(2.2f), dp(2.2f), paint)
    paint.color = withAlpha(Color.BLACK, 100)
    canvas.drawRoundRect(dp(25f), dp(40.5f), dp(32f), dp(42f), dp(1f), dp(1f), paint)
    canvas.drawRoundRect(dp(76f), dp(40.5f), dp(83f), dp(42f), dp(1f), dp(1f), paint)

    // فوانيس خلفية حمراء
    paint.color = withAlpha(Color.parseColor("#FB7185"), 170)
    paint.maskFilter = BlurMaskFilter(dp(2f), BlurMaskFilter.Blur.NORMAL)
    canvas.drawRoundRect(dp(34.5f), dp(87f), dp(44f), dp(91f), dp(1.6f), dp(1.6f), paint)
    canvas.drawRoundRect(dp(64f), dp(87f), dp(73.5f), dp(91f), dp(1.6f), dp(1.6f), paint)
    paint.maskFilter = null
    paint.color = Color.parseColor("#FB7185")
    canvas.drawRoundRect(dp(35f), dp(87.5f), dp(43.5f), dp(90.2f), dp(1.2f), dp(1.2f), paint)
    canvas.drawRoundRect(dp(64.5f), dp(87.5f), dp(73f), dp(90.2f), dp(1.2f), dp(1.2f), paint)

    // إطار نيون رفيع حول الهيكل
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1.5f)
    paint.color = withAlpha(blendColor(ringColor, Color.WHITE, 0.35f), 190)
    canvas.drawPath(body, paint)
    paint.style = Paint.Style.FILL

    if (isLeader) {
        drawLeaderBadge(canvas, paint, dp(84f), dp(84f), dp(9.5f), density)
    }
    return BitmapDrawable(context.resources, bitmap)
}

/** سهم ملاحة 3D للاختيار البديل بدل رسمة العربية. */
private fun createMyLocationArrowMarker(
    context: Context,
    ringColor: Int,
    isLeader: Boolean
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(v: Float) = v * density

    val size = dp(100f)
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val cx = size / 2f

    paint.shader = RadialGradient(
        cx, dp(52f), dp(50f),
        intArrayOf(withAlpha(ringColor, 155), withAlpha(ringColor, 50), Color.TRANSPARENT),
        floatArrayOf(0f, 0.58f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(cx, dp(52f), dp(50f), paint)
    paint.shader = null

    val arrow = Path().apply {
        moveTo(cx, dp(10f))
        lineTo(dp(82f), dp(84f))
        quadTo(dp(83f), dp(90f), dp(77f), dp(87f))
        lineTo(cx, dp(72f))
        lineTo(dp(23f), dp(87f))
        quadTo(dp(17f), dp(90f), dp(18f), dp(84f))
        close()
    }

    // ظل 3D سفلي
    canvas.save()
    canvas.translate(dp(1.5f), dp(5f))
    paint.color = blendColor(ringColor, Color.BLACK, 0.85f)
    paint.maskFilter = BlurMaskFilter(dp(2f), BlurMaskFilter.Blur.NORMAL)
    canvas.drawPath(arrow, paint)
    paint.maskFilter = null
    canvas.restore()

    paint.shader = LinearGradient(
        cx, dp(10f), cx, dp(88f),
        intArrayOf(
            blendColor(Color.parseColor("#F0FDFF"), Color.WHITE, 0.3f),
            blendColor(ringColor, Color.parseColor("#67E8F9"), 0.55f),
            ringColor,
            blendColor(ringColor, Color.BLACK, 0.45f)
        ),
        floatArrayOf(0f, 0.3f, 0.66f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawPath(arrow, paint)
    paint.shader = null

    // حافة وسطية مضيئة
    paint.color = withAlpha(Color.WHITE, 90)
    val ridge = Path().apply {
        moveTo(cx, dp(20f))
        lineTo(cx - dp(6f), dp(68f))
        lineTo(cx + dp(6f), dp(68f))
        close()
    }
    canvas.drawPath(ridge, paint)

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(1.8f)
    paint.strokeJoin = Paint.Join.ROUND
    paint.color = withAlpha(Color.WHITE, 190)
    canvas.drawPath(arrow, paint)
    paint.style = Paint.Style.FILL

    if (isLeader) {
        drawLeaderBadge(canvas, paint, dp(80f), dp(22f), dp(9.5f), density)
    }
    return BitmapDrawable(context.resources, bitmap)
}

fun createCheckpointMarker(context: Context, label: String): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(value: Float) = value * density
    val size = dp(48f)
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f
    val color = Color.parseColor("#FBBF24")
    paint.color = withAlpha(color, 80)
    canvas.drawCircle(center, center, dp(22f), paint)
    paint.color = Color.parseColor("#111827")
    canvas.drawCircle(center, center, dp(16f), paint)
    paint.color = color
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(2.5f)
    canvas.drawCircle(center, center, dp(15f), paint)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = dp(13f)
    val metrics = paint.fontMetrics
    canvas.drawText(label.take(2), center, center - (metrics.ascent + metrics.descent) / 2f, paint)
    return BitmapDrawable(context.resources, bitmap)
}

fun createNearbyServiceMarker(context: Context, category: NearbyCategory): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(value: Float) = value * density
    val size = dp(44f)
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val center = size / 2f
    val color = when (category) {
        NearbyCategory.FUEL -> Color.parseColor("#22D3EE")
        NearbyCategory.RESTAURANT -> Color.parseColor("#FB923C")
        NearbyCategory.CAR_SERVICE -> Color.parseColor("#A78BFA")
        NearbyCategory.HOSPITAL -> Color.parseColor("#FB7185")
    }
    paint.color = withAlpha(color, 90)
    canvas.drawCircle(center, center, dp(21f), paint)
    paint.color = Color.parseColor("#0B1020")
    canvas.drawCircle(center, center, dp(15f), paint)
    paint.color = color
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(2.5f)
    canvas.drawCircle(center, center, dp(14f), paint)
    paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textSize = dp(14f)
    val letter = when (category) {
        NearbyCategory.FUEL -> "F"
        NearbyCategory.RESTAURANT -> "R"
        NearbyCategory.CAR_SERVICE -> "C"
        NearbyCategory.HOSPITAL -> "H"
    }
    val metrics = paint.fontMetrics
    canvas.drawText(letter, center, center - (metrics.ascent + metrics.descent) / 2f, paint)
    return BitmapDrawable(context.resources, bitmap)
}

/**
 * علم نهاية السباق (مربعات) مع عمود ونقطة توهج بنفسجية عند قاعدة العمود.
 * المقاس 104×112dp، قاعدة العمود عند 84% من الارتفاع.
 */
fun createDestinationFlag(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    fun dp(v: Float) = v * density

    val width = dp(104f)
    val height = dp(112f)
    val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
    bitmap.density = context.resources.displayMetrics.densityDpi
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val violet = Color.parseColor("#A855F7")
    val poleX = dp(38f)
    val baseY = dp(94f)

    // هالة العلم البنفسجية
    paint.shader = RadialGradient(
        dp(60f), dp(42f), dp(46f),
        intArrayOf(withAlpha(violet, 130), withAlpha(violet, 45), Color.TRANSPARENT),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(dp(60f), dp(42f), dp(46f), paint)
    paint.shader = null

    // هالة قاعدة العمود
    paint.shader = RadialGradient(
        poleX, baseY, dp(22f),
        intArrayOf(withAlpha(violet, 190), Color.TRANSPARENT),
        floatArrayOf(0.25f, 1f),
        Shader.TileMode.CLAMP
    )
    canvas.drawCircle(poleX, baseY, dp(22f), paint)
    paint.shader = null

    // العمود
    paint.color = Color.parseColor("#EDE9FE")
    paint.strokeWidth = dp(3.6f)
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(poleX, dp(14f), poleX, baseY, paint)

    // العلم بخلفية بيضاء
    val flagLeft = poleX + dp(4f)
    val flagTop = dp(16f)
    val flagRight = dp(90f)
    val flagBottom = dp(52f)
    val flagRect = RectF(flagLeft, flagTop, flagRight, flagBottom)
    paint.color = Color.parseColor("#F8FAFC")
    canvas.drawRoundRect(flagRect, dp(5f), dp(5f), paint)

    // مربعات الشطرنج مقصوصة جوه حدود العلم
    val clip = Path().apply {
        addRoundRect(flagRect, dp(5f), dp(5f), Path.Direction.CW)
    }
    canvas.save()
    canvas.clipPath(clip)
    val cols = 6
    val rows = 4
    val cellW = (flagRight - flagLeft) / cols
    val cellH = (flagBottom - flagTop) / rows
    paint.color = Color.parseColor("#0B1020")
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            if ((r + c) % 2 == 0) {
                canvas.drawRect(
                    flagLeft + c * cellW,
                    flagTop + r * cellH,
                    flagLeft + (c + 1) * cellW,
                    flagTop + (r + 1) * cellH,
                    paint
                )
            }
        }
    }
    canvas.restore()

    // إطار العلم
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = dp(2.4f)
    paint.color = Color.parseColor("#C084FC")
    canvas.drawRoundRect(flagRect, dp(5f), dp(5f), paint)
    paint.style = Paint.Style.FILL

    // نقطة قاعدة العمود
    paint.color = Color.WHITE
    canvas.drawCircle(poleX, baseY, dp(6.5f), paint)
    paint.color = violet
    canvas.drawCircle(poleX, baseY, dp(4.2f), paint)

    return BitmapDrawable(context.resources, bitmap)
}
