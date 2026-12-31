package com.madruga.smartapp.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.madruga.smartapp.data.CatalogCategory
import com.madruga.smartapp.data.CatalogProduct
import com.madruga.smartapp.data.OrderItem
import com.madruga.smartapp.data.PendingOrder
import com.madruga.smartapp.data.SmartAppApi
import com.madruga.smartapp.data.TerminalSettings
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class CartLine(
    val product: CatalogProduct,
    val quantity: Int
)

@Composable
fun SmartAppRoot() {
    val context = LocalContext.current
    val settings = remember { TerminalSettings(context) }
    var isConfigured by remember { mutableStateOf(settings.isConfigured()) }
    var showSettings by remember { mutableStateOf(!isConfigured) }

    if (!isConfigured || showSettings) {
        SettingsScreen(
            settings = settings,
            canCancel = isConfigured,
            onSaved = {
                isConfigured = settings.isConfigured()
                showSettings = false
            },
            onCancel = { showSettings = false }
        )
    } else {
        CatalogScreen(
            settings = settings,
            onOpenSettings = { showSettings = true }
        )
    }
}

@Composable
private fun SettingsScreen(
    settings: TerminalSettings,
    canCancel: Boolean,
    onSaved: () -> Unit,
    onCancel: () -> Unit
) {
    var baseUrl by remember { mutableStateOf(settings.apiBaseUrl()) }
    var token by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Configurar integração",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Informe o endereço da API Madruga e o token de acesso deste terminal.",
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Endereço da API") },
            placeholder = { Text("https://madruga.seudominio.com") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            label = { Text("Token do terminal") },
            placeholder = {
                Text(
                    if (settings.isConfigured()) {
                        "Deixe vazio para manter o token atual"
                    } else {
                        "Token Sanctum"
                    }
                )
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Text(
            text = "O token é armazenado de forma criptografada usando o Android Keystore deste dispositivo.",
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        errorMessage?.let {
            Text(
                text = it,
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.error
            )
        }

        Button(
            onClick = {
                try {
                    settings.saveApiBaseUrl(baseUrl)
                    if (token.isNotBlank()) {
                        settings.saveAccessToken(token)
                    }
                    if (settings.isConfigured()) {
                        errorMessage = null
                        onSaved()
                    } else {
                        errorMessage = "Informe um token válido para continuar."
                    }
                } catch (exception: Exception) {
                    errorMessage = exception.message ?: "Não foi possível salvar a configuração."
                }
            },
            enabled = baseUrl.isNotBlank() &&
                (token.isNotBlank() || settings.accessToken() != null),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
        ) {
            Text("Salvar configuração")
        }

        if (canCancel) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Voltar")
            }
        }
    }
}

@Composable
private fun CatalogScreen(
    settings: TerminalSettings,
    onOpenSettings: () -> Unit
) {
    val baseUrl = settings.apiBaseUrl()
    val token = settings.accessToken().orEmpty()
    val api = remember(baseUrl, token) {
        if (token.isBlank()) null else SmartAppApi(baseUrl, token)
    }
    val scope = rememberCoroutineScope()

    var categories by remember { mutableStateOf<List<CatalogCategory>>(emptyList()) }
    var products by remember { mutableStateOf<List<CatalogProduct>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var isLoadingCategories by remember { mutableStateOf(false) }
    var isLoadingProducts by remember { mutableStateOf(false) }
    var isSubmittingOrder by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var pendingOrder by remember { mutableStateOf<PendingOrder?>(null) }
    var isStartingPointPayment by remember { mutableStateOf(false) }
    var pointPaymentError by remember { mutableStateOf<String?>(null) }
    var idempotencyKey by remember { mutableStateOf(UUID.randomUUID().toString()) }
    val cart = remember { mutableStateMapOf<Long, CartLine>() }

    LaunchedEffect(api) {
        if (api == null) return@LaunchedEffect

        isLoadingCategories = true
        try {
            categories = api.getCategories()
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Não foi possível carregar as categorias."
        } finally {
            isLoadingCategories = false
        }
    }

    LaunchedEffect(api, searchQuery, selectedCategoryId) {
        if (api == null) return@LaunchedEffect

        delay(250)
        isLoadingProducts = true
        try {
            products = api.getProducts(searchQuery, selectedCategoryId)
            errorMessage = null
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Não foi possível carregar o catálogo."
        } finally {
            isLoadingProducts = false
        }
    }

    LaunchedEffect(api, pendingOrder?.publicId, pendingOrder?.providerOrderId) {
        val initialOrder = pendingOrder ?: return@LaunchedEffect
        val currentApi = api ?: return@LaunchedEffect

        if (initialOrder.providerOrderId.isNullOrBlank()) {
            return@LaunchedEffect
        }

        while (true) {
            delay(10_000)

            try {
                val refreshed = currentApi.getOrderStatus(initialOrder.publicId)
                pendingOrder = refreshed
                pointPaymentError = null

                if (refreshed.isTerminalPaymentState()) {
                    break
                }
            } catch (exception: Exception) {
                pointPaymentError = exception.message
                    ?: "Não foi possível atualizar o status. O servidor continuará recebendo o Webhook."
            }
        }
    }

    val cartItems = cart.values.toList()
    val cartQuantity = cartItems.sumOf { it.quantity }
    val cartTotal = cartItems.fold(BigDecimal.ZERO) { total, line ->
        total.add(line.product.salePrice.multiply(BigDecimal(line.quantity)))
    }

    fun changeQuantity(product: CatalogProduct, difference: Int) {
        val currentQuantity = cart[product.id]?.quantity ?: 0
        val nextQuantity = currentQuantity + difference

        if (nextQuantity <= 0) {
            cart.remove(product.id)
        } else if (product.isAvailable && nextQuantity <= product.availableQuantity) {
            cart[product.id] = CartLine(product, nextQuantity)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (cartQuantity > 0) {
                Surface(shadowElevation = 8.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("$cartQuantity item(ns)", fontWeight = FontWeight.SemiBold)
                            Text(
                                formatCurrency(cartTotal),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(onClick = { showCart = true }) {
                            Text("Revisar pedido")
                        }
                    }
                }
            }
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Madruga PDV",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Selecione os produtos",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenSettings) {
                    Text("Configurar")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Buscar produto") },
                singleLine = true
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategoryId == null,
                    onClick = { selectedCategoryId = null },
                    label = { Text("Todos") }
                )
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategoryId == category.id,
                        onClick = { selectedCategoryId = category.id },
                        label = { Text(category.name) }
                    )
                }
            }

            errorMessage?.let {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = it,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (isLoadingProducts || isLoadingCategories) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when {
                    api == null -> Text("Configure a conexão com a API para carregar o catálogo.")
                    isLoadingProducts && products.isEmpty() -> CircularProgressIndicator()
                    products.isEmpty() -> Text("Nenhum produto encontrado.")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(products, key = { it.id }) { product ->
                            val quantityInCart = cart[product.id]?.quantity ?: 0
                            ProductCard(
                                product = product,
                                quantityInCart = quantityInCart,
                                onAdd = { changeQuantity(product, 1) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCart) {
        AlertDialog(
            onDismissRequest = { if (!isSubmittingOrder) showCart = false },
            title = { Text("Seu pedido") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (cartItems.isEmpty()) {
                        Text("O carrinho está vazio.")
                    }

                    cartItems.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.product.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    formatCurrency(
                                        line.product.salePrice.multiply(BigDecimal(line.quantity))
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            TextButton(
                                enabled = !isSubmittingOrder,
                                onClick = { changeQuantity(line.product, -1) }
                            ) {
                                Text("−")
                            }
                            Text(line.quantity.toString())
                            TextButton(
                                enabled = !isSubmittingOrder &&
                                    line.quantity < line.product.availableQuantity,
                                onClick = { changeQuantity(line.product, 1) }
                            ) {
                                Text("+")
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total", fontWeight = FontWeight.Bold)
                        Text(formatCurrency(cartTotal), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = api != null && cartItems.isNotEmpty() && !isSubmittingOrder,
                    onClick = {
                        val currentApi = api ?: return@Button
                        scope.launch {
                            isSubmittingOrder = true
                            errorMessage = null
                            try {
                                val order = currentApi.createPendingOrder(
                                    items = cartItems.map { line ->
                                        OrderItem(
                                            productId = line.product.id,
                                            quantity = line.quantity
                                        )
                                    },
                                    idempotencyKey = idempotencyKey
                                )
                                pendingOrder = order
                                cart.clear()
                                idempotencyKey = UUID.randomUUID().toString()
                                showCart = false
                            } catch (exception: Exception) {
                                errorMessage = exception.message ?: "Não foi possível criar o pedido."
                            } finally {
                                isSubmittingOrder = false
                            }
                        }
                    }
                ) {
                    Text(if (isSubmittingOrder) "Enviando..." else "Criar pedido")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmittingOrder,
                    onClick = { showCart = false }
                ) {
                    Text("Continuar comprando")
                }
            }
        )
    }

    pendingOrder?.let { order ->
        AlertDialog(
            onDismissRequest = {
                if (!isStartingPointPayment) {
                    pendingOrder = null
                    pointPaymentError = null
                }
            },
            title = {
                Text(
                    when (order.status) {
                        "paid" -> "Pagamento aprovado"
                        "paid_stock_conflict" -> "Pagamento confirmado"
                        else -> "Pedido na Point Smart 2"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pedido: " + order.publicId)
                    Text(
                        "Valor: " + formatCurrency(
                            order.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO
                        )
                    )
                    Text(
                        text = paymentStatusLabel(order),
                        fontWeight = FontWeight.SemiBold,
                        color = when (order.status) {
                            "paid" -> MaterialTheme.colorScheme.primary
                            "paid_stock_conflict", "failed", "canceled", "refunded" ->
                                MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )

                    when {
                        order.status == "paid" -> {
                            Text("A venda foi registrada e o estoque foi atualizado pelo backend.")
                        }

                        order.status == "paid_stock_conflict" -> {
                            Text(
                                "Não envie outra cobrança. O pagamento foi confirmado, mas o estoque precisa de reconciliação manual no Madruga Distro.",
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        order.status in setOf("failed", "canceled", "refunded") -> {
                            Text("Este pagamento não está aguardando confirmação. Confira o histórico no Madruga antes de criar outro pedido.")
                        }

                        order.providerOrderId.isNullOrBlank() -> {
                            Text("O pedido foi reservado no servidor. Envie a cobrança para a maquininha quando ela estiver pronta.")
                            pointPaymentError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                enabled = !isStartingPointPayment,
                                onClick = {
                                    val currentApi = api ?: return@Button
                                    scope.launch {
                                        isStartingPointPayment = true
                                        pointPaymentError = null
                                        try {
                                            pendingOrder = currentApi.startPointPayment(order.publicId)
                                        } catch (exception: Exception) {
                                            pointPaymentError = exception.message
                                                ?: "Não foi possível enviar a cobrança para a maquininha."
                                        } finally {
                                            isStartingPointPayment = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isStartingPointPayment) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.padding(end = 8.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Text("Enviando para a maquininha...")
                                } else {
                                    Text("Enviar cobrança para a maquininha")
                                }
                            }
                        }

                        else -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp)
                                Text("Aguardando a atualização do pagamento...")
                            }
                            Text(
                                "O aplicativo consulta o status periodicamente. A confirmação e a baixa do estoque são feitas pelo backend."
                            )
                            pointPaymentError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    if (order.expiresAt.isNotBlank()) {
                        Text(
                            text = "Reserva até: " + order.expiresAt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isStartingPointPayment,
                    onClick = {
                        pendingOrder = null
                        pointPaymentError = null
                    }
                ) {
                    Text("Fechar")
                }
            }
        )
    }
}


private fun PendingOrder.isTerminalPaymentState(): Boolean =
    status in setOf("paid", "paid_stock_conflict", "failed", "canceled", "refunded") ||
        (status == "expired" && providerStatus in setOf("expired", "failed", "canceled"))

private fun paymentStatusLabel(order: PendingOrder): String = when {
    order.status == "paid" -> "Pagamento aprovado"
    order.status == "paid_stock_conflict" -> "Pagamento aprovado; estoque requer conferência"
    order.status == "failed" -> "Pagamento recusado ou não concluído"
    order.status == "canceled" -> "Cobrança cancelada"
    order.status == "refunded" -> "Pagamento reembolsado"
    order.providerStatus == "action_required" -> "Ação necessária na maquininha"
    order.providerStatus == "at_terminal" -> "Aguardando pagamento na maquininha"
    order.providerStatus == "created" -> "Cobrança enviada para a maquininha"
    order.providerStatus == "processed" -> "Pagamento processado; confirmando a venda"
    order.providerStatus == "expired" -> "Cobrança expirada"
    order.status == "expired" -> "Reserva local expirada; verificando o terminal"
    else -> "Aguardando envio da cobrança"
}

@Composable
private fun ProductCard(
    product: CatalogProduct,
    quantityInCart: Int,
    onAdd: () -> Unit
) {
    val available = product.isAvailable && product.availableQuantity > 0

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = product.name,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 19.sp
            )

            if (product.categoryName.isNotBlank()) {
                Text(
                    text = product.categoryName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = formatCurrency(product.salePrice),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = if (available) {
                    "Disponível: " + product.availableQuantity
                } else {
                    "Sem estoque"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (available) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                }
            )

            Button(
                onClick = onAdd,
                enabled = available && quantityInCart < product.availableQuantity,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        !available -> "Indisponível"
                        quantityInCart > 0 -> "Adicionar (" + quantityInCart + ")"
                        else -> "Adicionar"
                    }
                )
            }
        }
    }
}

private fun formatCurrency(value: BigDecimal): String =
    NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(value)
