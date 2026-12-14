package com.tbterminal.app.ui.dashboard.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tbterminal.app.data.remote.dto.DeviceSessionDto
import com.tbterminal.app.ui.theme.Brand
import com.tbterminal.app.ui.theme.Ink
import com.tbterminal.app.ui.theme.Muted
import com.tbterminal.app.ui.theme.OwnerBorder
import com.tbterminal.app.ui.theme.OwnerDivider
import com.tbterminal.app.ui.theme.SurfaceWhite

private val SessionDangerColor = Color(0xFFB3123F)
private val SessionDangerBorder = Color(0xFFF5C6D3)

@Composable
internal fun OwnerUserSessionsSection(
    sessions: List<DeviceSessionDto>,
    isLoading: Boolean,
    errorMessage: String?,
    revokingFamilyId: String?,
    onRetrySessions: () -> Unit,
    onRevokeSession: (String) -> Unit,
) {
    var pendingRevoke by remember { mutableStateOf<DeviceSessionDto?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail-user-sessions-section"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sesi perangkat aktif",
                style = ownerTextStyle(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                ),
                modifier = Modifier
                    .cssLineBoxHeight(20.dp)
                    .semantics { heading() },
            )
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Brand,
                )
            }
        }

        when {
            !errorMessage.isNullOrBlank() && sessions.isEmpty() -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFAF9F7))
                        .border(1.dp, OwnerBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = errorMessage,
                        style = ownerTextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetrySessions) {
                        Text(text = "Muat ulang", color = Brand)
                    }
                }
            }
            sessions.isEmpty() && !isLoading -> {
                Text(
                    text = "Belum ada sesi perangkat aktif.",
                    style = ownerTextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = Muted),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceWhite)
                        .border(1.dp, OwnerBorder, RoundedCornerShape(14.dp)),
                ) {
                    sessions.forEachIndexed { index, session ->
                        val isRevoking = revokingFamilyId == session.familyId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val titleText = listOfNotNull(
                                    session.terminalLabel?.takeIf { it.isNotBlank() },
                                    session.terminalCode?.takeIf { it.isNotBlank() },
                                ).joinToString(" \u2022 ").ifBlank {
                                    session.clientType.uppercase()
                                }
                                Text(
                                    text = titleText,
                                    style = ownerTextStyle(
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Ink,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "ID perangkat: ${session.deviceId}",
                                    style = ownerTextStyle(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        color = Muted,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!session.current) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, SessionDangerBorder, RoundedCornerShape(10.dp))
                                        .clickable(
                                            enabled = revokingFamilyId == null,
                                            role = Role.Button,
                                            onClick = { pendingRevoke = session },
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("revoke-member-session-${session.familyId}"),
                                ) {
                                    Text(
                                        text = if (isRevoking) "Mencabut..." else "Cabut",
                                        style = ownerTextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SessionDangerColor,
                                        ),
                                    )
                                }
                            }
                        }
                        if (index < sessions.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(OwnerDivider),
                            )
                        }
                    }
                }
            }
        }
    }

    pendingRevoke?.let { target ->
        AlertDialog(
            onDismissRequest = { if (revokingFamilyId == null) pendingRevoke = null },
            title = { Text(text = "Cabut sesi perangkat?") },
            text = {
                Text(
                    text = "Perangkat ${target.terminalLabel ?: target.deviceId} akan keluar secara paksa dan perlu login ulang.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.familyId
                        pendingRevoke = null
                        onRevokeSession(id)
                    },
                ) {
                    Text(text = "Cabut sesi", color = SessionDangerColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRevoke = null }) {
                    Text(text = "Batal")
                }
            },
        )
    }
}
