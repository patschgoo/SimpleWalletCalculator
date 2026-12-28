package app.simplewallet.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Line icons from the approved mockup, as 24x24 SVG paths. */
object Ic {
    val paths = mapOf(
        "bag" to "M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4z M3 6h18 M16 10a4 4 0 0 1-8 0",
        "utensils" to "M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2 M7 2v20 M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3z M21 15v7",
        "coffee" to "M17 8h1a4 4 0 1 1 0 8h-1 M3 8h14v9a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4z M6 2v2 M10 2v2 M14 2v2",
        "fuel" to "M4 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16 M3 21h12 M4 10h10 M14 9h2a2 2 0 0 1 2 2v5a1.5 1.5 0 0 0 3 0V9l-3-3",
        "car" to "M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2 M7 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4z M9 17h6 M17 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4z",
        "cart" to "M3 4h2l2.4 11.2a1 1 0 0 0 1 .8h9.2a1 1 0 0 0 1-.8L20 8H6.2 M9 20h.01 M17 20h.01",
        "shirt" to "M20.4 6.6 16 3a4 4 0 0 1-8 0L3.6 6.6a1 1 0 0 0-.2 1.3l1.6 2.6a1 1 0 0 0 1.3.4L8 10v10a1 1 0 0 0 1 1h6a1 1 0 0 0 1-1V10l1.7.9a1 1 0 0 0 1.3-.4l1.6-2.6a1 1 0 0 0-.2-1.3z",
        "gamepad" to "M6 11h4 M8 9v4 M15 12h.01 M18 10h.01 M17.3 5H6.7a4 4 0 0 0-4 3.6L2 15a3 3 0 0 0 5.3 2l1.4-2h6.6l1.4 2a3 3 0 0 0 5.3-2l-.7-6.4A4 4 0 0 0 17.3 5z",
        "calc" to "M6 2h12a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z M8 6h8v4H8z M8 14h.01 M12 14h.01 M16 14h.01 M8 18h.01 M12 18h.01 M16 18h.01",
        "repeat" to "M17 2l4 4-4 4 M3 11v-1a4 4 0 0 1 4-4h14 M7 22l-4-4 4-4 M21 13v1a4 4 0 0 1-4 4H3",
        "heart" to "M19 14c1.5-1.5 3-3.2 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.8 0-3 .5-4.5 2-1.5-1.5-2.7-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4 3 5.5l7 7z",
        "gift" to "M20 12v10H4V12 M2 7h20v5H2z M12 22V7 M12 7H7.5a2.5 2.5 0 0 1 0-5C11 2 12 7 12 7z M12 7h4.5a2.5 2.5 0 0 0 0-5C13 2 12 7 12 7z",
        "menu" to "M4 7h16 M4 12h16 M4 17h16",
        "home" to "M3 10l9-7 9 7v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M9 22V12h6v10",
        "health" to "M10.5 20.5a5 5 0 0 1-7-7l10-10a5 5 0 0 1 7 7z M8.5 8.5l7 7",
        "plane" to "M17.8 19.2 16 11l3.5-3.5C21 6 21.5 4 21 3c-1-.5-3 0-4.5 1.5L13 8 4.8 6.2c-.5-.1-.9.1-1.1.5l-.3.5c-.2.5-.1 1 .3 1.3L9 12l-2 3H4l-1 1 3 2 2 3 1-1v-3l3-2 3.5 5.3c.3.4.8.5 1.3.3l.5-.2c.4-.3.6-.7.5-1.2z",
        "grid" to "M4 4h6v6H4z M14 4h6v6h-6z M4 14h6v6H4z M14 14h6v6h-6z",
        "shield" to "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z",
        "phone" to "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z M11 18h2",
        "arrowIn" to "M17 7 7 17 M17 17H7V7",
        "move" to "M7 7h13l-4-4 M17 17H4l4 4",
        "adjust" to "M12 20h9 M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z",
        "passport" to "M6 2h12a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z M12 14a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z M8.5 10.5h7 M9 18h6",
        "idcard" to "M3 5h18a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z M8 12a2 2 0 1 0 0-4 2 2 0 0 0 0 4z M5 16a3 3 0 0 1 6 0 M14 9h5 M14 13h4",
        "doc" to "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z M14 2v6h6 M8 13h8 M8 17h5",
        "camera" to "M4 7h3l2-3h6l2 3h3a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1z M12 17a4 4 0 1 0 0-8 4 4 0 0 0 0 8z",
        "trash" to "M3 6h18 M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2 M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6 M10 11v6 M14 11v6",
        "tag" to "M20.6 13.4 13.4 20.6a2 2 0 0 1-2.8 0L3 13V3h10l7.6 7.6a2 2 0 0 1 0 2.8z M7.5 7.5h.01",
        "note" to "M4 6h16 M4 12h16 M4 18h10",
        "split" to "M16 3h5v5 M8 3H3v5 M21 3l-9 9 M3 3l9 9v9",
        "image" to "M4 4h16v16H4z M4 16l5-5 4 4 3-3 4 4 M15 9h.01",
        "timer" to "M12 22a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M12 10v4l2 2 M9 2h6",
        "lock" to "M5 11h14v10H5z M8 11V7a4 4 0 0 1 8 0v4",
        "unlock" to "M5 11h14v10H5z M8 11V7a4 4 0 0 1 7.5-2",
        "card" to "M2 7a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2z M2 10h20 M6 15h4",
        "piggy" to "M19 5c-1.5 0-2.8 1.4-3 2-3.5-1.5-11-.3-11 5 0 1.8 0 3 2 4.5V20h4v-2h3v2h4v-4c1-.5 1.7-1 2-2h2v-4h-2c0-1-.5-1.5-1-2V5z M2 9v1c0 1.1.9 2 2 2h1 M16 11h.01",
        "bank" to "M3 10h18 M5 10v8 M9 10v8 M15 10v8 M19 10v8 M2 21h20 M12 3l9 4.5H3z",
        "cash" to "M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z M12 14a2 2 0 1 0 0-4 2 2 0 0 0 0 4z M6 12h.01 M18 12h.01",
        "trend" to "M22 7l-8.5 8.5-5-5L2 17 M16 7h6v6",
        "coin" to "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M9 7.5h4.5a2.25 2.25 0 0 1 0 4.5H9z M9 12h5a2.25 2.25 0 0 1 0 4.5H9z M9 7.5v9 M11 6v1.5 M11 16.5V18",
        "bell" to "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9 M10.3 21a1.94 1.94 0 0 0 3.4 0",
        "link" to "M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7 M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7",
        "bars" to "M4 20h16 M7 16v-4 M12 16V6 M17 16V9",
        "receipt" to "M5 3v18l2.3-1.5 2.4 1.5 2.3-1.5 2.3 1.5 2.4-1.5L19 21V3l-2.3 1.5L14.3 3 12 4.5 9.7 3 7.3 4.5z M9 9h6 M9 13h4",
        "user" to "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M4 21a8 8 0 0 1 16 0",
        "book" to "M4 19.5A2.5 2.5 0 0 1 6.5 17H20 M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z",
        "music" to "M9 18V5l12-2v13 M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6z M18 19a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
        "paw" to "M11 4a2 2 0 1 0 0 4 2 2 0 0 0 0-4z M18 8a2 2 0 1 0 0 4 2 2 0 0 0 0-4z M20 16a2 2 0 1 0 0 4 2 2 0 0 0 0-4z M9 10a5 5 0 0 1 5 5v3.5a3.5 3.5 0 0 1-6.8 1.2 4 4 0 0 0-2.4-2.4A3.5 3.5 0 0 1 5 10.5 5 5 0 0 1 9 10z",
        "bus" to "M8 6v6 M16 6v6 M2 12h20 M4 18V6a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v12z M4 18h16 M7 18v3 M17 18v3",
        "scissors" to "M6 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6z M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6z M20 4 8.1 15.9 M14.5 14.5 20 20 M8.1 8.1 12 12",
        "dumbbell" to "M6 6v12 M18 6v12 M3 9v6 M21 9v6 M6 12h12",
        "drop" to "M12 2.7l5.7 5.6a8 8 0 1 1-11.4 0z",
        "smile" to "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z M8 14s1.5 2 4 2 4-2 4-2 M9 9h.01 M15 9h.01",
        "percent" to "M19 5 5 19 M6.5 9a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z M17.5 20a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z",
        "briefcase" to "M4 7h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z M16 7V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v2 M2 13h20",
        "star" to "M12 2l3.1 6.3 6.9 1-5 4.9 1.2 6.8L12 17.8 5.8 21l1.2-6.8-5-4.9 6.9-1z",
        "key" to "M7.5 21a5.5 5.5 0 1 1 0-11 5.5 5.5 0 0 1 0 11z M11.4 11.6 21 2 M17 6l3 3 M14.5 8.5l2 2",
        "restart" to "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8 M3 3v5h5",
        "undo" to "M9 14 4 9l5-5 M4 9h10.5a5.5 5.5 0 0 1 0 11H11",
        "trophy" to "M8 21h8 M12 17v4 M7 4h10v5a5 5 0 0 1-10 0z M17 5h3v2a3 3 0 0 1-3 3 M7 5H4v2a3 3 0 0 0 3 3",
        // navigation and controls
        "nav_home" to "M3 10l9-7 9 7v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M9 22V12h6v10",
        "nav_budget" to "M21 12A9 9 0 1 1 12 3v9z M15 3.3A9 9 0 0 1 20.7 9H15z",
        "nav_money" to "M19 7V5a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v3 M3 6v12a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-3 M21 12h-4a2 2 0 0 0 0 4h4z",
        "nav_settings" to "M4 21v-7 M4 10V3 M12 21v-9 M12 8V3 M20 21v-5 M20 12V3 M1 14h6 M9 8h6 M17 16h6",
        "eye" to "M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z",
        "eyeOff" to "M3 3l18 18 M10.6 5.1A10 10 0 0 1 12 5c6.5 0 10 7 10 7a17 17 0 0 1-2.2 3 M6.6 6.6C3.8 8.4 2 12 2 12s3.5 7 10 7a9.7 9.7 0 0 0 5.4-1.6 M9.9 9.9a3 3 0 0 0 4.2 4.2",
        "plus" to "M12 5v14 M5 12h14",
        "minus" to "M5 12h14",
        "close" to "M18 6 6 18 M6 6l12 12",
        "back" to "M15 6l-6 6 6 6",
        "chevron" to "M9 6l6 6-6 6",
        "up" to "M6 15l6-6 6 6",
        "down" to "M6 9l6 6 6-6",
        "check" to "M5 12l5 5 9-10",
        "target" to "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0 M12 12h.01",
        "flag" to "M5 21V4 M5 4h11l-2 4 2 4H5",
        "trophy" to "M7 4h10v5a5 5 0 0 1-10 0z M7 6H4a3 3 0 0 0 3 4 M17 6h3a3 3 0 0 1-3 4 M12 14v4 M8 21h8",
        "search" to "M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14z M20 20l-4-4",
        "pencil" to "M12 20h9 M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z",
        "backspace" to "M21 4H8l-7 8 7 8h13a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2z M18 9l-6 6 M12 9l6 6",
        "sparkle" to "M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9z",
        "calendar" to "M3 6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M16 2v4 M8 2v4 M3 10h18",
        "share" to "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8 M16 6l-4-4-4 4 M12 2v13"
    )

    /** Icons a category can use. */
    val categoryChoices = listOf("bag", "utensils", "coffee", "fuel", "car", "cart", "shirt", "gamepad", "repeat", "heart", "gift", "home", "health", "plane", "book", "music", "paw", "shield", "phone", "bus", "scissors", "dumbbell", "drop", "smile", "percent", "briefcase", "star", "key", "undo", "trophy", "bank", "cash", "receipt", "trend", "sparkle", "user", "grid")

    private val cache = HashMap<String, ImageVector>()

    fun vector(name: String): ImageVector = cache.getOrPut(name) {
        val d = paths[name] ?: paths.getValue("grid")
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
            .build()
    }
}

@Composable
fun LineIcon(name: String, tint: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    if (name.startsWith("cat:")) return CatGlyph(name.removePrefix("cat:"), tint, size, modifier)
    Icon(imageVector = Ic.vector(name), contentDescription = null, tint = tint, modifier = modifier.size(size))
}
