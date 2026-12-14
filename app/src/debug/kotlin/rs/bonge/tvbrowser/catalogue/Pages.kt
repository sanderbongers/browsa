package rs.bonge.tvbrowser.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import rs.bonge.tvbrowser.R
import rs.bonge.tvbrowser.design.Palette
import rs.bonge.tvbrowser.design.Radius
import rs.bonge.tvbrowser.design.Size
import rs.bonge.tvbrowser.design.Space
import rs.bonge.tvbrowser.design.Type
import rs.bonge.tvbrowser.design.components.ActionPanel
import rs.bonge.tvbrowser.design.components.AddressHint
import rs.bonge.tvbrowser.design.components.AddressOverlay
import rs.bonge.tvbrowser.design.components.BarAddressFace
import rs.bonge.tvbrowser.design.components.BookmarkTile
import rs.bonge.tvbrowser.design.components.ButtonFace
import rs.bonge.tvbrowser.design.components.Checkbox
import rs.bonge.tvbrowser.design.components.ControlsBar
import rs.bonge.tvbrowser.design.components.DayHeading
import rs.bonge.tvbrowser.design.components.DialogPanel
import rs.bonge.tvbrowser.design.components.EmptyState
import rs.bonge.tvbrowser.design.components.ErrorPanel
import rs.bonge.tvbrowser.design.components.FieldFace
import rs.bonge.tvbrowser.design.components.IconButtonFace
import rs.bonge.tvbrowser.design.components.ListeningState
import rs.bonge.tvbrowser.design.components.Look
import rs.bonge.tvbrowser.design.components.Notice
import rs.bonge.tvbrowser.design.components.ProgressLine
import rs.bonge.tvbrowser.design.components.RowFace
import rs.bonge.tvbrowser.design.components.RowSize
import rs.bonge.tvbrowser.design.components.RowValue
import rs.bonge.tvbrowser.design.components.ScreenTitle
import rs.bonge.tvbrowser.design.components.TileFace
import rs.bonge.tvbrowser.design.components.Toggle
import rs.bonge.tvbrowser.design.components.TvButton
import rs.bonge.tvbrowser.design.components.TvIconButton
import rs.bonge.tvbrowser.design.components.TvRow
import rs.bonge.tvbrowser.design.components.TvTextField
import rs.bonge.tvbrowser.design.components.material

private val Red = Color(0xFFE5484D)
private val Blue = Color(0xFF3E8BFF)
private val Green = Color(0xFF30A46C)

private const val LONG_TITLE = "A very long page title that does not fit in the space it is given on the TV"

/** A component with its state named below it. */
@Composable
private fun Sample(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.S8)) {
        content()
        Text(label, style = Type.Caption, color = Palette.TextSecondary)
    }
}

@Composable
private fun Line(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.S24), verticalAlignment = Alignment.Top) { content() }
}

@Composable
private fun Stack(content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.S24)) { content() }
}

@Composable
internal fun TokensPage() {
    Stack {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S4)) {
            TypeSample("Display 34", Type.Display)
            TypeSample("Title 24", Type.Title)
            TypeSample("Headline 18", Type.Headline)
            TypeSample("Body 15, the text of rows, dialogs and fields", Type.Body)
            TypeSample("Callout 13, buttons and notices", Type.Callout)
            TypeSample("Caption 12, domains and details", Type.Caption)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S12)) {
            listOf(
                "background" to Palette.Background,
                "surface" to Palette.Surface,
                "raised" to Palette.SurfaceRaised,
                "primary" to Palette.TextPrimary,
                "secondary" to Palette.TextSecondary,
                "accent" to Palette.Accent,
                "danger" to Palette.Danger,
            ).forEach { (name, colour) ->
                Sample(name) {
                    Box(Modifier.size(80.dp, 48.dp).clip(Radius.Tile).background(colour))
                }
            }
        }
    }
}

@Composable
private fun TypeSample(
    text: String,
    style: TextStyle,
) {
    Text(text, style = style, color = Palette.TextPrimary)
}

@Composable
internal fun ButtonsPage() {
    Stack {
        Line {
            Sample("Resting") { ButtonFace("Retry", Look.Resting) }
            Sample("Focused") { ButtonFace("Retry", Look.Focused) }
            Sample("Disabled") { ButtonFace("Retry", Look.Disabled) }
            Sample("With icon") { ButtonFace("Clear history", Look.Resting, icon = R.drawable.ic_delete) }
            Sample("With icon, focused") { ButtonFace("Clear history", Look.Focused, icon = R.drawable.ic_delete) }
        }
        Line {
            Sample("Icon, resting") { IconButtonFace(R.drawable.ic_settings, "Settings", Look.Resting) }
            Sample("Icon, focused") { IconButtonFace(R.drawable.ic_settings, "Settings", Look.Focused) }
            Sample("Icon, disabled") { IconButtonFace(R.drawable.ic_arrow_forward, "Forward", Look.Disabled) }
            Sample(
                "Voice, resting",
            ) { IconButtonFace(R.drawable.ic_mic, "Voice", Look.Resting, size = Size.VoiceButton) }
            Sample(
                "Voice, focused",
            ) { IconButtonFace(R.drawable.ic_mic, "Voice", Look.Focused, size = Size.VoiceButton) }
        }
        Sample("Bare icon buttons on the material, Reload focused") {
            Row(
                Modifier.material(Radius.Panel).padding(Space.S16),
                horizontalArrangement = Arrangement.spacedBy(Size.BarButtonGap),
            ) {
                IconButtonFace(R.drawable.ic_arrow_back, "Back", Look.Resting, raised = false)
                IconButtonFace(R.drawable.ic_arrow_forward, "Forward", Look.Disabled, raised = false)
                IconButtonFace(R.drawable.ic_refresh, "Reload", Look.Focused, raised = false)
                IconButtonFace(R.drawable.ic_bookmark_filled, "Bookmarked", Look.Resting, raised = false)
                IconButtonFace(R.drawable.ic_zoom_in, "Zoom", Look.Resting, raised = false)
                IconButtonFace(R.drawable.ic_home, "Home", Look.Resting, raised = false)
                IconButtonFace(R.drawable.ic_history, "History", Look.Resting, raised = false)
                IconButtonFace(R.drawable.ic_settings, "Settings", Look.Resting, raised = false)
            }
        }
    }
}

@Composable
internal fun FieldsPage() {
    val hint = "Search or type a web address"
    Stack {
        Line {
            Sample("Search field, resting") {
                FieldFace("", hint, Look.Resting, Size.SearchField, icon = R.drawable.ic_search)
            }
            Sample("Voice") { IconButtonFace(R.drawable.ic_mic, "Voice", Look.Resting, size = Size.VoiceButton) }
        }
        Sample("Address field, focused, with the current address") {
            Row(horizontalArrangement = Arrangement.spacedBy(Size.VoiceButtonGap)) {
                FieldFace("https://www.bnr.nl/podcast/zakendoen", hint, Look.Focused, Size.AddressField)
                IconButtonFace(R.drawable.ic_mic, "Voice", Look.Resting, size = Size.VoiceButton)
            }
        }
        Sample("Address field, long text") {
            FieldFace("https://www.example.com/$LONG_TITLE", hint, Look.Resting, Size.AddressField)
        }
        Sample("Dialog field, focused") {
            FieldFace("Sander", "Your name", Look.Focused, DpSize(Size.DialogWidth - Space.S48, Size.DialogFieldHeight))
        }
    }
}

@Composable
internal fun TilesPage() {
    val icon = painterResource(R.drawable.ic_public)
    Stack {
        Row(horizontalArrangement = Arrangement.spacedBy(Size.TileGap)) {
            TileFace("Continue: Zakendoen", icon, Blue, Look.Resting)
            TileFace("NOS", icon, Red, Look.Focused, lean = { Offset(1f, 0f) })
            TileFace("YouTube", icon, Red, Look.Focused, lean = { Offset(0f, 1f) })
            TileFace(LONG_TITLE, icon, Green, Look.Resting)
        }
        Line {
            Box(Modifier.padding(horizontal = Size.Chevron + Space.S4)) {
                Sample("Lifted, moving") { TileFace("Dumpert", icon, Green, Look.Focused, lifted = true) }
            }
            Sample("Empty state") { EmptyState("Hold Select on a page to bookmark it.") }
        }
    }
}

@Composable
internal fun RowsPage() {
    val site = painterResource(R.drawable.sample_site)
    Line {
        Column(Modifier.width(420.dp)) {
            ScreenTitle("History")
            DayHeading("Today")
            RowFace("Zakendoen | BNR Nieuwsradio", Look.Resting, icon = site, tintIcon = false, detail = "bnr.nl")
            RowFace("NOS Nieuws", Look.Focused, icon = site, tintIcon = false, detail = "nos.nl")
            RowFace(LONG_TITLE, Look.Resting, icon = site, tintIcon = false, detail = "example.com")
            DayHeading("Yesterday")
            RowFace("Disabled row", Look.Disabled, icon = site, tintIcon = false, detail = "example.com")
        }
        Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(Space.S16)) {
            Column {
                RowFace("bnr", Look.Resting, rowSize = RowSize.Suggestion, icon = painterResource(R.drawable.ic_search))
                RowFace(
                    "BNR Nieuwsradio",
                    Look.Focused,
                    rowSize = RowSize.Suggestion,
                    icon = site,
                    tintIcon = false,
                    detail = "bnr.nl",
                )
            }
            ActionPanel {
                RowFace(
                    "Open",
                    Look.Focused,
                    rowSize = RowSize.Action,
                    icon = painterResource(R.drawable.ic_open_in_new),
                )
                RowFace("Rename", Look.Resting, rowSize = RowSize.Action, icon = painterResource(R.drawable.ic_edit))
                RowFace(
                    "Move",
                    Look.Resting,
                    rowSize = RowSize.Action,
                    icon = painterResource(R.drawable.ic_swap_horiz),
                )
                RowFace("Remove", Look.Resting, rowSize = RowSize.Action, icon = painterResource(R.drawable.ic_delete))
            }
        }
    }
}

@Composable
internal fun SettingsPage() {
    Line {
        Column(Modifier.width(420.dp)) {
            RowFace("Search engine", Look.Focused, trailing = { RowValue("Google", it) })
            RowFace("Search suggestions", Look.Resting, trailing = { Toggle(on = true) })
            RowFace("Block ads and trackers", Look.Focused, trailing = { Toggle(on = false) })
            RowFace("Hide cookie banners", Look.Focused, trailing = { Toggle(on = true) })
            RowFace("Default browser", Look.Resting, trailing = { RowValue("Not set", it) })
            RowFace("Clear browsing data", Look.Resting, detail = "History, cookies and site data, cache")
            RowFace("About", Look.Resting, trailing = { RowValue("0.1.0", it) })
        }
        Column(Modifier.width(420.dp)) {
            CheckRow("History", checked = true, Look.Resting)
            CheckRow("Cookies and site data", checked = true, Look.Focused)
            CheckRow("Cache", checked = false, Look.Resting)
            CheckRow("Cache", checked = false, Look.Focused)
            RowFace("Toggle off, resting", Look.Resting, trailing = { Toggle(on = false) })
        }
    }
}

@Composable
private fun CheckRow(
    title: String,
    checked: Boolean,
    look: Look,
) {
    RowFace(title, look, leading = { Checkbox(checked, it) })
}

@Composable
internal fun BrowsingPage() {
    val site = painterResource(R.drawable.sample_site)
    Stack {
        ControlsBar({ BarAddressFace(site, LONG_TITLE, "example.com", Look.Focused) }) {
            IconButtonFace(R.drawable.ic_arrow_back, "Back", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_arrow_forward, "Forward", Look.Disabled, raised = false)
            IconButtonFace(R.drawable.ic_close, "Stop", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_bookmark, "Bookmark", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_zoom_in, "Zoom", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_home, "Home", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_history, "History", Look.Resting, raised = false)
            IconButtonFace(R.drawable.ic_settings, "Settings", Look.Resting, raised = false)
        }
        Sample("Progress at 40%") { ProgressLine(0.4f) }
        Line {
            Sample("Address hint") { AddressHint("bnr.nl", secure = true) }
            Sample("Address hint, not secure") { AddressHint("example.com", secure = false) }
            Sample("Notice") { Notice("Zoom 125%") }
            Sample("Listening") { ListeningState("weather in Amsterdam", pulse = false) }
        }
    }
}

@Composable
internal fun OverlayPage() {
    val site = painterResource(R.drawable.sample_site)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        AddressOverlay(
            field = { FieldFace("bnr", "Search or type a web address", Look.Focused, Size.AddressField) },
            voice = { IconButtonFace(R.drawable.ic_mic, "Voice", Look.Resting, size = Size.VoiceButton) },
        ) {
            RowFace("bnr", Look.Resting, rowSize = RowSize.Suggestion, icon = painterResource(R.drawable.ic_search))
            RowFace(
                "bnr nieuws",
                Look.Resting,
                rowSize = RowSize.Suggestion,
                icon = painterResource(R.drawable.ic_search),
            )
            RowFace(
                "BNR Nieuwsradio",
                Look.Focused,
                rowSize = RowSize.Suggestion,
                icon = site,
                tintIcon = false,
                detail = "bnr.nl",
            )
        }
    }
}

@Composable
internal fun DialogsPage() {
    Line {
        DialogPanel("bnr.nl says", "Your session has ended. Sign in again to keep listening.") {
            ButtonFace("OK", Look.Focused)
        }
        DialogPanel(
            "example.com asks",
            "What is your name?",
            field = {
                FieldFace("Sander", "", Look.Resting, DpSize(Size.DialogWidth - Space.S48, Size.DialogFieldHeight))
            },
        ) {
            ButtonFace("Cancel", Look.Resting)
            ButtonFace("OK", Look.Focused)
        }
    }
}

@Composable
internal fun ErrorsPage() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        ErrorPanel(R.drawable.ic_wifi_off, "No connection", "Check that the TV is connected to the internet.") {
            ButtonFace("Retry", Look.Focused)
            ButtonFace("Go back", Look.Resting)
        }
        Row(Modifier.padding(top = Space.S32), horizontalArrangement = Arrangement.spacedBy(Space.S32)) {
            listOf(
                R.drawable.ic_wifi_off to "No connection",
                R.drawable.ic_search_off to "Site not found",
                R.drawable.ic_hourglass_empty to "Took too long",
                R.drawable.ic_warning to "Not secure",
                R.drawable.ic_link_off to "Can't open link",
                R.drawable.ic_error to "Page crashed",
            ).forEach { (icon, name) ->
                Sample(name) {
                    Icon(painterResource(icon), null, Modifier.size(Size.ErrorIcon), tint = Palette.TextSecondary)
                }
            }
        }
    }
}

@Composable
internal fun DangerPage() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        ErrorPanel(
            R.drawable.ic_warning,
            "Not secure",
            "This site's certificate isn't valid, so the page was not opened.",
            danger = true,
        ) {
            ButtonFace("Retry", Look.Resting)
            ButtonFace("Go back", Look.Focused)
        }
    }
}

/** Live components, to try focus and motion with the remote. */
@Composable
internal fun LivePage() {
    val icon = painterResource(R.drawable.ic_public)
    var suggestions by remember { mutableStateOf(true) }
    var lifted by remember { mutableStateOf(false) }
    Stack {
        Line {
            TvButton("Retry", onClick = {})
            TvIconButton(R.drawable.ic_settings, "Settings", onClick = {})
            TvIconButton(R.drawable.ic_mic, "Voice", onClick = {}, size = Size.VoiceButton)
            TvTextField(
                rememberTextFieldState(),
                "Search or type a web address",
                Size.SearchField,
                icon = R.drawable.ic_search,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Size.TileGap)) {
            BookmarkTile("NOS", icon, Red, onClick = {}, onLongClick = { lifted = !lifted }, lifted = lifted)
            BookmarkTile("BNR", icon, Blue, onClick = {}, onLongClick = {})
            BookmarkTile("Dumpert", icon, Green, onClick = {}, onLongClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S48), verticalAlignment = Alignment.CenterVertically) {
            TvRow(
                "Search suggestions",
                onClick = { suggestions = !suggestions },
                modifier = Modifier.width(420.dp),
                trailing = { Toggle(suggestions) },
            )
            ListeningState("Listening")
        }
    }
}
