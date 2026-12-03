package com.example.faceflow.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.faceflow.security.FaceAuthState
import com.example.faceflow.ui.theme.BodySmall
import com.example.faceflow.ui.theme.DarkSurface
import com.example.faceflow.ui.theme.HeadlineMedium
import com.example.faceflow.ui.theme.LabelMedium
import com.example.faceflow.ui.theme.ThemeMode
import com.example.faceflow.ui.theme.TitleMedium

internal fun <T> fluidSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

val PowerGlyph: ImageVector = ImageVector.Builder(
    name = "Power",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).addPath(
    pathData = PathData {
        moveTo(12f, 3f)
        lineTo(12f, 12f)
        moveTo(6.6f, 6.5f)
        curveTo(8f, 4.9f, 9.9f, 4f, 12f, 4f)
        curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
        curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f)
        curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
        curveTo(4f, 9.9f, 4.9f, 8f, 6.6f, 6.5f)
    },
    stroke = SolidColor(Color.White),
    strokeLineWidth = 2.2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round
).build()

val EyeGlyph: ImageVector = ImageVector.Builder(
    name = "Eye",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).addPath(
    pathData = PathData {
        moveTo(2f, 12f)
        curveTo(5f, 7.5f, 8f, 6f, 12f, 6f)
        curveTo(16f, 6f, 19f, 7.5f, 22f, 12f)
        curveTo(19f, 16.5f, 16f, 18f, 12f, 18f)
        curveTo(8f, 18f, 5f, 16.5f, 2f, 12f)
        close()
        moveTo(12f, 9f)
        curveTo(13.7f, 9f, 15f, 10.3f, 15f, 12f)
        curveTo(15f, 13.7f, 13.7f, 15f, 12f, 15f)
        curveTo(10.3f, 15f, 9f, 13.7f, 9f, 12f)
        curveTo(9f, 10.3f, 10.3f, 9f, 12f, 9f)
        close()
    },
    stroke = SolidColor(Color.White),
    strokeLineWidth = 1.8f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round
).build()

val ShieldGlyph: ImageVector = ImageVector.Builder(
    name = "Shield",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).addPath(
    pathData = PathData {
        moveTo(12f, 2f)
        lineTo(20f, 5f)
        lineTo(20f, 11f)
        curveTo(20f, 16f, 16.5f, 20f, 12f, 22f)
        curveTo(7.5f, 20f, 4f, 16f, 4f, 11f)
        lineTo(4f, 5f)
        close()
    },
    stroke = SolidColor(Color.White),
    strokeLineWidth = 2f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round
).build()

val SunGlyph: ImageVector = ImageVector.Builder(
    name = "Sun",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).addPath(
    pathData = PathData {
        moveTo(12f, 5f)
        lineTo(12f, 3f)
        moveTo(12f, 21f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(3f, 12f)
        moveTo(21f, 12f)
        lineTo(19f, 12f)
        moveTo(7f, 7f)
        lineTo(5.5f, 5.5f)
        moveTo(18.5f, 18.5f)
        lineTo(17f, 17f)
        moveTo(17f, 7f)
        lineTo(18.5f, 5.5f)
        moveTo(5.5f, 18.5f)
        lineTo(7f, 17f)
        moveTo(12f, 8f)
        curveTo(14.2f, 8f, 16f, 9.8f, 16f, 12f)
        curveTo(16f, 14.2f, 14.2f, 16f, 12f, 16f)
        curveTo(9.8f, 16f, 8f, 14.2f, 8f, 12f)
        curveTo(8f, 9.8f, 9.8f, 8f, 12f, 8f)
        close()
    },
    stroke = SolidColor(Color.White),
    strokeLineWidth = 1.8f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round
).build()

val MoonGlyph: ImageVector = ImageVector.Builder(
    name = "Moon",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).addPath(
    pathData = PathData {
        moveTo(20.5f, 14.5f)
        curveTo(19.3f, 19f, 15.2f, 22f, 10.5f, 22f)
        curveTo(6.1f, 22f, 2.5f, 18.7f, 2.5f, 14.5f)
        curveTo(2.5f, 8.4f, 7.5f, 3.4f, 13.5f, 3.5f)
        curveTo(8.7f, 5.1f, 5.5f, 9.5f, 5.5f, 14.5f)
        curveTo(5.5f, 18.2f, 7.6f, 21.4f, 10.7f, 22.7f)
        curveTo(14.1f, 22.6f, 17f, 20.9f, 18.8f, 18.3f)
        curveTo(19.5f, 17.2f, 20f, 15.9f, 20.5f, 14.5f)
        close()
    },
    stroke = SolidColor(Color.White),
    strokeLineWidth = 1.8f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round
).build()

enum class FlowTab(val label: String, val icon: ImageVector) {
    CONTROL("Control", PowerGlyph),
    GESTURES("Gestures", Icons.Filled.Face),
    SECURITY("Security", ShieldGlyph)
}

@Composable
internal fun isDarkPalette(): Boolean = MaterialTheme.colorScheme.surface == DarkSurface

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    padding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    val dark = isDarkPalette()
    val container = if (dark) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    Column(
        modifier = modifier
            .shadow(
                elevation = if (dark) 0.dp else 2.dp,
                shape = shape,
                ambientColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
            )
            .clip(shape)
            .background(container)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape)
            .padding(padding),
        verticalArrangement = verticalArrangement,
        horizontalAlignment = horizontalAlignment,
        content = content
    )
}

@Composable
fun FaceFlowHeader(
    authState: FaceAuthState,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val badge = when (authState) {
        FaceAuthState.AUTHORIZED -> "Face Verified"
        FaceAuthState.UNAUTHORIZED -> "Face Locked"
        FaceAuthState.DISABLED -> "Face Check Off"
    }
    val badgeColor = when (authState) {
        FaceAuthState.AUTHORIZED -> scheme.secondary
        FaceAuthState.UNAUTHORIZED -> com.example.faceflow.ui.theme.AmberPending
        FaceAuthState.DISABLED -> scheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(scheme.background.copy(alpha = 0.85f))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
                    .border(BorderStroke(1.dp, scheme.outline), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Face,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = "FaceFlow",
                style = HeadlineMedium,
                color = scheme.onBackground
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer.copy(alpha = if (isDarkPalette()) 0.7f else 1f))
                    .border(
                        BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.25f)),
                        CircleShape
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = badge,
                        style = LabelMedium,
                        color = scheme.onSecondaryContainer
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(scheme.surface.copy(alpha = if (isDarkPalette()) 0.85f else 1f))
                        .border(BorderStroke(1.dp, scheme.outline), CircleShape)
                ) {
                    val icon = when (themeMode) {
                        ThemeMode.LIGHT -> SunGlyph
                        ThemeMode.DARK -> MoonGlyph
                        ThemeMode.SYSTEM -> Icons.Filled.Settings
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = "App menu",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Privacy Policy") },
                        leadingIcon = {
                            Icon(
                                imageVector = ShieldGlyph,
                                contentDescription = null,
                                tint = scheme.primary
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onOpenPrivacy()
                        }
                    )
                    for (mode in ThemeMode.entries) {
                        DropdownMenuItem(
                            text = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            trailingIcon = {
                                if (themeMode == mode) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = scheme.primary
                                    )
                                }
                            },
                            onClick = {
                                onThemeModeChange(mode)
                                menuOpen = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingPillNavigation(
    selected: FlowTab,
    onSelect: (FlowTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var bounds by remember {
        mutableStateOf(List(FlowTab.entries.size) { 0.dp to 0.dp })
    }
    val targetOffset = bounds[selected.ordinal].first
    val targetWidth = bounds[selected.ordinal].second
    val indicatorOffset by animateDpAsState(targetOffset, fluidSpring<Dp>(), label = "pillOffset")
    val indicatorWidth by animateDpAsState(targetWidth, fluidSpring<Dp>(), label = "pillWidth")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .shadow(
                elevation = if (isDarkPalette()) 12.dp else 8.dp,
                shape = CircleShape,
                ambientColor = scheme.onBackground.copy(alpha = if (isDarkPalette()) 0.6f else 0.12f)
            )
            .clip(CircleShape)
            .background(scheme.surface.copy(alpha = if (isDarkPalette()) 0.9f else 0.94f))
            .border(BorderStroke(1.dp, scheme.outline), CircleShape)
            .padding(6.dp)
    ) {
        if (indicatorWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = indicatorOffset)
                    .width(indicatorWidth)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer)
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            for (tab in FlowTab.entries) {
                val isSelected = tab == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { onSelect(tab) }
                        .onGloballyPositioned { coordinates ->
                            val position = coordinates.positionInParent()
                            val newBounds = bounds.toMutableList()
                            newBounds[tab.ordinal] = with(density) {
                                position.x.toDp() to coordinates.size.width.toDp()
                            }
                            bounds = newBounds
                        },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tab.label,
                        style = LabelMedium,
                        color = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun SpringSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 2.dp,
        animationSpec = fluidSpring<Dp>(),
        label = "switchThumb"
    )
    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(if (checked) scheme.secondary else scheme.surfaceVariant)
            .border(
                BorderStroke(1.dp, if (checked) scheme.secondary else scheme.outline),
                CircleShape
            )
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) scheme.onSecondary else scheme.onSurfaceVariant)
        )
    }
}

@Composable
fun ChevronIcon(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = fluidSpring<Float>(),
        label = "chevronRotation"
    )
    Icon(
        imageVector = Icons.Filled.KeyboardArrowDown,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.rotate(rotation)
    )
}

@Composable
fun TelemetryChip(text: String, icon: ImageVector, tint: Color) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceVariant)
            .border(BorderStroke(1.dp, scheme.outline), CircleShape)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(text = text, style = LabelMedium, color = scheme.onSurface)
        }
    }
}

@Composable
fun SectionHeading(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, style = TitleMedium, color = MaterialTheme.colorScheme.onBackground)
        if (trailing != null) {
            Text(text = trailing, style = BodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
