package id.dagara.app.ui.produk.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.dagara.app.ui.components.AppConfirmDialog
import id.dagara.app.ui.components.AppConfirmationSpec
import id.dagara.app.ui.keuangan.shared.AdaptiveSheetContainer
import id.dagara.app.ui.keuangan.shared.PrimarySheetButton
import id.dagara.app.ui.produk.produkTextStyle
import id.dagara.app.ui.produk.sesuaikan.NoticeButton
import id.dagara.app.ui.theme.DagaraColorTokens

/** Pertanyaan sebelum mencetak; menutupnya berarti batal dan tidak ada label yang keluar. */
@Composable
internal fun LabelQuestionSheet(question: LabelQuestion, isTablet: Boolean, colors: DagaraColorTokens, onAnswer: (LabelAnswer) -> Unit) {
    when (question) {
        is LabelQuestion.Barcode -> BarcodeQuestion(question, isTablet, colors, onAnswer)
        is LabelQuestion.Changed -> ChangedQuestion(question, isTablet, colors, onAnswer)
        is LabelQuestion.Discard -> AppConfirmDialog(
            spec = AppConfirmationSpec(
                title = "Tutup cetakan ini?",
                target = "${formatLabelCount(question.labels)} belum tercetak",
                consequence = "Sisanya tidak bisa dilanjutkan lagi setelah ditutup.",
                confirmLabel = "Tutup cetakan",
            ),
            onDismiss = { onAnswer(LabelAnswer.CANCEL) },
            onConfirm = { onAnswer(LabelAnswer.CONFIRM) },
        )
    }
}

@Composable
private fun QuestionSheet(
    title: String,
    message: String,
    isTablet: Boolean,
    colors: DagaraColorTokens,
    testTag: String,
    onAnswer: (LabelAnswer) -> Unit,
    list: LazyListScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
) = AdaptiveSheetContainer(isTablet, fillHeight = false, colors, onDismiss = { onAnswer(LabelAnswer.CANCEL) }, testTag) {
    Column(modifier = Modifier.navigationBarsPadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false).testTag("$testTag-daftar"),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
        ) {
            item {
                Text(title, style = produkTextStyle(18.sp, 26.sp, FontWeight.Bold, colors.teks), modifier = Modifier.semantics { heading() })
                Text(message, style = produkTextStyle(14.sp, 20.sp, color = colors.teksKedua), modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            list()
        }
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            buttons()
            NoticeButton("Batal", true, colors, "$testTag-batal") { onAnswer(LabelAnswer.CANCEL) }
        }
    }
}

@Composable
private fun QuestionRow(title: String, lines: List<Pair<String, Color>>, colors: DagaraColorTokens, testTag: String) =
    Column(modifier = Modifier.fillMaxWidth().testTag(testTag)) {
        HorizontalDivider(thickness = 1.dp, color = colors.garis)
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text(title, style = produkTextStyle(15.sp, 22.sp, FontWeight.SemiBold, colors.teks))
            lines.forEach { (text, color) -> Text(text, style = produkTextStyle(13.sp, 18.sp, color = color, tabularNumbers = true)) }
        }
    }

@Composable
private fun BarcodeQuestion(question: LabelQuestion.Barcode, isTablet: Boolean, colors: DagaraColorTokens, onAnswer: (LabelAnswer) -> Unit) {
    val count = question.issues.size
    QuestionSheet(
        title = "Barcode tidak bisa dicetak",
        message = if (count == 1) "Barcode produk ini tidak akan terbaca pemindai. Belum ada label yang dicetak."
        else "Barcode $count produk tidak akan terbaca pemindai. Belum ada label yang dicetak.",
        isTablet = isTablet,
        colors = colors,
        testTag = "label-barcode",
        onAnswer = onAnswer,
        list = {
            items(question.issues) { issue ->
                QuestionRow(
                    title = issue.productName,
                    lines = listOf("SKU ${issue.sku}" to colors.teksKedua, barcodeProblemText(issue.problem) to colors.merah),
                    colors = colors,
                    testTag = "label-barcode-${issue.productId}",
                )
            }
        },
        buttons = {
            if (question.offersPdf) {
                PrimarySheetButton("Pakai PDF A4", true, colors, { onAnswer(LabelAnswer.PDF) }, testTag = "label-barcode-pdf")
            }
            if (question.canSkip) {
                NoticeButton(if (count == 1) "Lewati produk ini" else "Lewati $count produk ini", true, colors, "label-barcode-lewati") {
                    onAnswer(LabelAnswer.SKIP)
                }
            }
            NoticeButton("Cetak tanpa barcode", true, colors, "label-barcode-tanpa") { onAnswer(LabelAnswer.WITHOUT_BARCODE) }
        },
    )
}

@Composable
private fun ChangedQuestion(question: LabelQuestion.Changed, isTablet: Boolean, colors: DagaraColorTokens, onAnswer: (LabelAnswer) -> Unit) {
    val changes = question.changes
    val printed = changes.products.sumOf { it.printedCopies }
    QuestionSheet(
        title = if (question.isResume) "Data berubah sejak cetakan berhenti" else "Data produk berubah",
        message = when {
            question.labels == 0 -> "Tidak ada sisa label yang bisa dicetak."
            printed > 0 -> "Sisa ${formatLabelCount(question.labels)} memakai data terbaru. ${formatLabelCount(printed)} sudah tercetak dengan data lama dan perlu diganti."
            else -> "${formatLabelCount(question.labels)} akan dicetak dengan data terbaru."
        },
        isTablet = isTablet,
        colors = colors,
        testTag = "label-berubah",
        onAnswer = onAnswer,
        list = {
            changes.taxLine?.let {
                item { QuestionRow("Berlaku untuk semua produk", listOf(it to colors.teks), colors, "label-berubah-pajak") }
            }
            items(changes.products) { change ->
                QuestionRow(
                    title = change.productName,
                    lines = change.lines.map { it to colors.teks } + listOfNotNull(
                        (printedOldText(change) to colors.teksPeringatan).takeIf { change.printedCopies > 0 },
                        (goneText(change) to colors.merah).takeIf { change.isGone },
                    ),
                    colors = colors,
                    testTag = "label-berubah-${change.productId}",
                )
            }
        },
        buttons = {
            PrimarySheetButton(
                label = when {
                    question.labels == 0 -> "Mengerti"
                    question.isResume -> "Lanjutkan dengan data terbaru"
                    else -> "Cetak dengan data terbaru"
                },
                enabled = true,
                colors = colors,
                onClick = { onAnswer(LabelAnswer.CONFIRM) },
                testTag = "label-berubah-lanjut",
            )
        },
    )
}
