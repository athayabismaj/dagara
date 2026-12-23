package id.dagara.app.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.keuangan.components.KeuanganIcons
import id.dagara.app.ui.keuangan.keuanganTextStyle
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.keuangan.shared.SheetIconButton
import id.dagara.app.ui.piutang.parseWhatsAppFormattedText
import id.dagara.app.ui.theme.DagaraColorTokens
import id.dagara.app.ui.theme.LocalDagaraColors
import java.net.URLEncoder

const val NON_INDONESIAN_PHONE_ERROR = "Nomor harus nomor Indonesia (+62)."
private const val MIN_INDONESIAN_LOCAL_DIGITS = 9

sealed interface IndonesianPhoneValidation {
    data object Empty : IndonesianPhoneValidation
    data class Valid(val localDigits: String) : IndonesianPhoneValidation {
        val e164Digits: String get() = "62$localDigits"
        val displayFormatted: String get() = "+62 $localDigits"
    }
    data class TooShort(val localDigits: String) : IndonesianPhoneValidation
    data object ForeignCountryCode : IndonesianPhoneValidation
}

/**
 * Normalisasi & validasi nomor Indonesia (+62).
 * - Nomor berkode negara selain 62 (mis. `+65...`, `+1...`, `0065...`) TIDAK diubah jadi +62;
 *   dikembalikan sebagai [IndonesianPhoneValidation.ForeignCountryCode].
 * - `08...`, `8...`, `62...`, `+62...` dinormalisasi ke angka setelah `62`.
 * - Valid bila minimal 9 angka setelah `62`.
 */
fun parseIndonesianPhone(rawInput: String): IndonesianPhoneValidation {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return IndonesianPhoneValidation.Empty

    // Tolak kode negara selain Indonesia secara eksplisit (Koreksi 7).
    val compact = trimmed.replace(Regex("[\\s\\-().]"), "")
    if (compact.startsWith("+") && !compact.startsWith("+62")) {
        return IndonesianPhoneValidation.ForeignCountryCode
    }
    if (compact.startsWith("00") && !compact.startsWith("0062")) {
        return IndonesianPhoneValidation.ForeignCountryCode
    }

    val digits = compact.filter(Char::isDigit)
    if (digits.isEmpty()) return IndonesianPhoneValidation.Empty

    val localDigits = when {
        compact.startsWith("+62") -> digits.removePrefix("62")
        compact.startsWith("0062") -> digits.removePrefix("0062")
        digits.startsWith("62") -> digits.removePrefix("62")
        digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }

    return when {
        localDigits.isEmpty() -> IndonesianPhoneValidation.Empty
        localDigits.length >= MIN_INDONESIAN_LOCAL_DIGITS -> IndonesianPhoneValidation.Valid(localDigits)
        else -> IndonesianPhoneValidation.TooShort(localDigits)
    }
}

/**
 * Nilai yang ditampilkan di dalam kotak input berawalan tetap `+62`.
 * Bila nomor berkode negara selain +62, nilai aslinya tetap dipertahankan agar tidak berubah diam-diam.
 */
fun toIndonesianPhoneInputValue(rawInput: String): String {
    return when (val parsed = parseIndonesianPhone(rawInput)) {
        is IndonesianPhoneValidation.ForeignCountryCode -> rawInput.trim()
        is IndonesianPhoneValidation.Valid -> parsed.localDigits
        is IndonesianPhoneValidation.TooShort -> parsed.localDigits
        IndonesianPhoneValidation.Empty -> ""
    }
}

/** Format pesan setelah membuka WhatsApp (aplikasi hanya membuka WhatsApp, bukan mengirim). */
fun formatWhatsAppOpenedToast(displayPhone: String): String =
    "WhatsApp dibuka untuk $displayPhone"

fun copyDocumentTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openWhatsAppWithMessage(
    context: Context,
    validation: IndonesianPhoneValidation.Valid,
    message: String,
): Boolean {
    val encoded = URLEncoder.encode(message, "UTF-8")
    val uri = Uri.parse("https://api.whatsapp.com/send?phone=${validation.e164Digits}&text=$encoded")
    val directIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
        context.startActivity(directIntent)
        true
    }.getOrElse {
        runCatching {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(Intent.createChooser(fallback, "Buka WhatsApp"))
            true
        }.getOrDefault(false)
    }
}

private fun readPhoneFromContactUri(context: Context, uri: Uri): String? {
    val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
    return runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val col = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (col >= 0) cursor.getString(col)?.trim()?.takeIf(String::isNotEmpty) else null
            } else null
        }
    }.getOrNull()
}

@Composable
internal fun DocumentWhatsAppSheet(
    title: String,
    documentNumber: String,
    documentSubtitle: String,
    headerIcon: ImageVector,
    messageText: String,
    initialPhone: String?,
    sourceHelperText: String,
    isTablet: Boolean,
    onCopied: () -> Unit = {},
    onOpened: (displayPhone: String) -> Unit = {},
    onDismiss: () -> Unit,
    colors: DagaraColorTokens = LocalDagaraColors.current,
) {
    val context = LocalContext.current
    var phoneInput by remember(initialPhone) {
        mutableStateOf(initialPhone?.let(::toIndonesianPhoneInputValue).orEmpty())
    }
    var helperText by remember(initialPhone, sourceHelperText) {
        mutableStateOf(sourceHelperText)
    }
    var phoneFocused by remember { mutableStateOf(false) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        val picked = readPhoneFromContactUri(context, uri) ?: return@rememberLauncherForActivityResult
        phoneInput = toIndonesianPhoneInputValue(picked)
        helperText = "Nomor dipilih dari kontak."
    }

    val validation = remember(phoneInput) { parseIndonesianPhone(phoneInput) }
    val validPhone = validation as? IndonesianPhoneValidation.Valid
    val isForeignCode = validation is IndonesianPhoneValidation.ForeignCountryCode

    AdaptiveSheetContainer(
        isTablet = isTablet,
        fillHeight = false,
        colors = colors,
        onDismiss = onDismiss,
        testTag = "doc-wa-sheet",
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = keuanganTextStyle(17.sp, 24.sp, FontWeight.Bold, colors.teks),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            SheetIconButton(
                icon = KeuanganIcons.Close,
                description = "Tutup",
                tint = colors.teks,
                colors = colors,
                onClick = onDismiss,
                testTag = "doc-wa-close",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Kepala dokumen
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.disentuh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = colors.teks,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = documentNumber,
                        style = keuanganTextStyle(15.sp, 22.sp, FontWeight.Bold, colors.teks),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = documentSubtitle,
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.Medium, colors.teksKedua),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Input nomor WhatsApp dengan awalan +62 tetap
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Nomor WhatsApp",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    )
                    Text(
                        text = "Pilih kontak",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.tautan),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) {
                                val intent = Intent(
                                    Intent.ACTION_PICK,
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                                )
                                runCatching { contactPickerLauncher.launch(intent) }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("doc-wa-pick-contact"),
                    )
                }

                val borderColor = when {
                    isForeignCode -> colors.merah
                    phoneFocused -> colors.tautan
                    else -> colors.garisKolom
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.disentuh)
                        .border(
                            width = if (phoneFocused || isForeignCode) 1.5.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "+62",
                        style = keuanganTextStyle(15.sp, 20.sp, FontWeight.SemiBold, colors.teksKedua),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (phoneInput.isEmpty()) {
                            Text(
                                text = "812-3456-7890",
                                style = keuanganTextStyle(15.sp, 20.sp, FontWeight.Medium, colors.teksContoh),
                            )
                        }
                        BasicTextField(
                            value = phoneInput,
                            onValueChange = { next ->
                                phoneInput = next
                            },
                            singleLine = true,
                            textStyle = keuanganTextStyle(15.sp, 20.sp, FontWeight.Medium, colors.teks),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            cursorBrush = SolidColor(colors.fokus),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { phoneFocused = it.isFocused }
                                .testTag("doc-wa-phone-input"),
                        )
                    }
                }

                if (isForeignCode) {
                    Text(
                        text = NON_INDONESIAN_PHONE_ERROR,
                        style = keuanganTextStyle(12.sp, 17.sp, FontWeight.Medium, colors.merah),
                        modifier = Modifier.testTag("doc-wa-phone-error"),
                    )
                } else {
                    Text(
                        text = helperText,
                        style = keuanganTextStyle(12.sp, 17.sp, color = colors.teksKedua),
                        modifier = Modifier.testTag("doc-wa-phone-helper"),
                    )
                }
            }

            // Pratinjau pesan + Salin
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pratinjau pesan",
                        style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teksKedua),
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(role = Role.Button) {
                                copyDocumentTextToClipboard(context, title, messageText)
                                onCopied()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("doc-wa-copy"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = KeuanganIcons.Copy,
                            contentDescription = null,
                            tint = colors.teks,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Salin",
                            style = keuanganTextStyle(13.sp, 18.sp, FontWeight.SemiBold, colors.teks),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.disentuh)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("doc-wa-preview"),
                ) {
                    Text(
                        text = parseWhatsAppFormattedText(messageText),
                        style = keuanganTextStyle(14.sp, 21.sp, FontWeight.Normal, colors.teks),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = if (isTablet) 20.dp else 28.dp),
        ) {
            PrimarySheetButton(
                label = "Kirim ke WhatsApp",
                enabled = validPhone != null && messageText.isNotBlank(),
                colors = colors,
                icon = KeuanganIcons.Chat,
                onClick = {
                    val target = validPhone ?: return@PrimarySheetButton
                    openWhatsAppWithMessage(context, target, messageText)
                    onOpened(target.displayFormatted)
                    onDismiss()
                },
                testTag = "doc-wa-send",
            )
        }
    }
}
