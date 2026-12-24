package id.dagara.app.ui.produk.form

import id.dagara.app.data.model.ProductUnit
import id.dagara.app.data.repository.RepositoryResult
import id.dagara.app.ui.kategorisatuan.FakeKategoriSatuanRepository
import id.dagara.app.ui.kategorisatuan.KategoriSatuanErrorMapper
import id.dagara.app.ui.kategorisatuan.KategoriSatuanTab
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProdukFormOptionsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val repository = FakeKategoriSatuanRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `new unit is saved, listed, and handed to the field that asked for it`() = scope.runTest {
        val vm = ProdukFormOptionsViewModel(repository)
        advanceUntilIdle()
        assertEquals("Alat Tukang", vm.state.value.categories.items.first().name)
        assertEquals(5, vm.state.value.units.items.size)

        vm.openAdd(PickerKind.SECOND_UNIT)
        vm.submitAdd()
        advanceUntilIdle()
        assertNotNull("nama kosong ditolak tanpa mengirim", vm.state.value.addForm!!.nameError)
        assertEquals(0, repository.created.size)

        vm.editAddName("Palet")
        vm.editAddSymbol("plt")
        vm.submitAdd()
        vm.submitAdd()
        advanceUntilIdle()
        assertEquals(listOf<Pair<String, String?>>("Palet" to "plt"), repository.created)
        assertNull(vm.state.value.addForm)
        assertEquals(PickerKind.SECOND_UNIT to FormOption("u-new-1", "Palet", "plt"), vm.state.value.created)
        assertEquals(6, vm.state.value.units.items.size)
        vm.consumeCreated()
        assertNull(vm.state.value.created)
    }

    @Test
    fun `failed list is loaded again when the picker opens`() = scope.runTest {
        repository.categoryPageFailure = { RepositoryResult.Exception(IOException("putus")) }
        val vm = ProdukFormOptionsViewModel(repository)
        advanceUntilIdle()
        assertNotNull(vm.state.value.listOf(KategoriSatuanTab.KATEGORI).error)
        repository.categoryPageFailure = null
        vm.openPicker(PickerKind.CATEGORY)
        advanceUntilIdle()
        assertEquals(6, vm.state.value.categories.items.size)
        assertNull(vm.state.value.categories.error)
    }

    @Test
    fun `lost answer is checked in the list before sending again`() = scope.runTest {
        val vm = ProdukFormOptionsViewModel(repository)
        advanceUntilIdle()
        vm.openAdd(PickerKind.UNIT)
        vm.editAddName("Palet")
        vm.editAddSymbol("plt")
        repository.saveResult = RepositoryResult.Error("NETWORK_TIMEOUT", "x")
        repository.unitPageFailure = { RepositoryResult.Error("NETWORK_UNAVAILABLE", "x") }
        vm.submitAdd()
        advanceUntilIdle()
        assertEquals(KategoriSatuanErrorMapper.SAVE_UNKNOWN, vm.state.value.addForm!!.alert)
        vm.editAddName("Lain")
        assertEquals("isian terkunci", "Palet", vm.state.value.addForm!!.name)

        repository.unitPageFailure = null
        vm.submitAdd()
        advanceUntilIdle()
        assertEquals(KategoriSatuanErrorMapper.SAVE_NOT_FOUND_IN_LIST, vm.state.value.addForm!!.alert)
        assertEquals(1, repository.created.size)

        repository.units += ProductUnit(id = "u-9", name = "Palet", symbol = "plt", createdAt = "")
        repository.saveResult = RepositoryResult.Error("DUPLICATE_NAME", "x", httpStatus = 409)
        vm.submitAdd()
        advanceUntilIdle()
        assertNull(vm.state.value.addForm)
        assertEquals(PickerKind.UNIT to FormOption("u-9", "Palet", "plt"), vm.state.value.created)
        assertEquals(6, vm.state.value.units.items.size)
    }
}
