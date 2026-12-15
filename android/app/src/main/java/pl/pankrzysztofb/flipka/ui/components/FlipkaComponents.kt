package pl.pankrzysztofb.flipka.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.pankrzysztofb.flipka.ui.theme.FlipkaColors

enum class PillTone {
    SLATE,
    ACCENT,
    EMERALD,
    SKY,
    ROSE
}

@Composable
fun FlipkaPill(
    text: String,
    tone: PillTone = PillTone.SLATE,
    modifier: Modifier = Modifier
) {
    val (bg, border, fg) = when (tone) {
        PillTone.SLATE -> Triple(FlipkaColors.BgInput, FlipkaColors.Border, FlipkaColors.TextSecondary)
        PillTone.ACCENT -> Triple(FlipkaColors.AccentBg, FlipkaColors.AccentBorder, FlipkaColors.AccentSoft)
        PillTone.EMERALD -> Triple(FlipkaColors.EmeraldBg, FlipkaColors.EmeraldBorder, FlipkaColors.EmeraldSoft)
        PillTone.SKY -> Triple(FlipkaColors.SkyBg, FlipkaColors.SkyBorder, FlipkaColors.SkySoft)
        PillTone.ROSE -> Triple(FlipkaColors.RoseBg, FlipkaColors.RoseBorder, FlipkaColors.RoseSoft)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun FlipkaProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(FlipkaColors.BgInput)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(FlipkaColors.Emerald)
        )
    }
}

@Composable
fun UninstallDeckDialog(
    deckTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (clearProgress: Boolean) -> Unit
) {
    var clearProgress by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlipkaColors.BgElevated,
        title = {
            Text(
                text = "Usunąć „$deckTitle”?",
                color = FlipkaColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Talia zostanie usunięta z pamięci telefonu. Zawsze możesz ją zainstalować ponownie z katalogu online.",
                    color = FlipkaColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = clearProgress,
                        onCheckedChange = { clearProgress = it }
                    )
                    Text(
                        text = "Wyczyść też postęp nauki (SRS)",
                        color = FlipkaColors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearProgress) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlipkaColors.Rose,
                    contentColor = Color.White
                )
            ) {
                Text("Usuń")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj", color = FlipkaColors.TextSecondary)
            }
        }
    )
}

@Composable
fun ResetProgressDialog(
    deckTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlipkaColors.BgElevated,
        title = {
            Text(
                text = "Zresetować postęp?",
                color = FlipkaColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "Wszystkie zapisane odstępy powtórek (SRS) dla talii „$deckTitle” zostaną wyzerowane.",
                color = FlipkaColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FlipkaColors.Rose,
                    contentColor = Color.White
                )
            ) {
                Text("Resetuj")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj", color = FlipkaColors.TextSecondary)
            }
        }
    )
}
