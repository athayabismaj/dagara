package id.dagara.app.ui.produk.label

import android.app.Application
import id.dagara.app.data.printer.PrinterErrorReason
import id.dagara.app.data.printer.label.LabelJobStatus
import id.dagara.app.data.printer.label.LabelOwner
import id.dagara.app.data.printer.label.LabelPrinterProfile
import java.math.BigDecimal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LabelPrintFlowTest {
    private fun flowTest(block: suspend TestScope.(LabelTestKit) -> Unit) = runTest {
        val kit = LabelTestKit(backgroundScope)
        kit.products = listOf(LabelTestKit.item("a"), LabelTestKit.item("b"), LabelTestKit.item("c"))
        block(kit)
    }

    private suspend fun TestScope.print(
        kit: LabelTestKit,
        flow: LabelPrintFlow,
        copies: Int = 2,
        withPrice: Boolean = true,
        target: LabelTarget = LabelTarget.THERMAL,
        onFresh: (LabelFresh) -> Unit = {},
    ) {
        val fresh = (kit.source.fresh(kit.products.map { it.id }.toSet()) as LabelLoad.Success).data
        flow.print(target, LabelRequest(kit.products.mapNotNull { fresh.products[it.id] }.map { it to copies }, fresh.store, kit.now, withPrice), onFresh)
        runCurrent()
    }

    private val LabelPrintFlow.job get() = state.value.job
    private val LabelPrintFlow.changed get() = state.value.question as LabelQuestion.Changed

    @Test
    fun `double tap prints once`() = flowTest { kit ->
        val flow = kit.flow()
        val fresh = (kit.source.fresh(setOf("a")) as LabelLoad.Success).data
        val request = LabelRequest(listOf(fresh.products.getValue("a") to 3), fresh.store, kit.now, withPrice = true)
        repeat(2) { flow.print(LabelTarget.THERMAL, request) {} }
        runCurrent()
        assertEquals(List(3) { "SKU-a" }, kit.printer.printed)
        assertEquals(LabelJobStatus.FINISHED, flow.job?.status)
    }

    @Test
    fun `changed price is reported before continuing, including the labels already printed with the old price`() = flowTest { kit ->
        kit.printer.failAtLabel = 4
        val flow = kit.flow()
        print(kit, flow)
        assertEquals(3, flow.job!!.queue.sent)
        assertEquals(4, flow.state.value.resumeFrom)

        kit.printer.failAtLabel = null
        kit.changePrice("a", normal = 62_000)
        kit.changePrice("b", normal = 60_000, effective = 54_000)
        flow.resume()
        runCurrent()
        val changes = flow.changed
        assertEquals(3, changes.labels)
        val (first, second) = changes.changes.products
        assertEquals("a", first.productId)
        assertEquals(listOf("Harga: Rp 60.000 → Rp 62.000"), first.lines)
        assertEquals("2 label sudah tercetak dengan harga lama.", printedOldText(first))
        assertEquals(listOf("Harga: Rp 60.000 → Rp 54.000 (sebelum diskon Rp 60.000)"), second.lines)
        assertEquals(1, second.printedCopies)
        assertEquals(1, second.unprintedCopies)
        assertEquals("belum ada yang tercetak sebelum dijawab", 3, kit.printer.printed.size)

        flow.answer(LabelAnswer.CONFIRM)
        runCurrent()
        assertEquals(listOf("SKU-a", "SKU-a", "SKU-b", "SKU-b", "SKU-c", "SKU-c"), kit.printer.printed)
        val queue = flow.job!!.queue
        assertEquals(listOf(60_000L, 60_000L, 54_000L, 60_000L), queue.items.map { it.amount })
        assertEquals("label 2 dari 2", queue.positionOf(4)!!.let { "label ${it.copy} dari ${it.copies}" })
    }

    @Test
    fun `cancelling the question keeps the queue and prints nothing`() = flowTest { kit ->
        kit.printer.failAtLabel = 4
        val flow = kit.flow()
        print(kit, flow)
        kit.printer.failAtLabel = null
        kit.changePrice("c", normal = 1_000)
        flow.resume()
        runCurrent()
        flow.answer(LabelAnswer.CANCEL)
        runCurrent()
        assertEquals(3, kit.printer.printed.size)
        assertEquals(LabelJobStatus.STOPPED, flow.job?.status)
        assertEquals(60_000L, flow.job!!.queue.items.last().amount)
        assertFalse(flow.state.value.isPreparing)
    }

    @Test
    fun `tax, sku, and removed products are reported when continuing`() = flowTest { kit ->
        kit.printer.failAtLabel = 2
        val flow = kit.flow()
        print(kit, flow)
        kit.printer.failAtLabel = null
        kit.settings = kit.settings.copy(taxEnabled = true, taxRate = BigDecimal("11"), taxMode = "INCLUDE")
        kit.change("b") { it.copy(product = it.product.copy(sku = "SKU-BARU")) }
        kit.products = kit.products.filter { it.id != "c" }
        flow.resume()
        runCurrent()
        val changes = flow.changed.changes
        assertEquals("Pajak: tidak dipakai → Termasuk PPN 11%", changes.taxLine)
        assertEquals(1, changes.products.single { it.productId == "a" }.printedCopies)
        assertTrue("SKU: SKU-b → SKU-BARU" in changes.products.single { it.productId == "b" }.lines)
        assertTrue(changes.products.single { it.productId == "c" }.isGone)
        flow.answer(LabelAnswer.CONFIRM)
        runCurrent()
        assertEquals(listOf("SKU-a", "SKU-a", "SKU-BARU", "SKU-BARU"), kit.printer.printed)
        assertEquals(LabelJobStatus.FINISHED, flow.job?.status)
    }

    @Test
    fun `unchanged data continues without a question, also from an earlier label`() = flowTest { kit ->
        kit.printer.failAtLabel = 5
        val flow = kit.flow()
        print(kit, flow)
        kit.printer.failAtLabel = null
        flow.moveResumeFrom(3)
        flow.resume()
        runCurrent()
        assertNull(flow.state.value.question)
        assertEquals(listOf("SKU-a", "SKU-a", "SKU-b", "SKU-b", "SKU-b", "SKU-b", "SKU-c", "SKU-c"), kit.printer.printed)
    }

    @Test
    fun `priced labels never continue offline, labels without price do`() = flowTest { kit ->
        kit.printer.failAtLabel = 2
        val flow = kit.flow()
        print(kit, flow)
        kit.printer.failAtLabel = null
        kit.isOffline = true
        flow.resume()
        runCurrent()
        assertEquals("Label harga butuh internet supaya harganya terbaru. Belum ada label yang dicetak.", flow.state.value.message)
        assertEquals(1, kit.printer.printed.size)

        kit.isOffline = false
        flow.close()
        runCurrent()
        assertEquals(LabelQuestion.Discard(5), flow.state.value.question)
        flow.answer(LabelAnswer.CONFIRM)
        runCurrent()
        kit.printer.printed.clear()
        kit.printer.failAtLabel = 2
        print(kit, flow, withPrice = false)
        kit.printer.failAtLabel = null
        kit.isOffline = true
        flow.resume()
        runCurrent()
        assertEquals(6, kit.printer.printed.size)
    }

    @Test
    fun `labels older than five minutes are checked first and the screen gets the new data`() = flowTest { kit ->
        val flow = kit.flow()
        val fresh = (kit.source.fresh(setOf("a", "b", "c")) as LabelLoad.Success).data
        val request = LabelRequest(fresh.products.values.map { it to 1 }, fresh.store, kit.now, withPrice = true)
        kit.changePrice("b", normal = 65_000)
        kit.now += 5 * 60_000 + 1
        var shown: LabelFresh? = null
        flow.print(LabelTarget.THERMAL, request) { shown = it }
        runCurrent()
        assertEquals(listOf("b"), flow.changed.changes.products.map { it.productId })
        assertFalse(flow.changed.isResume)
        assertEquals(65_000L, shown!!.products.getValue("b").retail!!.effective)
        flow.answer(LabelAnswer.CONFIRM)
        runCurrent()
        assertEquals(listOf(60_000L, 65_000L, 60_000L), flow.job!!.queue.items.map { it.amount })
    }

    @Test
    fun `long sku holds the print until it is skipped, printed without barcode, or moved to pdf`() = flowTest { kit ->
        kit.change("b") { it.copy(product = it.product.copy(sku = "SKU-PANJANG-SEKALI")) }
        val flow = kit.flow()
        suspend fun ask(): LabelQuestion.Barcode {
            kit.printer.printed.clear()
            print(kit, flow, copies = 1)
            assertEquals(emptyList<String>(), kit.printer.printed)
            return flow.state.value.question as LabelQuestion.Barcode
        }
        val question = ask()
        assertEquals(listOf("b" to BarcodeProblem.TOO_LONG), question.issues.map { it.productId to it.problem })
        assertTrue(question.canSkip && question.offersPdf)
        flow.answer(LabelAnswer.SKIP)
        runCurrent()
        assertEquals(listOf("SKU-a", "SKU-c"), kit.printer.printed)
        flow.close()
        runCurrent()

        ask()
        flow.answer(LabelAnswer.WITHOUT_BARCODE)
        runCurrent()
        assertEquals(listOf(true, false, true), flow.job!!.queue.items.map { it.withBarcode })
        assertEquals(3, kit.printer.printed.size)
        flow.close()
        runCurrent()

        ask()
        flow.answer(LabelAnswer.PDF)
        runCurrent()
        assertEquals(3, flow.state.value.pdf!!.size)
        assertEquals(emptyList<String>(), kit.printer.printed)
        assertNull(flow.job)
    }

    @Test
    fun `text mode keeps the queue and prints the rest as text`() = flowTest { kit ->
        kit.printer.gate = CompletableDeferred()
        val flow = kit.flow()
        print(kit, flow)
        flow.stop()
        kit.printer.gate!!.complete(Unit)
        kit.printer.gate = null
        runCurrent()
        assertEquals(LabelJobStatus.STOPPED, flow.job?.status)
        val sent = flow.job!!.queue.sent
        flow.setAsImage(false)
        flow.resume()
        runCurrent()
        assertEquals(listOf(true, false), kit.printer.imageModes)
        assertEquals(6, kit.printer.printed.size)
        assertTrue(sent < 6)
        assertFalse("cara cetak diingat perangkat", kit.store.printsAsImage)

        flow.setAsImage(true)
        flow.restart()
        runCurrent()
        flow.restartAsText()
        runCurrent()
        assertEquals(listOf(true, false, true, false), kit.printer.imageModes)
        assertEquals(18, kit.printer.printed.size)
    }

    @Test
    fun `printer problems are told by code and keep the labels`() = flowTest { kit ->
        kit.printer.openError = PrinterErrorReason.NOT_CONFIGURED
        val flow = kit.flow()
        print(kit, flow)
        assertEquals(PrinterErrorReason.NOT_CONFIGURED, flow.job?.error)
        kit.printer.openError = null
        flow.resume()
        runCurrent()
        assertEquals(6, kit.printer.printed.size)
        flow.close()
        runCurrent()

        kit.printer.profile = LabelPrinterProfile("58mm", cutsPaper = true, isSystemOnly = true)
        print(kit, flow)
        assertEquals("Printer yang dipilih hanya bisa mencetak lewat PDF A4.", flow.state.value.message)
        assertNull(flow.job)
    }

    @Test
    fun `unfinished print comes back for its owner only and after 24 hours is gone`() = flowTest { kit ->
        kit.printer.failAtLabel = 3
        val flow = kit.flow()
        print(kit, flow)
        kit.job.onOwnerChanged(null)
        runCurrent()
        val other = kit.flow(owner = LabelOwner("usaha-2", "pemilik-1"))
        runCurrent()
        assertNull(other.job)
        val again = kit.flow()
        runCurrent()
        assertEquals(2, again.job?.queue?.sent)
        assertNotNull(again.job)
        kit.job.onOwnerChanged(null)
        kit.now += 24L * 60 * 60 * 1000 + 1
        val late = kit.flow()
        runCurrent()
        assertNull(late.job)
    }

    @Test
    fun `pdf over the limit is refused with the number`() = flowTest { kit ->
        kit.products = LabelTestKit.many(40)
        val flow = kit.flow()
        print(kit, flow, copies = 91, target = LabelTarget.PDF)
        assertEquals("PDF paling banyak 3.600 label. Kurangi jumlahnya atau cetak bertahap.", flow.state.value.message)
        print(kit, flow, copies = 90, target = LabelTarget.PDF)
        assertEquals(3_600, flow.state.value.pdf!!.sumOf { it.copies })
    }
}
