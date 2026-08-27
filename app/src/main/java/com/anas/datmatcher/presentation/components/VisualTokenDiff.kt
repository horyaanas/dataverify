package com.anas.datmatcher.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anas.datmatcher.matching.model.TokenMatchDetail
import com.anas.datmatcher.ui.theme.MatchFullGreen
import com.anas.datmatcher.ui.theme.MatchUnmatchedRed

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualTokenDiffView(
    tokens: List<TokenMatchDetail>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tokens.forEach { token ->
                TokenDiffChip(token = token)
            }
        }
    }
}

@Composable
fun TokenDiffChip(token: TokenMatchDetail) {
    val isMatched = token.isMatched
    val bg = if (isMatched) MatchFullGreen.copy(alpha = 0.12f) else MatchUnmatchedRed.copy(alpha = 0.12f)
    val strokeColor = if (isMatched) MatchFullGreen.copy(alpha = 0.3f) else MatchUnmatchedRed.copy(alpha = 0.3f)
    val contentColor = if (isMatched) MatchFullGreen else MatchUnmatchedRed

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier.border(1.dp, strokeColor, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMatched) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column {
                Text(
                    text = token.sourcePart,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
                if (!isMatched && !token.targetPart.isNullOrBlank() && token.targetPart != token.sourcePart) {
                    Text(
                        text = "المقابل: ${token.targetPart}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

