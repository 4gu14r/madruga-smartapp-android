package com.madruga.smartapp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CatalogCategory(
    val id: Long,
    val name: String
)

data class CatalogProduct(
    val id: Long,
    val name: String,
    val categoryName: String,
    val salePrice: BigDecimal,
    val availableQuantity: Int,
    val isAvailable: Boolean
)

data class OrderItem(
    val productId: Long,
    val quantity: Int
)

data class PendingOrder(
    val publicId: String,
    val status: String,
    val amount: String,
    val expiresAt: String
)

class SmartAppApi(
    baseUrl: String,
    private val accessToken: String
) {
    private val baseUrl = baseUrl.trim().trimEnd('/')

    suspend fun getCategories(): List<CatalogCategory> = withContext(Dispatchers.IO) {
        val response = request("GET", "/api/v1/catalog/categories")
        val data = response.optJSONArray("data") ?: JSONArray()

        buildList {
            for (index in 0 until data.length()) {
                val category = data.optJSONObject(index) ?: continue
                add(
                    CatalogCategory(
                        id = category.optLong("id"),
                        name = category.optString("name")
                    )
                )
            }
        }
    }

    suspend fun getProducts(
        query: String,
        categoryId: Long?
    ): List<CatalogProduct> = withContext(Dispatchers.IO) {
        val products = mutableListOf<CatalogProduct>()
        var currentPage = 1
        var lastPage = 1

        do {
            val parameters = mutableListOf(
                "per_page=100",
                "page=$currentPage"
            )

            if (query.isNotBlank()) {
                parameters += "q=${URLEncoder.encode(query.trim(), "UTF-8")}"
            }

            if (categoryId != null) {
                parameters += "category_id=$categoryId"
            }

            val response = request(
                "GET",
                "/api/v1/catalog/products?${parameters.joinToString("&")}"
            )
            val data = response.optJSONArray("data") ?: JSONArray()

            for (index in 0 until data.length()) {
                val product = data.optJSONObject(index) ?: continue
                val category = product.optJSONObject("category")
                val rawPrice = product.optString("sale_price", "0.00")

                products += CatalogProduct(
                    id = product.optLong("id"),
                    name = product.optString("name"),
                    categoryName = category?.optString("name").orEmpty(),
                    salePrice = rawPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                    availableQuantity = product.optInt("available_quantity").coerceAtLeast(0),
                    isAvailable = product.optBoolean(
                        "is_available",
                        product.optInt("available_quantity") > 0
                    )
                )
            }

            lastPage = response.optInt("last_page", currentPage).coerceAtLeast(currentPage)
            currentPage += 1
        } while (currentPage <= lastPage)

        products
    }

    suspend fun createPendingOrder(
        items: List<OrderItem>,
        idempotencyKey: String
    ): PendingOrder = withContext(Dispatchers.IO) {
        require(items.isNotEmpty()) { "O pedido precisa ter ao menos um produto." }

        val itemArray = JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject()
                        .put("product_id", item.productId)
                        .put("quantity", item.quantity)
                )
            }
        }

        val payload = JSONObject().put("items", itemArray)
        val response = request(
            method = "POST",
            path = "/api/v1/sales/orders",
            payload = payload,
            idempotencyKey = idempotencyKey
        )
        val data = response.getJSONObject("data")

        PendingOrder(
            publicId = data.optString("public_id"),
            status = data.optString("status"),
            amount = data.optString("amount"),
            expiresAt = data.optString("expires_at")
        )
    }

    private fun request(
        method: String,
        path: String,
        payload: JSONObject? = null,
        idempotencyKey: String? = null
    ): JSONObject {
        require(baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) {
            "Configure um endereço válido para a API."
        }
        require(accessToken.isNotBlank()) {
            "O token de acesso do terminal não foi configurado."
        }

        val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")

            if (idempotencyKey != null) {
                connection.setRequestProperty("Idempotency-Key", idempotencyKey)
            }

            if (payload != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { output ->
                    output.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
            }

            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (statusCode !in 200..299) {
                val serverMessage = runCatching {
                    JSONObject(responseBody).optString("message")
                }.getOrNull()

                val message = serverMessage
                    ?.takeIf { it.isNotBlank() }
                    ?: "A API retornou um erro (HTTP $statusCode)."

                throw SmartAppApiException(message, statusCode)
            }

            return if (responseBody.isBlank()) JSONObject() else JSONObject(responseBody)
        } catch (exception: SmartAppApiException) {
            throw exception
        } catch (exception: Exception) {
            throw SmartAppApiException(
                exception.message ?: "Não foi possível conectar à API Madruga."
            )
        } finally {
            connection.disconnect()
        }
    }
}

class SmartAppApiException(
    message: String,
    val statusCode: Int? = null
) : Exception(message)
