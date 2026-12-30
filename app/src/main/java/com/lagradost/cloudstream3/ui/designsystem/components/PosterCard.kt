package com.lagradost.cloudstream3.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.ui.designsystem.motion.glassPressScale
import com.lagradost.cloudstream3.ui.designsystem.theme.GlassShapes
import com.lagradost.cloudstream3.ui.designsystem.theme.LocalGlassTokens

/**
 * Editorial 2:3 G2-squircle poster card with Coil 3 AsyncImage, subtle rim specular edge,
 * optional match/progress indicator, and draw-phase spring press feedback.
 */
@Composable
fun PosterCard(
    title: String,
    posterUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    progressFraction: Float? = null,
    cardWidth: Dp? = 128.dp,
    imageModifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current
    val interaction = remember { MutableInteractionSource() }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .then(if (cardWidth != null) Modifier.width(cardWidth) else Modifier.fillMaxWidth())
            .glassPressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = imageModifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(GlassShapes.Poster)
                .background(tokens.backgroundElevated, GlassShapes.Poster)
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(tokens.rimHighlight.copy(alpha = 0.45f), tokens.rimLow),
                    ),
                    shape = GlassShapes.Poster,
                ),
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.movie_edit_24px),
                    contentDescription = null,
                    tint = tokens.foregroundDim,
                    modifier = Modifier
                        .size(30.dp)
                        .align(Alignment.Center),
                )
            }

            if (badgeText != null || progressFraction != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                        ),
                )
            }

            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(GlassShapes.Pill)
                        .background(tokens.accent.copy(alpha = 0.92f), GlassShapes.Pill)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.onAccent,
                        maxLines = 1,
                    )
                }
            }

            if (progressFraction != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                        .height(3.5.dp)
                        .clip(GlassShapes.Pill)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                            .height(3.5.dp)
                            .clip(GlassShapes.Pill)
                            .background(tokens.accent),
                    )
                }
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = tokens.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.foregroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Full-bleed ~58% cinematic Hero Banner with atmospheric top/bottom gradient fade,
 * embedded Provider pill / match reason chip, and primary Watch + Details glass actions.
 */
@Composable
fun HeroBanner(
    title: String,
    meta: String,
    posterUrl: String?,
    primaryActionLabel: String,
    secondaryActionLabel: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    topChipContent: (@Composable () -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    heroModifier: Modifier = Modifier,
) {
    val tokens = LocalGlassTokens.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(470.dp),
    ) {
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = heroModifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(tokens.accent.copy(alpha = 0.40f), tokens.background),
                        ),
                    ),
            )
        }

        // Top subtle vignette for status bar / glass mode pill contrast + bottom editorial fade
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.42f),
                        0.26f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.78f to tokens.scrimBottom.copy(alpha = 0.78f),
                        1.0f to tokens.scrimBottom,
                    ),
                ),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            if (topChipContent != null) {
                topChipContent()
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    color = if (tokens.isLight && posterUrl.isNullOrBlank()) tokens.foreground else Color(0xFFF8FBFF),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = (if (tokens.isLight && posterUrl.isNullOrBlank()) tokens.foregroundMuted else Color(0xDDE8EEFB)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                GlassPillButton(
                    text = primaryActionLabel,
                    onClick = onPrimaryClick,
                    primary = true,
                    height = 46.dp,
                )
                GlassPillButton(
                    text = secondaryActionLabel,
                    onClick = onSecondaryClick,
                    primary = false,
                    height = 46.dp,
                )
                Box(modifier = Modifier.weight(1f))
                if (trailingAction != null) {
                    trailingAction()
                }
            }
        }
    }
}
