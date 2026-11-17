package com.voipdfk.phone.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voipdfk.phone.R
import com.voipdfk.phone.sip.BlfState
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.ui.theme.ElectricBlue
import com.voipdfk.phone.ui.theme.NightBlue
import com.voipdfk.phone.ui.theme.StatusAvailable
import com.voipdfk.phone.ui.theme.StatusBusy
import com.voipdfk.phone.ui.theme.StatusRinging
import com.voipdfk.phone.ui.theme.StatusUnknown
import com.voipdfk.phone.ui.theme.Turquoise

/** Logo typographique provisoire, à remplacer par le logo officiel VOIPDFK (vectoriel). */
@Composable
fun VoipDfkLogo(modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(if (compact) 32.dp else 56.dp)
                .background(Brush.linearGradient(listOf(ElectricBlue, Turquoise)), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Call, null, tint = NightBlue, modifier = Modifier.size(if (compact) 18.dp else 30.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White)) { append("VOIP") }
                    withStyle(SpanStyle(color = Turquoise)) { append("DFK") }
                },
                fontSize = if (compact) 20.sp else 32.sp, fontWeight = FontWeight.Black,
            )
            if (!compact) Text(stringResource(R.string.logo_subtitle), color = ElectricBlue, fontSize = 12.sp, letterSpacing = 4.sp)
        }
    }
}

@Composable
fun registrationLabel(state: RegistrationState): String =
    if (state is RegistrationState.Error) stringResource(R.string.state_error, state.reason)
    else stringResource(registrationLabelRes(state))

/** Message de l'état (hors Compose aussi : écran d'auto) ; [RegistrationState.Error] prend la raison en argument. */
@StringRes
fun registrationLabelRes(state: RegistrationState): Int = when (state) {
    RegistrationState.Unregistered -> R.string.state_unregistered
    RegistrationState.Registering -> R.string.state_registering
    RegistrationState.Registered -> R.string.state_registered
    RegistrationState.AuthFailed -> R.string.state_auth_failed
    RegistrationState.ServerUnreachable -> R.string.state_unreachable
    RegistrationState.NotConfigured -> R.string.state_not_configured
    RegistrationState.EngineUnavailable -> R.string.state_engine_unavailable
    is RegistrationState.Error -> R.string.state_error
}

fun registrationColor(state: RegistrationState): Color = when (state) {
    RegistrationState.Registered -> StatusAvailable
    RegistrationState.Registering -> StatusRinging
    RegistrationState.Unregistered -> StatusUnknown
    else -> StatusBusy
}

fun blfColor(state: BlfState): Color = when (state) {
    BlfState.IDLE -> StatusAvailable
    BlfState.BUSY -> StatusBusy
    BlfState.RINGING -> StatusRinging
    BlfState.OFFLINE, BlfState.UNKNOWN -> StatusUnknown
}

@Composable
fun blfLabel(state: BlfState): String = stringResource(
    when (state) {
        BlfState.IDLE -> R.string.blf_idle
        BlfState.BUSY -> R.string.blf_busy
        BlfState.RINGING -> R.string.blf_ringing
        BlfState.OFFLINE -> R.string.blf_offline
        BlfState.UNKNOWN -> R.string.blf_unknown
    }
)

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).background(color, CircleShape))
}

/** Bandeau obligatoire sur tous les écrans tant que le moteur de démonstration est actif. */
@Composable
fun SimulationBanner() = Text(
    stringResource(R.string.simulation_banner),
    Modifier.fillMaxWidth().background(StatusRinging).padding(4.dp),
    color = NightBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp,
)

/** Bandeau d'état SIP affiché en haut des onglets. */
@Composable
fun StatusBanner(state: RegistrationState, extension: String?) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VoipDfkLogo(compact = true)
            Spacer(Modifier.weight(1f))
            StatusDot(registrationColor(state))
            Text(
                if (state == RegistrationState.Registered && extension != null) extension
                else registrationLabel(state),
                style = MaterialTheme.typography.labelMedium, maxLines = 2,
                modifier = Modifier.weight(2f, fill = false),
            )
        }
    }
}
