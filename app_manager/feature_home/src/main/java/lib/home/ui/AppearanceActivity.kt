package lib.home.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.home.R
import lib.toolkit.base.managers.colors.AppColors
import lib.toolkit.base.managers.colors.AppPalette
import lib.toolkit.base.managers.colors.Appearance
import lib.toolkit.base.managers.colors.AppearanceStore
import lib.toolkit.base.managers.colors.SystemColors
import lib.toolkit.base.managers.colors.Tone
import lib.toolkit.base.managers.colors.Role as ColorRole

/** How the app looks: light or dark, its colour and what is behind on a dark screen, each chosen by a picture of it. */
class AppearanceActivity : AppCompatActivity() {

    private val store by lazy { AppearanceStore(this) }
    private var appearance by mutableStateOf(Appearance())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appearance = store.read()
        val ofPhone = AppColors.ofPhone(this)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.look_title, backListener = ::finish) }
                    ) { Choices(appearance, ofPhone, ::choose) }
                }
            }
        })
    }

    private fun choose(chosen: Appearance) {
        val before = appearance
        if (chosen == before) return
        store.write(chosen)
        appearance = chosen
        if (chosen.mode != before.mode) AppCompatDelegate.setDefaultNightMode(AppearanceStore.nightMode(chosen.mode)) else recreate()
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, AppearanceActivity::class.java))

        /** What is chosen, in a few words. */
        fun describe(context: Context): String {
            val chosen = AppearanceStore(context).read()
            return context.getString(chosen.mode.title) + if (AppColors.areSupported) ", " + context.getString(chosen.accent.title).lowercase() else ""
        }
    }
}

private val Appearance.Mode.title: Int
    get() = when (this) {
        Appearance.Mode.SYSTEM -> R.string.look_system
        Appearance.Mode.LIGHT -> R.string.look_light
        Appearance.Mode.DARK -> R.string.look_dark
    }

private val Appearance.Accent.title: Int
    get() = when (this) {
        Appearance.Accent.BLUE -> R.string.look_blue
        Appearance.Accent.SYSTEM -> R.string.look_phone
        Appearance.Accent.GREEN -> R.string.look_green
        Appearance.Accent.VIOLET -> R.string.look_violet
        Appearance.Accent.ORANGE -> R.string.look_orange
        Appearance.Accent.ROSE -> R.string.look_rose
        Appearance.Accent.GRAPHITE -> R.string.look_gray
    }

private val Appearance.Dark.title: Int
    get() = if (this == Appearance.Dark.BLACK) R.string.look_black else R.string.look_graphite

@Composable
private fun Choices(appearance: Appearance, ofPhone: SystemColors?, onChoose: (Appearance) -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (mode in Appearance.Mode.entries) Picture(stringResource(mode.title), appearance.mode == mode, Modifier.weight(1f), { onChoose(appearance.copy(mode = mode)) }) {
                val light = Look.of(appearance, ofPhone, isDark = false)
                val dark = Look.of(appearance, ofPhone, isDark = true)
                screen(if (mode == Appearance.Mode.DARK) dark else light)
                if (mode == Appearance.Mode.SYSTEM) clipRect(left = size.width / 2) { screen(dark) }
            }
        }
        if (AppColors.areSupported) {
            Header(R.string.look_colour)
            Colours(appearance, ofPhone, onChoose)
            Header(R.string.look_behind)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (dark in Appearance.Dark.entries) Picture(stringResource(dark.title), appearance.dark == dark, Modifier.weight(1f), { onChoose(appearance.copy(dark = dark)) }) {
                    screen(Look.of(appearance.copy(dark = dark), ofPhone, isDark = true))
                }
                // As wide as those above
                Box(modifier = Modifier.weight(1f))
            }
            Text(
                text = stringResource(R.string.look_behind_hint),
                style = MaterialTheme.typography.body2,
                color = MaterialTheme.colors.colorTextSecondary
            )
        }
    }
}

@Composable
private fun Header(text: Int) =
    Text(text = stringResource(text), modifier = Modifier.padding(top = 12.dp), fontSize = 18.sp, color = MaterialTheme.colors.onBackground)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Colours(appearance: Appearance, ofPhone: SystemColors?, onChoose: (Appearance) -> Unit) {
    val isLight = MaterialTheme.colors.isLight
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (accent in Appearance.Accent.entries.filter { it != Appearance.Accent.SYSTEM || ofPhone != null }) {
            val color = AppPalette.shown(accent, ofPhone).color(isLight)
            val name = stringResource(accent.title)
            val isChosen = appearance.accent == accent
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(isChosen, role = Role.RadioButton) { onChoose(appearance.copy(accent = accent)) }
                    .semantics { contentDescription = name }
                    .border(2.dp, if (isChosen) color else Color.Transparent, CircleShape)
                    .padding(5.dp)
                    .background(color, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val icon = when {
                    isChosen -> R.drawable.ic_home_check
                    accent == Appearance.Accent.SYSTEM -> R.drawable.ic_home_wallpaper
                    else -> null
                }
                if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = if (isLight) Color.White else Color(0xFF17171C))
            }
        }
    }
    Text(stringResource(appearance.accent.title), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
}

@Composable
private fun Picture(name: String, isChosen: Boolean, modifier: Modifier, onChoose: () -> Unit, draw: DrawScope.() -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier.clip(shape).selectable(isChosen, role = Role.RadioButton, onClick = onChoose).padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.62f)
                .clip(shape)
                .border(if (isChosen) 3.dp else 1.dp, if (isChosen) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface.copy(alpha = 0.2f), shape),
            onDraw = draw
        )
        Text(
            text = name,
            modifier = Modifier.padding(top = 8.dp),
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            color = if (isChosen) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground
        )
    }
}

private fun Tone.color(isLight: Boolean) = Color((if (isLight) light else dark) ?: 0)

/** The colours of a small picture of the app. */
private class Look(val background: Color, val surface: Color, val primary: Color, val ink: Color, val bar: Color) {
    companion object {
        fun of(appearance: Appearance, ofPhone: SystemColors?, isDark: Boolean): Look {
            val palette = AppPalette.of(appearance, ofPhone)
            fun color(role: ColorRole, light: Long, dark: Long) = (if (isDark) palette[role]?.dark else palette[role]?.light)?.let { Color(it) } ?: Color(if (isDark) dark else light)
            val surface = color(ColorRole.SURFACE, 0xFFFFFFFF, 0xFF161616)
            return Look(
                background = color(ColorRole.BACKGROUND, 0xFFFFFFFF, 0xFF000000),
                surface = surface,
                primary = color(ColorRole.PRIMARY, 0xFF0082C9, 0xFF00A2F5),
                ink = if (isDark) Color.White else Color.Black,
                bar = if (isDark) surface else color(ColorRole.BOTTOM_BAR, 0xFF006AA3, 0xFF161616)
            )
        }
    }
}

/** The first screen in a few strokes: its title, documents, list and bar. */
private fun DrawScope.screen(look: Look) {
    val unit = size.width / 20
    fun box(color: Color, x: Float, y: Float, width: Float, height: Float, corner: Float = 0.6f) =
        drawRoundRect(color, Offset(x * unit, y * unit), Size(width * unit, height * unit), CornerRadius(corner * unit))
    drawRect(look.background)
    box(look.surface, 0f, 0f, 20f, 4.4f, corner = 0f)
    box(look.ink.copy(alpha = 0.7f), 2f, 1.8f, 8f, 1.2f)
    box(look.primary, 16f, 1.4f, 2f, 2f, corner = 1f)
    for ((index, color) in listOf(look.primary, look.primary.copy(alpha = 0.5f)).withIndex()) {
        box(color, 2f + index * 8.5f, 6.4f, 7.5f, 8.6f, corner = 1f)
        box(Color.White.copy(alpha = 0.85f), 3.2f + index * 8.5f, 7.8f, 5.1f, 7.2f, corner = 0.4f)
    }
    for (line in 0 until 3) {
        val y = 17.6f + line * 3
        box(look.primary.copy(alpha = 0.7f), 2f, y, 1.8f, 1.8f)
        box(look.ink.copy(alpha = 0.55f), 5f, y + 0.1f, 9f - line, 0.7f)
        box(look.ink.copy(alpha = 0.25f), 5f, y + 1.2f, 6f, 0.5f)
    }
    val bar = size.height - 4 * unit
    drawRect(look.bar, Offset(0f, bar), Size(size.width, 4 * unit))
    for (place in 0 until 4) drawCircle(Color.White.copy(alpha = if (place == 0) 1f else 0.5f), 0.8f * unit, Offset((2.8f + place * 4.8f) * unit, bar + 2 * unit))
}
