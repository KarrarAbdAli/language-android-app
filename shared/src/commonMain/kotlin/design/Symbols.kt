package com.karrarabdali.languages.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

/// The iOS app's SF Symbols by name, drawn with the nearest Material icon, so screens name their
/// icons the same way on both apps: `symbol("clock")`.
fun symbol(name: String): ImageVector = when (name) {
    "photo" -> Icons.Outlined.Image
    "photo.on.rectangle.angled" -> Icons.Outlined.Collections
    "square.grid.2x2" -> Icons.Outlined.GridView
    "headphones" -> Icons.Outlined.Headphones
    "book" -> Icons.AutoMirrored.Outlined.MenuBook
    "bubble.left.and.bubble.right" -> Icons.Outlined.Forum
    "pencil.line" -> Icons.Outlined.Edit
    "clock" -> Icons.Outlined.Schedule
    "checkmark.seal" -> Icons.Outlined.Verified
    "checkmark.seal.fill" -> Icons.Filled.Verified
    "building.columns.fill" -> Icons.Filled.AccountBalance
    "textformat.abc" -> Icons.Outlined.TextFields
    "ear.badge.waveform" -> Icons.Outlined.Hearing
    "gearshape" -> Icons.Outlined.Settings
    "arrow.triangle.2.circlepath" -> Icons.Filled.Sync
    "chevron.right" -> Icons.AutoMirrored.Filled.KeyboardArrowRight
    "chevron.left" -> Icons.AutoMirrored.Filled.ArrowBack
    "flame.fill" -> Icons.Filled.LocalFireDepartment
    "star.fill" -> Icons.Filled.Star
    "star" -> Icons.Outlined.StarOutline
    "checkmark.circle.fill" -> Icons.Filled.CheckCircle
    "arrow.right.circle.fill" -> Icons.Filled.ArrowCircleRight
    "lightbulb" -> Icons.Outlined.Lightbulb
    "lightbulb.fill" -> Icons.Filled.Lightbulb
    "speaker.wave.2.fill" -> Icons.AutoMirrored.Filled.VolumeUp
    "exclamationmark.triangle" -> Icons.Outlined.Warning
    "exclamationmark.shield" -> Icons.Outlined.GppMaybe
    "wifi.exclamationmark" -> Icons.Outlined.WifiOff
    "sparkles" -> Icons.Outlined.AutoAwesome
    "xmark" -> Icons.Filled.Close
    "checkmark" -> Icons.Filled.Check
    "play.fill" -> Icons.Filled.PlayArrow
    "pause.fill" -> Icons.Filled.Pause
    "mic.fill" -> Icons.Filled.Mic
    "eye.slash" -> Icons.Outlined.VisibilityOff
    "eye" -> Icons.Outlined.Visibility
    "gamecontroller" -> Icons.Outlined.SportsEsports
    "waveform" -> Icons.Outlined.GraphicEq
    "backward.fill" -> Icons.Filled.FastRewind
    "forward.fill" -> Icons.Filled.FastForward
    "magnifyingglass" -> Icons.Filled.Search
    "plus.magnifyingglass" -> Icons.Filled.ZoomIn
    "scope" -> Icons.Filled.CenterFocusStrong
    "arrow.down.right.and.arrow.up.left" -> Icons.Filled.CloseFullscreen
    "link" -> Icons.Filled.Link
    "checkmark.circle" -> Icons.Outlined.CheckCircle
    "xmark.circle.fill" -> Icons.Filled.Cancel
    "arrow.clockwise" -> Icons.Filled.Refresh
    "keyboard" -> Icons.Outlined.Keyboard
    "hand.tap" -> Icons.Outlined.TouchApp
    "textformat" -> Icons.Filled.Abc
    "ear" -> Icons.Outlined.Hearing
    "ear.fill" -> Icons.Filled.Hearing
    "pencil" -> Icons.Outlined.Edit
    "arrow.right" -> Icons.AutoMirrored.Filled.ArrowForward
    "arrow.counterclockwise" -> Icons.Filled.Replay
    "arrow.uturn.backward" -> Icons.AutoMirrored.Filled.Undo
    "building.columns" -> Icons.Outlined.AccountBalance
    "checklist" -> Icons.Outlined.Checklist
    "checkmark.square.fill" -> Icons.Filled.CheckBox
    "square" -> Icons.Outlined.CheckBoxOutlineBlank
    "chevron.down" -> Icons.Filled.KeyboardArrowDown
    "chevron.up" -> Icons.Filled.KeyboardArrowUp
    "chevron.up.chevron.down" -> Icons.Filled.UnfoldMore
    "circle" -> Icons.Outlined.Circle
    "largecircle.fill.circle" -> Icons.Filled.RadioButtonChecked
    "circle.dashed" -> Icons.Outlined.RadioButtonUnchecked
    "ellipsis.bubble.fill" -> Icons.Filled.Sms
    "flask" -> Icons.Outlined.Science
    "info.circle.fill" -> Icons.Filled.Info
    "questionmark.circle" -> Icons.AutoMirrored.Outlined.HelpOutline
    "person.crop.circle.fill" -> Icons.Filled.AccountCircle
    "play.circle.fill" -> Icons.Filled.PlayCircle
    "speaker.wave.3.fill" -> Icons.AutoMirrored.Filled.VolumeUp
    "tablecells" -> Icons.Outlined.TableChart
    "text.alignleft" -> Icons.AutoMirrored.Filled.Notes
    "timer" -> Icons.Outlined.Timer
    "wand.and.stars" -> Icons.Outlined.AutoFixHigh
    "stop.fill" -> Icons.Filled.Stop
    "stop.circle.fill" -> Icons.Filled.StopCircle
    "mic.circle.fill" -> Icons.Filled.Mic
    else -> Icons.Outlined.Circle
}
