package id.dagara.app.ui.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** TalkBack membaca judul kelompok sebagai judul. */
internal fun ComposeContentTestRule.assertGroupTitlesAreHeadings(vararg titles: String) = titles.forEach {
    onNodeWithTag("settings-group-title-$it").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
}

/** Tinggi baris 56-60dp pada huruf biasa. */
internal fun ComposeContentTestRule.assertCompactRows(vararg tags: String) = tags.forEach { tag ->
    val bounds = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    val height = with(density) { bounds.height.toDp() }
    assertTrue("$tag setinggi $height", height >= 56.dp && height <= 60.dp)
}

/** Teks tampil utuh, paling banyak [maxLines] baris. */
internal fun ComposeContentTestRule.assertNotCut(text: String, maxLines: Int = Int.MAX_VALUE) {
    val layouts = mutableListOf<TextLayoutResult>()
    onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    val layout = layouts.single()
    // `hasVisualOverflow` tidak dipakai: sisa ruang kosong di kanan teks pendek ikut dihitung sebagai luapan.
    val lines = 0 until layout.lineCount
    val isCut = layout.didOverflowHeight ||
        lines.any { layout.isLineEllipsized(it) || layout.getLineRight(it) > layout.size.width + 1f } ||
        layout.getLineEnd(lines.last) < text.length
    assertFalse("$text terpotong", isCut)
    if (maxLines != Int.MAX_VALUE) assertEquals("$text lebih dari $maxLines baris", true, layout.lineCount <= maxLines)
}
