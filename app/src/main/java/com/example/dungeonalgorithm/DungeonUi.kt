package com.example.dungeonalgorithm

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.dungeonalgorithm.ui.theme.DungeonColors
import com.example.dungeonalgorithm.ui.theme.Dimens

/** Piezas de UI que se repiten en todas las pantallas (solo presentación). */

enum class ButtonKind { PRIMARY, SECONDARY, DANGER }

/** Botón de la app: alto mínimo de 48 dp y una sola línea. */
@Composable
fun DungeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECONDARY,
    enabled: Boolean = true
) {
    val (bg, fg) = when (kind) {
        ButtonKind.PRIMARY -> DungeonColors.Gold to DungeonColors.OnGold
        ButtonKind.SECONDARY -> DungeonColors.Button to DungeonColors.Text
        ButtonKind.DANGER -> DungeonColors.DangerDark to DungeonColors.Text
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = Dimens.TouchMin),
        shape = RoundedCornerShape(Dimens.Radius),
        contentPadding = PaddingValues(horizontal = Dimens.M),
        colors = ButtonDefaults.buttonColors(
            containerColor = bg, contentColor = fg,
            disabledContainerColor = DungeonColors.Surface, disabledContentColor = DungeonColors.TextDisabled
        )
    ) {
        Text(text, fontSize = Dimens.TextBody, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Botón con borde dorado (acción secundaria que no compite con la principal). */
@Composable
fun DungeonOutlinedButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = Dimens.TouchMin),
        shape = RoundedCornerShape(Dimens.Radius),
        border = BorderStroke(Dimens.MapBorder / 2, DungeonColors.GoldDark),
        contentPadding = PaddingValues(horizontal = Dimens.M),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = DungeonColors.Gold)
    ) {
        Text(text, fontSize = Dimens.TextBody, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Dato del encabezado: etiqueta pequeña arriba y valor grande abajo. */
@Composable
fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(DungeonColors.Surface, RoundedCornerShape(Dimens.RadiusSmall))
            .padding(horizontal = Dimens.S, vertical = Dimens.XS),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = DungeonColors.TextMuted, fontSize = Dimens.TextSmall, maxLines = 1)
        Text(
            value, color = color, fontSize = Dimens.TextLarge, fontWeight = FontWeight.Bold,
            maxLines = 1, textAlign = TextAlign.Center
        )
    }
}

/** Cuadro de color + texto (leyenda). */
@Composable
fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Dimens.Swatch).background(color, RoundedCornerShape(Dimens.SwatchRadius)))
        Spacer(Modifier.width(Dimens.XS))
        Text(label, color = DungeonColors.TextMuted, fontSize = Dimens.TextSmall, maxLines = 1)
    }
}
