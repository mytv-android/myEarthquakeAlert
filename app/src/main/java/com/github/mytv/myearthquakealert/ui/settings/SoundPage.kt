package com.github.mytv.myearthquakealert.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mytv.myearthquakealert.R
import com.github.mytv.myearthquakealert.data.model.AlertSound
import com.github.mytv.myearthquakealert.service.AlertEffects
import com.github.mytv.myearthquakealert.service.DeliveryRequirement
import com.github.mytv.myearthquakealert.ui.components.RadioDot
import com.github.mytv.myearthquakealert.ui.settings.components.BoardRadioRow
import com.github.mytv.myearthquakealert.ui.settings.components.GroupHeading
import com.github.mytv.myearthquakealert.ui.settings.components.InfoNote
import com.github.mytv.myearthquakealert.ui.settings.components.NoteInset
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsBoard
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsGroup
import com.github.mytv.myearthquakealert.ui.settings.components.SettingsPageScaffold
import com.github.mytv.myearthquakealert.ui.settings.components.SwitchSettingsRow
import com.github.mytv.myearthquakealert.ui.settings.components.focusHighlight
import com.github.mytv.myearthquakealert.ui.theme.Spacing
import kotlinx.coroutines.delay

/**
 * 设置 › 声音与操作 (redesign VIEWS.sound): which alarm plays (with 试听), what happens in
 * Do Not Disturb, spoken alerts, and whether the back key closes an alert.
 */
@Composable
internal fun SoundPage(env: SettingsEnv, onBack: (() -> Unit)?) {
    val settings = env.settings
    val actions = env.actions
    val dndMissing = DeliveryRequirement.DND_ACCESS in env.missing
    SettingsPageScaffold(
        title = stringResource(R.string.pg_group_sound),
        subtitle = stringResource(R.string.rs_sound_desc),
        onBack = onBack,
    ) {
        item(key = "alarm") {
            Column(Modifier.fillMaxWidth().padding(start = Spacing.board, end = Spacing.board, bottom = Spacing.section)) {
                GroupHeading(stringResource(R.string.pg_alert_sound))
                SettingsBoard(Modifier.selectableGroup()) {
                    AlarmOption(
                        sound = AlertSound.PRESET,
                        title = stringResource(R.string.pg_alert_sound_preset),
                        description = stringResource(R.string.pg_alert_sound_preset_desc),
                        selected = settings.alertSound == AlertSound.PRESET,
                        onSelect = { actions.edit { updateAlertSound(AlertSound.PRESET) } },
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    AlarmOption(
                        sound = AlertSound.SYSTEM,
                        title = stringResource(R.string.pg_alert_sound_system),
                        description = stringResource(R.string.pg_alert_sound_system_desc),
                        selected = settings.alertSound == AlertSound.SYSTEM,
                        onSelect = { actions.edit { updateAlertSound(AlertSound.SYSTEM) } },
                    )
                }
            }
        }
        item(key = "strong") {
            SettingsGroup(stringResource(R.string.rs_group_strong_time)) {
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.rs_sound_dnd),
                        subtitle = stringResource(if (settings.alarmBypassDnd && dndMissing) R.string.pg_bypass_dnd_needs else R.string.rs_sound_dnd_desc),
                        checked = settings.alarmBypassDnd,
                        onCheckedChange = { on ->
                            actions.edit { updateAlarmBypassDnd(on) }
                            if (on && dndMissing) actions.fix(DeliveryRequirement.DND_ACCESS)
                        },
                    )
                }
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.pg_tts),
                        subtitle = stringResource(R.string.pg_tts_desc),
                        checked = settings.ttsEnabled,
                        onCheckedChange = { on -> actions.edit { updateTtsEnabled(on) } },
                    )
                }
            }
        }
        item(key = "dismiss") {
            SettingsGroup(stringResource(R.string.rs_group_dismiss)) {
                row {
                    SwitchSettingsRow(
                        title = stringResource(R.string.pg_back_dismiss),
                        subtitle = stringResource(if (settings.allowDismissWithBack) R.string.rs_back_on else R.string.rs_back_off),
                        checked = settings.allowDismissWithBack,
                        onCheckedChange = { on -> actions.edit { updateAllowDismissWithBack(on) } },
                    )
                }
            }
        }
        item(key = "note") { InfoNote(stringResource(R.string.rs_sound_note), NoteInset, icon = Icons.Filled.Info) }
    }
}

/** One alarm choice (redesign .rbox .popt): radio, name, explanation and a 试听 button. */
@Composable
private fun AlarmOption(sound: AlertSound, title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    BoardRadioRow(title = title, description = description, selected = selected, onSelect = onSelect, trailing = { AlertSoundPreview(sound) })
}

/**
 * 试听 (redesign .tryb): the real alarm sound and vibration for [sound], stopped by itself
 * after [PREVIEW_MS] or by a second tap. Reuses [AlertEffects], so what is heard here is
 * exactly what a STRONG alert plays.
 */
@Composable
private fun AlertSoundPreview(sound: AlertSound) {
    val context = LocalContext.current
    val effects = remember(sound) { AlertEffects(context.applicationContext) }
    DisposableEffect(effects) { onDispose { effects.release() } }
    var playing by remember(effects) { mutableStateOf(false) }
    LaunchedEffect(playing, effects) {
        if (playing) {
            delay(PREVIEW_MS)
            effects.stopAlarm()
            playing = false
        }
    }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(44.dp)
            .focusHighlight(CircleShape)
            .clip(CircleShape)
            .background(if (playing) colors.primary else colors.primary.copy(alpha = 0.1f))
            .clickable(role = Role.Button) {
                if (playing) effects.stopAlarm() else effects.startAlarm(sound)
                playing = !playing
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
            contentDescription = stringResource(R.string.pg_alert_sound_preview),
            tint = if (playing) colors.onPrimary else colors.primary,
        )
    }
}

/** How long 试听 plays before it stops on its own. */
private const val PREVIEW_MS = 2_500L
