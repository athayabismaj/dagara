package id.dagara.app.ui.auth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.theme.DagaraColorTokens

@Composable
internal fun PinUserChip(
    userName: String,
    initials: String,
    colors: DagaraColorTokens,
    expanded: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val borderColor = if (isPressed || isHovered || expanded) colors.garisHover else colors.garisKolom
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
        label = "chip-chevron-rotation",
    )

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(colors.permukaan)
            .border(1.dp, borderColor, CircleShape)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 4.dp, end = 8.dp)
            .semantics { contentDescription = "$userName, ganti pengguna" }
            .testTag("pin-user-chip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(colors.avatar),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initials,
                style = loginTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.teks,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        PinChevronDownIcon(
            color = colors.teksKedua,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { rotationZ = chevronRotation },
        )
    }
}

@Composable
internal fun PinUserDropdownCard(
    userName: String,
    userRoleLabel: String,
    initials: String,
    colors: DagaraColorTokens,
    onSelectCurrentUser: () -> Unit,
    onChooseOtherAccount: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(280.dp)
            .shadow(12.dp, RoundedCornerShape(14.dp), clip = false)
            .testTag("pin-user-dropdown"),
        shape = RoundedCornerShape(14.dp),
        color = colors.permukaan,
        border = BorderStroke(1.dp, colors.garis),
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Text(
                text = "Ganti pengguna",
                style = loginTextStyle(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.teksKedua,
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.penggunaTerpilih)
                    .clickable(role = Role.Button, onClick = onSelectCurrentUser)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .semantics { selected = true }
                    .testTag("pin-dropdown-current-user"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.avatar),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = loginTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.teks,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName,
                        style = loginTextStyle(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.teks,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = userRoleLabel,
                        style = loginTextStyle(
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Normal,
                            color = colors.teksKedua,
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CheckStrokeIcon(
                    color = colors.hijau,
                    size = 18.dp,
                    strokeWidth = 2.1f,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                thickness = 1.dp,
                color = colors.garis,
            )

            val otherInteraction = remember { MutableInteractionSource() }
            val otherPressed by otherInteraction.collectIsPressedAsState()
            val otherHovered by otherInteraction.collectIsHoveredAsState()
            val otherBg = if (otherPressed || otherHovered) colors.hover else Color.Transparent

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(otherBg)
                    .hoverable(otherInteraction)
                    .clickable(
                        interactionSource = otherInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onChooseOtherAccount,
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("pin-switch-account-option"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PinSwitchAccountIcon(
                    color = colors.teksKedua,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Masuk dengan akun lain",
                    style = loginTextStyle(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.teks,
                    ),
                )
            }
        }
    }
}
