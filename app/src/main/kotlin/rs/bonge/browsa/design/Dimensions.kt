package rs.bonge.browsa.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** The 4 dp grid of SPEC 6.5. */
object Space {
    val S4 = 4.dp
    val S8 = 8.dp
    val S12 = 12.dp
    val S16 = 16.dp
    val S24 = 24.dp
    val S32 = 32.dp
    val S48 = 48.dp
}

/** Android TV's safe area at 960 by 540 dp (SPEC 5). */
val SafeArea = PaddingValues(horizontal = 48.dp, vertical = 27.dp)

/** The corner radii of SPEC 6.5. Buttons and fields are capsules: use CircleShape. */
object Radius {
    val Tile = RoundedCornerShape(12.dp)
    val Panel = RoundedCornerShape(20.dp)
    val Checkbox = RoundedCornerShape(6.dp)
}

/** The component sizes of SPEC 6.5. */
object Size {
    val SearchField = DpSize(520.dp, 48.dp)
    val VoiceButton = 48.dp
    val VoiceButtonGap = 12.dp
    val Tile = DpSize(168.dp, 112.dp)
    val TileIcon = 64.dp
    val TileGap = 16.dp
    val TileRowTop = 32.dp
    val ButtonHeight = 40.dp
    val ButtonPadding = 20.dp
    val IconButton = 40.dp
    val ListRowHeight = 56.dp
    val ListRowIcon = 32.dp
    val ControlsBarHeight = 72.dp
    val ControlsBarPadding = 16.dp
    val BarAddressHeight = 48.dp
    val BarIcon = 32.dp
    val BarTitleWidth = 360.dp
    val BarTitleLift = 1.dp
    val BarButtonGap = 8.dp
    val AddressField = DpSize(540.dp, 48.dp)
    val SuggestionRowHeight = 32.dp
    val SuggestionIcon = 20.dp
    val SuggestionDetailWidth = 200.dp
    val ActionIcon = 24.dp
    val DialogWidth = 420.dp
    val DialogFieldHeight = 48.dp
    val SettingsColumnWidth = 520.dp
    val LicenceScrollStep = 160.dp
    val HistoryColumnWidth = 640.dp
    val NoticeHeight = 40.dp
    val ProgressLine = 2.dp
    val AddressHintHeight = 32.dp
    val AddressHintPadding = 12.dp
    val Lock = 16.dp
    val ListeningCircle = 64.dp
    val ActionPanelWidth = 320.dp
    val ActionRowHeight = 48.dp
    val TextSizeMenuWidth = 160.dp
    val LiftedOutline = 2.dp
    val Chevron = 24.dp
    val DayHeadingHeight = 32.dp
    val Toggle = DpSize(44.dp, 24.dp)
    val ToggleThumb = 20.dp
    val Checkbox = 24.dp
    val ErrorPanelWidth = 520.dp
    val ErrorPanelPadding = 32.dp
    val ErrorIcon = 48.dp
    val ErrorButtonGap = 12.dp
}
