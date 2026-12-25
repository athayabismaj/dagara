package id.dagara.app.ui.kategorisatuan.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import id.dagara.app.ui.kategorisatuan.KategoriSatuanDeleteDialog
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import id.dagara.app.ui.settings.ProfileConfirmDialog
import id.dagara.app.ui.settings.ProfileErrorMessageRow
import id.dagara.app.ui.theme.DagaraColorTokens

/**
 * Judul dan isi dialog hapus. "Masih dipakai" dari `productCount > 0` (dengan jumlah) atau dari
 * `RESOURCE_IN_USE` server (tanpa jumlah, mis. satuan tercatat di riwayat transaksi).
 */
internal data class KategoriSatuanDeleteCopy(
    val title: String,
    val after: String,
    val confirmLabel: String?,
    val dismissLabel: String,
)

internal fun kategoriSatuanDeleteCopy(dialog: KategoriSatuanDeleteDialog): KategoriSatuanDeleteCopy = when (dialog) {
    is KategoriSatuanDeleteDialog.Confirm -> KategoriSatuanDeleteCopy(
        title = "Hapus ${dialog.tab.one}?",
        after = if (dialog.item.productCount == 0L) {
            " belum dipakai produk apa pun. Ini tidak bisa dibatalkan."
        } else {
            " akan dihapus. Ini tidak bisa dibatalkan."
        },
        confirmLabel = if (dialog.unverified) "Periksa lagi" else "Hapus",
        dismissLabel = "Batal",
    )
    is KategoriSatuanDeleteDialog.InUse -> KategoriSatuanDeleteCopy(
        title = "${dialog.tab.cap} masih dipakai",
        after = inUseText(dialog),
        confirmLabel = null,
        dismissLabel = "Mengerti",
    )
}

private fun inUseText(dialog: KategoriSatuanDeleteDialog.InUse): String {
    val count = dialog.productCount
    val one = dialog.tab.one
    return when {
        count != null && count > 0 -> " dipakai $count produk. Ganti $one di produk itu dulu, lalu hapus $one ini."
        dialog.tab == KategoriSatuanTab.KATEGORI ->
            " masih dipakai produk. Ganti kategori di produk itu dulu, lalu hapus kategori ini."
        else -> " masih dipakai produk atau tercatat di riwayat transaksi, jadi tidak bisa dihapus."
    }
}

/** Dialog di tengah (lebar 340, sudut 20, isi 24): Batal · Hapus merah, atau satu tombol Mengerti. */
@Composable
internal fun KategoriSatuanDeleteDialogView(
    dialog: KategoriSatuanDeleteDialog,
    colors: DagaraColorTokens,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val copy = kategoriSatuanDeleteCopy(dialog)
    val message: AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = colors.teks, fontWeight = FontWeight.SemiBold)) { append(dialog.item.name) }
        append(copy.after)
    }
    val confirm = dialog as? KategoriSatuanDeleteDialog.Confirm
    val error = confirm?.error
    ProfileConfirmDialog(
        title = copy.title,
        message = message.text,
        annotatedMessage = message,
        confirmLabel = copy.confirmLabel,
        dismissLabel = copy.dismissLabel,
        isDanger = true,
        colors = colors,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        isBusy = confirm?.busy == true,
        showConfirmSpinner = true,
        warningContent = if (error != null) {
            { ProfileErrorMessageRow(message = error, colors = colors, testTag = "kategori-satuan-delete-error") }
        } else {
            null
        },
        dialogTestTag = "kategori-satuan-delete-dialog",
        dismissTestTag = "kategori-satuan-delete-dismiss",
        confirmTestTag = "kategori-satuan-delete-confirm",
    )
}
