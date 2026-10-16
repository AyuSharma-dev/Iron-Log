package com.ironlog.app.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import com.ironlog.app.R
import com.ironlog.app.data.model.BodyPart
import com.ironlog.app.data.model.Equipment

/**
 * Icons come from two places — hand-drawn vector drawables for the gym-specific
 * shapes, and Material icons where one already fits. [IconSpec] lets callers treat
 * both the same way.
 */
sealed interface IconSpec {
    data class Res(@DrawableRes val id: Int) : IconSpec
    data class Vector(val image: ImageVector) : IconSpec
}

fun BodyPart.icon(): IconSpec = when (this) {
    BodyPart.CHEST -> IconSpec.Res(R.drawable.ic_bp_chest)
    BodyPart.SHOULDERS -> IconSpec.Res(R.drawable.ic_bp_shoulders)
    BodyPart.BACK -> IconSpec.Res(R.drawable.ic_bp_back)
    BodyPart.LEGS -> IconSpec.Res(R.drawable.ic_bp_legs)
    BodyPart.BICEPS -> IconSpec.Res(R.drawable.ic_bp_biceps)
    BodyPart.TRICEPS -> IconSpec.Res(R.drawable.ic_bp_triceps)
    BodyPart.ABS -> IconSpec.Res(R.drawable.ic_bp_abs)
    BodyPart.CARDIO -> IconSpec.Vector(Icons.Filled.DirectionsRun)
}

fun Equipment.icon(): IconSpec = when (this) {
    Equipment.BARBELL -> IconSpec.Res(R.drawable.ic_eq_barbell)
    Equipment.DUMBBELL -> IconSpec.Res(R.drawable.ic_eq_dumbbell)
    Equipment.MACHINE -> IconSpec.Res(R.drawable.ic_eq_machine)
    Equipment.CABLE -> IconSpec.Res(R.drawable.ic_eq_cable)
    Equipment.BODYWEIGHT -> IconSpec.Vector(Icons.Filled.AccessibilityNew)
    Equipment.CARDIO -> IconSpec.Vector(Icons.Filled.DirectionsRun)
}

@Composable
fun AppIcon(
    spec: IconSpec,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    when (spec) {
        is IconSpec.Res -> Icon(
            painter = painterResource(spec.id),
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )

        is IconSpec.Vector -> Icon(
            imageVector = spec.image,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = tint
        )
    }
}
