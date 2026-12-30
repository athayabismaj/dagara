package id.dagara.app.ui.components.notifications

private const val TABLET_WIDTH_DP = 600
private const val TABLET_CARD_DP = 400
private const val NARROW_COLUMN_DP = 660
private const val SIDE_MARGINS_DP = 24

/** Letak kartu notif dalam dp; [left] dihitung dari tepi kiri layar, [top] dari bawah status bar. */
data class NotifPlacement(val left: Int, val top: Int, val width: Int)

/**
 * HP: selebar layar dikurangi 12 di tiap sisi, 1 di bawah status bar. Tablet: lebar 400 di tengah sisi isi, atau selebar
 * kolomnya dikurangi 24 bila kolom itu 660 atau kurang; 24 dari atas, atau 8 bila kepala halamannya pendek.
 */
fun notifPlacement(
    screenWidthDp: Int,
    contentLeftDp: Int? = null,
    contentWidthDp: Int? = null,
    isShortHeader: Boolean = false,
): NotifPlacement {
    if (screenWidthDp < TABLET_WIDTH_DP) {
        return NotifPlacement(left = SIDE_MARGINS_DP / 2, top = 1, width = screenWidthDp - SIDE_MARGINS_DP)
    }
    val columnLeft = contentLeftDp ?: 0
    val columnWidth = contentWidthDp ?: screenWidthDp
    val width = if (columnWidth <= NARROW_COLUMN_DP) columnWidth - SIDE_MARGINS_DP else TABLET_CARD_DP
    return NotifPlacement(
        left = columnLeft + (columnWidth - width) / 2,
        top = if (isShortHeader) 8 else 24,
        width = width,
    )
}
