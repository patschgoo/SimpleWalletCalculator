package app.simplewallet.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Numbers line up in lists: tabular figures. */
fun num(size: TextUnit, weight: FontWeight = FontWeight.SemiBold, color: Color = Color.Unspecified) =
    TextStyle(fontFamily = Inter, fontSize = size, fontWeight = weight, color = color, fontFeatureSettings = "tnum", letterSpacing = 0.sp)

fun Modifier.tap(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

/** Reserves a 48 dp finger-sized area around something drawn smaller. */
fun Modifier.touch48(): Modifier = this.minimumInteractiveComponentSize()

/**
 * Font size for a big amount: [max] while the text has at most [fits] characters,
 * then smaller in steps so it stays on one line (never below 60 %).
 */
fun fitSize(text: String, max: TextUnit, fits: Int): TextUnit {
    if (text.length <= fits) return max
    val f = (fits.toFloat() / text.length).coerceAtLeast(0.6f)
    return (max.value * f).sp
}

@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    var m = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface)
    if (p.dark) m = m.border(1.dp, p.edge, RoundedCornerShape(20.dp))
    if (onClick != null) m = m.tap(onClick)
    Column(m.padding(padding), content = content)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    // No extra space on top: the title sits on its card (14 Dec "less space" pick 9A).
    // Large text: what stands on the right moves under the title when both don't fit.
    if (trailing != null && bigText()) { FlowRow(modifier.fillMaxWidth().found(text).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(text, color = P.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        trailing()
    }; return }
    Row(modifier.fillMaxWidth().found(text).padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = P.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.invoke()
    }
}

@Composable
fun TextButtonSmall(text: String, color: Color = P.acc, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).tap(onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Chip(icon: String, bg: Color, fg: Color, size: Dp = 40.dp, iconSize: Dp = 20.dp, radius: Dp = 12.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(radius)).background(bg), contentAlignment = Alignment.Center) {
        LineIcon(icon, fg, iconSize)
    }
}

@Composable
fun LetterChip(letter: String, bg: Color, fg: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(letter, color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Segmented control with equal pills. With fitLabels, and only when a label doesn't fit its equal pill on one line,
 * each pill gets room for its own label instead (so "Everyday" never breaks mid-word); text shrinks only as much as
 * needed if the whole row still doesn't fit (small phones, big system font). Without fitLabels a label may still wrap
 * onto two lines at a space, but if one of its words is too wide for the pill the same fitting kicks in, so no
 * selector ever splits a word.
 */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 44.dp, fontSize: TextUnit = 13.sp, onSheet: Boolean = false, fitLabels: Boolean = false) {
    val p = P
    val track = p.surface2
    val selBg = p.accSoft
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Measure with the exact style the label is drawn with (the app's Inter font, not the system default),
    // otherwise a label can measure as fitting and still break when drawn.
    val style = androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = fontSize, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp))
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val n = options.size.coerceAtLeast(1)
        fun w(t: String) = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width.toFloat() + 2f
        // Whole label on one line, and its longest single word.
        val widths = options.map { (_, label) -> w(label) }
        val wordWidths = options.map { (_, label) -> label.split(' ').filter { it.isNotEmpty() }.maxOfOrNull { w(it) } ?: 0f }
        val gapsPx = with(density) { (8.dp + 4.dp * (n - 1)).toPx() }
        // When every label already fits in equal pills, keep the equal look as it always was.
        val equalArea = (constraints.maxWidth - gapsPx) / n - with(density) { 4.dp.toPx() }
        // Large text: every label may use two lines, so none has to get smaller while its words fit.
        val big = bigText()
        val equal = if (fitLabels && !big) widths.max() <= equalArea else wordWidths.max() <= equalArea
        val fixed = gapsPx + with(density) { (12.dp * n).toPx() }
        val avail = (constraints.maxWidth - fixed).coerceAtLeast(1f)
        val need = if (big) wordWidths else widths
        val total = need.sum().coerceAtLeast(1f)
        // Shrink just enough that every label fits on one line; no floor, so a word is never cut.
        val scale = if (equal || total <= avail) 1f else (avail * 0.97f / total).coerceIn(0.3f, 1f)
        val slack = ((avail - total * scale) / n).coerceAtLeast(0f)
        val fs = fontSize * scale
        val padPx = with(density) { 12.dp.toPx() }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(track).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { i, (value, label) ->
                val on = value == selected
                Box(
                    Modifier.weight(if (equal) 1f else need[i] * scale + slack + padPx).heightIn(min = height)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (on) selBg else Color.Transparent)
                        .semantics { this.selected = on; role = Role.Tab }
                        .tap { onSelect(value) },
                    contentAlignment = Alignment.Center
                ) {
                    // Fitted pills are one line by construction; equal pills without fitLabels may wrap at a space only.
                    val oneLine = !big && (!equal || fitLabels)
                    Text(label, color = if (on) p.acc else p.muted, style = style, fontSize = fs,
                        maxLines = if (oneLine) 1 else 2, softWrap = !oneLine, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, lineHeight = fs * 1.15f,
                        modifier = Modifier.padding(horizontal = if (equal) 2.dp else 6.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
fun Switch(on: Boolean) {
    val p = P
    val x by animateDpAsState(if (on) 23.dp else 3.dp, tween(200), label = "switch")
    Box(Modifier.width(48.dp).height(28.dp).clip(CircleShape).background(if (on) p.acc else if (p.dark) p.dash else Color(0xFF7B808A))) {
        Box(Modifier.offset(x = x, y = 3.dp).size(22.dp).clip(CircleShape).background(Color.White))
    }
}

/** Settings rows show a small icon in front of the label when this map has one for it. */
val LocalRowIcons = androidx.compose.runtime.staticCompositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
internal fun RowIcon(label: String) {
    val icon = LocalRowIcons.current[label] ?: return
    Chip(icon, P.surface2, P.text, 36.dp, 18.dp, 10.dp)
}

/** The setting looked for ("Open this setting", the search on Settings): it scrolls into view and lights up for a moment. */
internal val LocalFind = androidx.compose.runtime.staticCompositionLocalOf<String?> { null }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.found(label: String): Modifier {
    if (LocalFind.current != label) return this
    val view = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val glow = remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(label) {
        kotlinx.coroutines.delay(150)
        view.bringIntoView()
        kotlinx.coroutines.delay(900)
        glow.animateTo(0f, androidx.compose.animation.core.tween(900))
    }
    val c = P.acc
    return this.bringIntoViewRequester(view).drawBehind {
        if (glow.value > 0f) drawRoundRect(c.copy(alpha = 0.28f * glow.value), androidx.compose.ui.geometry.Offset(-8.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(size.width + 16.dp.toPx(), size.height), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
    }
}

@Composable
fun ToggleRow(label: String, sub: String?, on: Boolean, onFlip: () -> Unit, modifier: Modifier = Modifier) {
    // Read out as one switch with its state ("on" / "off") by TalkBack.
    Row(modifier.fillMaxWidth().found(label).semantics(mergeDescendants = true) { role = Role.Switch; toggleableState = ToggleableState(on) }.tap(onFlip).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RowIcon(label)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(label, color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) EvenText(sub, color = P.muted, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Switch(on)
    }
}

@Composable
fun NavRow(label: String, value: String = "", sub: String? = null, valueColor: Color = P.muted, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().found(label).tap(onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RowIcon(label)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(label, color = P.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (sub != null) EvenText(sub, color = P.muted, fontSize = 12.sp)
        }
        if (value.isNotEmpty()) Text(value, style = num(15.sp, FontWeight.SemiBold, valueColor), maxLines = 1, softWrap = false)
        LineIcon("chevron", P.muted, 16.dp)
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
}

@Composable
fun Pill(text: String, on: Boolean, icon: String? = null, iconColor: Color? = null, onClick: () -> Unit) {
    val p = P
    Row(
        Modifier.touch48().heightIn(min = 36.dp).clip(CircleShape)
            .background(if (on) p.accSoft else Color.Transparent)
            .then(if (on) Modifier else Modifier.border(1.dp, p.line, CircleShape))
            .semantics { selected = on; role = Role.Button }
            .tap(onClick).padding(start = if (icon != null) 11.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) LineIcon(icon, iconColor ?: if (on) p.acc else p.muted, 16.dp)
        FitLabel(text, if (on) p.acc else p.muted, 13.sp, FontWeight.SemiBold, extra = 0.dp)
    }
}

/** A grey button: a screen reader says that it isn't available yet instead of sounding like a normal one. */
private fun notYet(): Modifier = Modifier.semantics { role = androidx.compose.ui.semantics.Role.Button; disabled(); stateDescription = tr("not available yet") }

@Composable
fun BigButton(text: String, enabled: Boolean = true, modifier: Modifier = Modifier, bg: Color = P.acc, fg: Color = P.accInk, sub: String? = null, onClick: () -> Unit) {
    val p = P
    val ink = if (enabled) fg else p.muted
    Column(
        modifier.fillMaxWidth().heightIn(min = 56.dp).rowTall().clip(RoundedCornerShape(16.dp))
            .background(if (enabled) bg else p.surface2)
            .then(if (enabled) Modifier.tap(onClick) else notYet())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
    ) {
        FitLabel(text, ink, 16.sp, FontWeight.Bold)
        if (sub != null) Text(sub, color = ink.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, bg: Color = P.surface2, fg: Color = P.text, height: Dp = 48.dp, onClick: () -> Unit) {
    Box(modifier.touch48().heightIn(min = height).rowTall().clip(RoundedCornerShape(12.dp)).background(bg).tap(onClick).padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        FitLabel(text, fg, 14.sp, FontWeight.SemiBold)
    }
}

/** The labels of the buttons in one [ButtonRow]: each says how small it must get, the row uses the smallest for all. */
class FitGroup {
    internal val need = androidx.compose.runtime.mutableStateMapOf<Any, Float>()
    val scale: Float get() = need.values.minOrNull() ?: 1f
}

val LocalFitGroup = androidx.compose.runtime.staticCompositionLocalOf<FitGroup?> { null }

/**
 * Buttons side by side (a [Row] with the same parameters). When one label is too long for its button, every
 * label in the row gets the same smaller size, so the buttons keep equal widths and one text size.
 */
@Composable
fun ButtonRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.() -> Unit
) {
    val group = remember { FitGroup() }
    androidx.compose.runtime.CompositionLocalProvider(LocalFitGroup provides group) {
        // One label on two lines: the buttons beside it get just as tall.
        Row(if (bigText()) modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max) else modifier, horizontalArrangement, verticalAlignment, content)
    }
}

/** The phone's text size is turned up: labels go onto two lines and buttons grow, instead of the text getting smaller again (25 Dec pick 96 A). */
@Composable
internal fun bigText(): Boolean = LocalDensity.current.fontScale > 1.05f

/** Inside a [ButtonRow] with large text: as tall as the tallest button. */
@Composable
internal fun Modifier.rowTall(): Modifier = if (LocalFitGroup.current != null && bigText()) this.fillMaxHeight() else this

/**
 * A one-line button label that is never cut with "…": too long for the button, it first uses less side padding
 * ([extra] each side goes), then gets smaller (to about 80 %, further only if it still wouldn't fit).
 * Inside a [ButtonRow] all labels share the smallest size.
 */
@Composable
fun FitLabel(text: String, color: Color, fontSize: TextUnit, fontWeight: FontWeight, extra: Dp = 6.dp) {
    val group = LocalFitGroup.current
    val key = remember { Any() }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = androidx.compose.material3.LocalTextStyle.current.merge(TextStyle(fontSize = fontSize, fontWeight = fontWeight, letterSpacing = 0.sp))
    var need by remember(text, fontSize) { mutableFloatStateOf(1f) }
    var roomy by remember(text, fontSize) { androidx.compose.runtime.mutableStateOf(true) }
    if (group != null) androidx.compose.runtime.DisposableEffect(group, key) { onDispose { group.need.remove(key) } }
    val scale = minOf(need, group?.scale ?: 1f)
    val two = bigText() && text.trim().contains(' ')
    Text(text, Modifier.padding(horizontal = if (roomy) extra else 0.dp), color = color, style = style, fontSize = fontSize * scale, lineHeight = if (two) fontSize * scale * 1.2f else TextUnit.Unspecified,
        textAlign = TextAlign.Center, maxLines = if (two) 2 else 1, softWrap = two, overflow = TextOverflow.Ellipsis, onTextLayout = { r ->
            val padPx = with(density) { (extra * 2).toPx() }
            val room = r.layoutInput.constraints.maxWidth.toFloat() + if (roomy) padPx else 0f
            fun wide(t: String) = measurer.measure(t, style, softWrap = false, maxLines = 1).size.width.toFloat() + 1f
            // On two lines the wider half counts, split at the space that suits best.
            val full = if (!two) wide(text) else text.trim().indices.filter { text.trim()[it] == ' ' }.minOf { i -> maxOf(wide(text.trim().take(i)), wide(text.trim().drop(i + 1))) }.coerceAtMost(wide(text))
            val nowRoomy = full + padPx <= room
            val nowNeed = if (full <= room) 1f else (room / full * 0.98f).coerceIn(0.6f, 1f)
            if (nowRoomy != roomy) roomy = nowRoomy
            if (nowNeed != need) need = nowNeed
            if (group != null && group.need[key] != nowNeed) group.need[key] = nowNeed
        })
}

@Composable
fun IconButtonBox(icon: String, description: String, bg: Color = P.surface, tint: Color = P.text, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        Modifier.touch48().size(size).clip(RoundedCornerShape(14.dp)).background(bg).tap(onClick)
            .then(Modifier.semanticsLabel(description)),
        contentAlignment = Alignment.Center
    ) { LineIcon(icon, tint, 20.dp) }
}

/**
 * A small icon button that takes little room in its row (14 Dec "less space" pick 2A).
 * Compose still gives it a finger-sized tap area, since clickable areas under 48 dp are expanded for touch.
 */
@Composable
fun SmallIconButton(icon: String, description: String, tint: Color = P.muted, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).tap(onClick).semanticsLabel(description), contentAlignment = Alignment.Center) { LineIcon(icon, tint, 18.dp) }
}

fun Modifier.semanticsLabel(label: String): Modifier = this.semantics { contentDescription = label }

@Composable
fun InputField(
    value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    icon: String? = null, numeric: Boolean = false, bg: Color = P.surface,
    /** Opens with the keyboard up (search). */ focus: Boolean = false
) {
    val p = P
    val manager = androidx.compose.ui.platform.LocalFocusManager.current
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    if (focus) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    // Next jumps to the next field; the last one shows Done, which closes the keyboard.
    val action = if (icon == "search") androidx.compose.ui.text.input.ImeAction.Search else if (numeric) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Next
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .then(if (p.dark) Modifier.border(1.dp, p.edge, RoundedCornerShape(14.dp)) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) LineIcon(icon, p.muted, 18.dp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = p.muted, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 16.sp, fontFamily = Inter, letterSpacing = 0.sp),
                cursorBrush = SolidColor(p.acc),
                keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = action)
                else KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = action),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onNext = { if (!manager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down)) manager.clearFocus() },
                    onDone = { manager.clearFocus() }, onSearch = { manager.clearFocus() }
                ),
                modifier = Modifier.fillMaxWidth().then(if (focus) Modifier.focusRequester(requester) else Modifier)
            )
        }
    }
}

/** A number typed right inside a sentence ("1 € = 162 ¥"): big, centred, underlined in the accent. */
@Composable
fun InlineNumber(value: String, onChange: (String) -> Unit, placeholder: String = "?", size: TextUnit = 22.sp, label: String? = null) {
    val p = P
    Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Min).widthIn(min = 48.dp, max = 120.dp).then(if (label != null) Modifier.semanticsLabel(label) else Modifier)) {
        Box(contentAlignment = Alignment.Center) {
            if (value.isEmpty()) Text(placeholder, color = p.muted, fontSize = size, fontWeight = FontWeight.SemiBold)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = size, fontFamily = Inter, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center, letterSpacing = 0.sp),
                cursorBrush = SolidColor(p.acc),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(p.acc))
    }
}

/** A small round button with a symbol, for next to a sentence. */
@Composable
fun RoundIcon(symbol: String, label: String, color: Color = P.text, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(P.surface2).semanticsLabel(label).tap(onClick), contentAlignment = Alignment.Center) {
        Text(symbol, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Width of a sheet shown as a floating panel on the right on wide screens ([isWideLayout], 840 dp and wider). */
internal val SIDE_PANEL_WIDTH = 430.dp

/**
 * On wide screens sheets don't cover the side rail from the bottom: they float as a panel on the right,
 * [tall] = full height, else as high as their content at the bottom right. On phones: full width, as before.
 */
internal fun Modifier.sidePanel(tall: Boolean): Modifier =
    this.width(SIDE_PANEL_WIDTH).then(if (tall) Modifier.fillMaxHeight() else Modifier).shadow(16.dp, RoundedCornerShape(28.dp))

/**
 * The screen's system bars (status bar, navigation/gesture bar), read where a dialog is opened. A dialog window
 * doesn't always get its own insets (Android 15 draws it edge to edge but Compose sees 0), so [SheetDialog]
 * passes these in and [dialogBars] pads with whichever is larger.
 */
internal val LocalScreenBars = staticCompositionLocalOf { WindowInsets(0, 0, 0, 0) }

/**
 * A full-screen dialog window for sheets and full-screen forms, drawn edge to edge so that the content can keep
 * itself clear of the status bar, the navigation/gesture bar and the keyboard (use [dialogBars] + imePadding).
 * Without this, a button at the bottom of a sheet sits behind the gesture bar ("Edit goal", 12 Dec).
 */
@Composable
fun SheetDialog(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current
    val outer = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val bars = WindowInsets(outer.getLeft(density, dir), outer.getTop(density), outer.getRight(density, dir), outer.getBottom(density))
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        CompositionLocalProvider(LocalScreenBars provides bars) { content() }
    }
}

/** Padding that keeps content in a [SheetDialog] clear of the given system bar sides (the dialog's own or the screen's). */
@Composable
fun Modifier.dialogBars(sides: WindowInsetsSides): Modifier {
    val own = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(sides)
    return this.windowInsetsPadding(own.union(LocalScreenBars.current.only(sides)))
}

/** Rounded on top for a bottom sheet, all round for a side panel. */
internal fun sheetShape(side: Boolean, corner: Dp = 28.dp): RoundedCornerShape =
    if (side) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = corner, topEnd = corner)

/** The box a sheet sits in: bottom centre on phones; on wide screens on the right, clear of the screen edges. */
internal fun Modifier.sheetArea(side: Boolean): Modifier = if (side) this.padding(12.dp) else this

/**
 * A sheet that slides up from the bottom over a dimmed screen.
 * [full] makes it reach almost to the top (used for the entry keypad).
 * [dim] darkens the screen behind it; off when it opens on top of another sheet.
 * On wide screens it slides in from the right as a floating side panel instead.
 */
@Composable
fun Sheet(visible: Boolean, onClose: () -> Unit, full: Boolean = false, dim: Boolean = true, footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    val side = isWideLayout()
    if (visible) BackHandler(onBack = onClose)
    AnimatedVisibility(visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        // [dim] is off when another sheet is already open below, so the screen isn't darkened twice.
        Box(Modifier.fillMaxSize().background(if (dim) p.scrim else Color.Transparent).clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClose))
    }
    AnimatedVisibility(
        visible,
        enter = if (side) slideInHorizontally(tween(260)) { it } else slideInVertically(tween(260)) { it },
        exit = if (side) slideOutHorizontally(tween(200)) { it } else slideOutVertically(tween(200)) { it }
    ) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(if (side) WindowInsets.systemBars else WindowInsets.statusBars).sheetArea(side),
            contentAlignment = if (side) Alignment.CenterEnd else Alignment.BottomCenter
        ) {
            val shape = sheetShape(side)
            val outer = Modifier
                .then(
                    if (side) Modifier.sidePanel(tall = true)
                    else Modifier.fillMaxWidth().then(if (full) Modifier.padding(top = 12.dp).fillMaxSize() else Modifier.padding(top = 24.dp))
                )
                .pullClose(!side, onClose)
                .clip(shape).background(p.bg)
                .clickable(interactionSource = MutableInteractionSource(), indication = null) { }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
            val pad = Modifier.padding(start = 18.dp, end = 18.dp, top = if (side) 16.dp else 8.dp, bottom = 16.dp)
            if (full) {
                Column(outer.then(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!side) Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.35f)).align(Alignment.CenterHorizontally))
                    content()
                }
            } else Column(outer) {
                // A form taller than the screen scrolls; "More below" says so, and Save can sit pinned under it (13 Dec, 1 C / 2 B).
                val scroll = rememberScrollState()
                val slot = remember { FooterSlot() }
                Box(Modifier.weight(1f, fill = false)) {
                    Column(Modifier.verticalScroll(scroll).then(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // The grab line belongs to a sheet from the bottom, not to the side panel.
                        if (!side) Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.35f)).align(Alignment.CenterHorizontally))
                        androidx.compose.runtime.CompositionLocalProvider(LocalFooterSlot provides slot) { content() }
                    }
                    MoreBelow(scroll)
                }
                if (footer != null) PinnedFooter(footer) else FooterOf(slot)
            }
        }
    }
}

/** In a scrolling form: a soft fade and a "More below" pill at the bottom edge while there is more to scroll to. */
@Composable
fun BoxScope.MoreBelow(scroll: androidx.compose.foundation.ScrollState) {
    val p = P
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    AnimatedVisibility(scroll.canScrollForward, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
        Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg))).padding(top = 24.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier.touch48().clip(CircleShape).background(p.surface2).tap { scope.launch { scroll.animateScrollBy(scroll.viewportSize * 0.7f) } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LineIcon("down", p.text, 16.dp)
                Text(tr("More below"), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Where a form's [FormFooter] goes: the pinned place under it, given by the sheet the form is in. */
class FooterSlot { internal var content by androidx.compose.runtime.mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null) }

val LocalFooterSlot = androidx.compose.runtime.compositionLocalOf<FooterSlot?> { null }

/**
 * The Save button of a form (25 Dec pick 6A): always at the bottom, under what scrolls. Written where the form knows its
 * values; the sheet around it draws it pinned. Outside such a sheet it stays where it is.
 */
@Composable
fun ColumnScope.FormFooter(content: @Composable ColumnScope.() -> Unit) {
    val slot = LocalFooterSlot.current
    if (slot == null) { content(); return }
    androidx.compose.runtime.SideEffect { slot.content = content }
    androidx.compose.runtime.DisposableEffect(slot) { onDispose { slot.content = null } }
}

/** Draws what the form put into [slot]. On its own, so a change there doesn't redraw the form. */
@Composable
internal fun ColumnScope.FooterOf(slot: FooterSlot) { slot.content?.let { PinnedFooter(it) } }

/** Save (and friends) pinned under a scrolling form, so it is never cut off; a thin line marks where the form ends. */
@Composable
fun ColumnScope.PinnedFooter(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))
    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

/** The smaller Save of a long form (user note 13 Dec: "save button maybe smaller"). */
@Composable
fun SaveButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val p = P
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (enabled) p.acc else p.surface2)
            .then(if (enabled) Modifier.tap(onClick) else notYet()),
        contentAlignment = Alignment.Center
    ) { FitLabel(text, if (enabled) p.accInk else p.muted, 15.sp, FontWeight.Bold) }
}

@Composable
fun SheetHeader(title: String, sub: String? = null, icon: String? = null, onClose: () -> Unit, extra: (@Composable RowScope.() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) Chip(icon, P.accSoft, P.acc, 48.dp, 24.dp, 14.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            EvenText(title, Modifier.semantics { heading() }, color = P.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = P.muted, fontSize = 13.sp)
        }
        extra?.invoke(this)
        IconButtonBox("close", tr("Close"), onClick = onClose)
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).height(height).clip(CircleShape).background(color))
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun BoxScope.Centered(content: @Composable () -> Unit) {
    Box(Modifier.align(Alignment.Center)) { content() }
}

/**
 * Text that never leaves one word (or symbol) alone on its last line: when that would happen, the text
 * gets a little smaller (down to 86%) so it fits on fewer lines. Otherwise it is plain [Text].
 */
@Composable
fun EvenText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = if (fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) fontSize else androidx.compose.material3.LocalTextStyle.current.fontSize
    var scale by remember(text) { mutableFloatStateOf(1f) }
    val lh = if (lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) lineHeight * scale else lineHeight
    // Page titles: a screen reader can jump from one to the next.
    val title = base.value >= 22f && fontWeight == FontWeight.SemiBold && text.any { it.isLetter() } && text.none { it.isDigit() }
    Text(text, if (title) modifier.semantics { heading() } else modifier, color = color, fontSize = base * scale, fontWeight = fontWeight, textAlign = textAlign, lineHeight = lh, onTextLayout = { r ->
        val split = splitsWord(r)
        if (scale == 1f && (split || loneLastWord(r))) {
            val w = r.layoutInput.constraints.maxWidth
            var f = 0.97f
            // A split word may shrink as far as needed; a lone last word only a little.
            val floor = if (split) 0.5f else 0.86f
            var fallback = 0f
            while (f >= floor) {
                val style = r.layoutInput.style.copy(fontSize = base * f, lineHeight = if (lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) lineHeight * f else lineHeight)
                val m = measurer.measure(r.layoutInput.text, style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = w))
                if (!splitsWord(m)) {
                    if (!loneLastWord(m)) { scale = f; break }
                    if (split) { fallback = f; break }
                }
                f -= 0.03f
            }
            if (scale == 1f && split) scale = if (fallback > 0f) fallback else 0.5f
        }
    })
}

/** True when a line ends inside a word (the word didn't fit the width, so it was cut onto the next line). */
fun splitsWord(r: androidx.compose.ui.text.TextLayoutResult): Boolean {
    val t = r.layoutInput.text.text
    for (i in 0 until r.lineCount - 1) {
        val end = r.getLineEnd(i)
        if (end <= 0 || end >= t.length) continue
        val a = t[end - 1]; val b = t[end]
        if (!a.isWhitespace() && !b.isWhitespace() && a != '-' && a != '/' && a != '\u00B7' && a != '\u00AD') return true
    }
    return false
}

/**
 * Text that never cuts a word in two: if a word doesn't fit (narrow tile, big system font, long German word),
 * the text gets smaller until every word stays whole within [maxLines]. Measured with the drawn style (Inter).
 */
@Composable
fun WholeWordText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1
) {
    val measurer = rememberTextMeasurer()
    val base = if (fontSize != TextUnit.Unspecified) fontSize else androidx.compose.material3.LocalTextStyle.current.fontSize
    var scale by remember(text) { mutableFloatStateOf(1f) }
    val lh = if (lineHeight != TextUnit.Unspecified) lineHeight * scale else lineHeight
    // Page titles: a screen reader can jump from one to the next.
    val title = base.value >= 22f && fontWeight == FontWeight.SemiBold && text.any { it.isLetter() } && text.none { it.isDigit() }
    Text(text, if (title) modifier.semantics { heading() } else modifier, color = color, fontSize = base * scale, fontWeight = fontWeight, textAlign = textAlign, lineHeight = lh,
        maxLines = maxLines, minLines = minLines, overflow = TextOverflow.Ellipsis, onTextLayout = { r ->
        if (scale == 1f && (splitsWord(r) || r.hasVisualOverflow)) {
            val w = r.layoutInput.constraints.maxWidth
            var f = 0.95f
            var pick = 0.5f
            while (f >= 0.5f) {
                val style = r.layoutInput.style.copy(fontSize = base * f, lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight * f else lineHeight)
                val m = measurer.measure(r.layoutInput.text, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = w))
                if (!splitsWord(m) && !m.hasVisualOverflow) { pick = f; break }
                f -= 0.05f
            }
            scale = pick
        }
    })
}

/** One-line text (amounts) that gets smaller when it is wider than its space, instead of being cut off at the edge. */
@Composable
fun FitLine(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    var scale by remember(text, style.fontSize) { mutableFloatStateOf(1f) }
    val st = style.copy(fontSize = style.fontSize * scale)
    Text(text, modifier, style = st, maxLines = 1, softWrap = false, onTextLayout = { r ->
        if (scale == 1f && r.hasVisualOverflow) {
            val w = r.layoutInput.constraints.maxWidth
            val full = measurer.measure(text, r.layoutInput.style, softWrap = false, maxLines = 1).size.width.toFloat()
            if (full > 0f && w > 0) scale = (w / full * 0.98f).coerceIn(0.4f, 1f)
        }
    })
}

private fun loneLastWord(r: androidx.compose.ui.text.TextLayoutResult): Boolean {
    if (r.lineCount < 2) return false
    val last = r.lineCount - 1
    val t = r.layoutInput.text.text.substring(r.getLineStart(last), r.getLineEnd(last)).trim()
    return t.isNotEmpty() && !t.contains(' ')
}

/** A small sheet from the bottom with a title and one choice per row (radio style). */
@Composable
fun BottomChoices(title: String, choices: List<Pair<String, Boolean>>, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val p = P
    val side = isWideLayout()
    SheetDialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = MutableInteractionSource(), indication = null, onClick = onClose)
            .dialogBars(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).padding(top = 24.dp).sheetArea(side), contentAlignment = if (side) Alignment.BottomEnd else Alignment.BottomCenter) {
            Column(
                Modifier.then(if (side) Modifier.sidePanel(tall = false) else Modifier.fillMaxWidth()).pullClose(!side, onClose).clip(sheetShape(side)).background(p.bg)
                    .clickable(interactionSource = MutableInteractionSource(), indication = null) { }
                    .dialogBars(WindowInsetsSides.Bottom).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.35f)).align(Alignment.CenterHorizontally))
                Text(title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 6.dp))
                choices.forEachIndexed { i, (label, on) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.accSoft else p.surface)
                            .then(if (on) Modifier.border(1.5.dp, p.acc, RoundedCornerShape(14.dp)) else Modifier)
                            .semantics { selected = on; role = Role.RadioButton }
                            .tap { onPick(i) }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.size(20.dp).clip(CircleShape).border(if (on) 6.dp else 2.dp, if (on) p.acc else p.dash, CircleShape))
                        Text(label, color = if (on) p.acc else p.text, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/** Delete (or End): always the last line of its form, in orange, and it always asks (25 Dec pick 93 A). */
@Composable
internal fun DeleteLine(text: String = tr("Delete"), bg: Color = P.surface2, onClick: () -> Unit) = SoftButton(text, Modifier.fillMaxWidth(), bg = bg, fg = P.warn, onClick = onClick)

/** "+ Add" at the top right of a section or page (25 Dec pick 94 A). */
@Composable
internal fun AddLink(onClick: () -> Unit) = TextButtonSmall(trAs("add.link", "+ Add"), onClick = onClick)

/** "See all 12" under a list that shows only its first ones; tapped again it folds up. */
@Composable
internal fun SeeAll(n: Int, open: Boolean = false, onClick: () -> Unit) = TextButtonSmall(if (open) tr("Show less") else tr("See all %1\$s", n), onClick = onClick)
