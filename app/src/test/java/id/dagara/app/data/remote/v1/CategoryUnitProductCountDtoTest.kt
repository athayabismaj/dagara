package id.dagara.app.data.remote.v1

import id.dagara.app.data.remote.NetworkModule
import id.dagara.app.data.repository.v1.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** `productCount` kategori/satuan: wajib di server baru, tetapi aplikasi tidak boleh crash bila server lama. */
class CategoryUnitProductCountDtoTest {
    private val json = NetworkModule.NETWORK_JSON

    @Test
    fun kategori_membawa_product_count_sampai_model() {
        val dto = json.decodeFromString(
            CategoryDataDto.serializer(),
            """{"id":"c1","name":"Besi & Baja","isActive":true,"productCount":24,"createdAt":"","updatedAt":""}""",
        )
        assertEquals(24L, dto.productCount)
        assertEquals(24L, dto.toDomain().productCount)
    }

    @Test
    fun satuan_membawa_product_count_nol_sampai_model() {
        val dto = json.decodeFromString(
            UnitDataDto.serializer(),
            """{"id":"u1","name":"Lusin","symbol":"lusin","isActive":true,"productCount":0}""",
        )
        assertEquals(0L, dto.toDomain().productCount)
    }

    @Test
    fun server_lama_tanpa_product_count_menjadi_null() {
        val category = json.decodeFromString(CategoryDataDto.serializer(), """{"id":"c1","name":"Listrik"}""")
        val unit = json.decodeFromString(UnitDataDto.serializer(), """{"id":"u1","name":"Sak","symbol":"sak"}""")
        assertNull(category.toDomain().productCount)
        assertNull(unit.toDomain().productCount)
    }
}
