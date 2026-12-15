package com.example.hifa.franco.calegari.ui.screens.economy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.HifaDanger
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EconomyScreen(
    repo: HifaRepository,
    user: UserDto,
    partner: UserDto?,
    currency: String,
    syncRevision: Long = 0L
) {
    val initialCached = remember { repo.getCachedEconomy() }
    var data by remember { mutableStateOf(initialCached?.data) }
    var isLoading by remember { mutableStateOf(initialCached == null) }
    var isFromCache by remember { mutableStateOf(initialCached != null) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var subTab by remember { mutableIntStateOf(0) } // 0: Resumen & Mov, 1: Billeteras, 2: Débitos
    var selectedWalletId by remember { mutableStateOf<Int?>(null) }

    var showNewTxDialog by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<WalletDto?>(null) }
    var showWalletDialog by remember { mutableStateOf(false) }
    var editingService by remember { mutableStateOf<RecurringServiceDto?>(null) }
    var showServiceDialog by remember { mutableStateOf(false) }
    var confirmDeleteTx by remember { mutableStateOf<TransactionDto?>(null) }
    var confirmDeleteWallet by remember { mutableStateOf<WalletDto?>(null) }
    var confirmDeleteService by remember { mutableStateOf<RecurringServiceDto?>(null) }

    val scope = rememberCoroutineScope()

    suspend fun load(forceNetwork: Boolean = false) {
        if (data == null) isLoading = true
        error = null
        when (val res = repo.getEconomy(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                data = res.data
                isFromCache = res.fromCache
            }
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    LaunchedEffect(syncRevision) {
        if (syncRevision > 0L) {
            repo.getCachedEconomy()?.data?.let { cached ->
                data = cached
                isFromCache = !repo.isOnlineNow()
                isLoading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Economía Compartida", fontWeight = FontWeight.Bold)
                        if (isFromCache && !repo.isOnlineNow()) {
                            Text(
                                "Modo sin conexión · Caché local",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { load(forceNetwork = true) } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (subTab) {
                        1 -> {
                            editingWallet = null
                            showWalletDialog = true
                        }
                        2 -> {
                            editingService = null
                            showServiceDialog = true
                        }
                        else -> showNewTxDialog = true
                    }
                }
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Agregar")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                listOf("Movimientos", "Billeteras", "Débitos").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                    ) {
                        Text(label)
                    }
                }
            }

            if (!error.isNullOrBlank()) {
                HifaErrorBanner(
                    message = error,
                    onDismiss = { error = null },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            if (!statusMsg.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(statusMsg!!, modifier = Modifier.padding(10.dp))
                }
            }

            if (isLoading && data == null) {
                HifaLoadingBox("Cargando economía...")
            } else {
                val econ = data ?: EconomyResponse()
                when (subTab) {
                    0 -> {
                        val filteredTx = selectedWalletId?.let { wid ->
                            econ.transactions.filter { it.wallet_id == wid }
                        } ?: econ.transactions

                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Global summary
                            item {
                                Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text("Analítica Global", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Ingresos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    "+${formatMoney(econ.globalAnalytics.totalIncome, currency)}",
                                                    color = HifaSuccess,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Egresos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    "-${formatMoney(econ.globalAnalytics.totalExpense, currency)}",
                                                    color = HifaDanger,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    formatMoney(econ.globalAnalytics.netBalance, currency),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Selected wallet analytics
                            val selectedWallet = selectedWalletId?.let { wid ->
                                econ.wallets.firstOrNull { it.id == wid }
                            }
                            if (selectedWallet != null) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    "Analítica: ${selectedWallet.name}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                HifaBadge(text = selectedWallet.type)
                                            }
                                            if (selectedWallet.details.isNotBlank()) {
                                                Text(
                                                    selectedWallet.details,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Ingresos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text("+${formatMoney(selectedWallet.income, currency)}", color = HifaSuccess, fontWeight = FontWeight.Bold)
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Egresos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text("-${formatMoney(selectedWallet.expense, currency)}", color = HifaDanger, fontWeight = FontWeight.Bold)
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Text(formatMoney(selectedWallet.balance, currency), fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Category summary horizontal chips
                            if (econ.globalAnalytics.byCategory.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Por categoría", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(econ.globalAnalytics.byCategory) { cat ->
                                                Card(shape = RoundedCornerShape(14.dp)) {
                                                    Column(
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                                    ) {
                                                        HifaBadge(
                                                            text = if (cat.kind == "ingreso") "Ingreso" else "Egreso",
                                                            containerColor = if (cat.kind == "ingreso") HifaSuccess.copy(alpha = 0.18f) else HifaDanger.copy(alpha = 0.18f),
                                                            contentColor = if (cat.kind == "ingreso") HifaSuccess else HifaDanger
                                                        )
                                                        Text(cat.category, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                                                        Text(
                                                            formatMoney(cat.total, currency),
                                                            color = if (cat.kind == "ingreso") HifaSuccess else HifaDanger,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text("${cat.count} mov.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Wallet filter chips
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = selectedWalletId == null,
                                            onClick = { selectedWalletId = null },
                                            label = { Text("Todas (${econ.transactions.size})") }
                                        )
                                    }
                                    items(econ.wallets, key = { it.id }) { w ->
                                        FilterChip(
                                            selected = selectedWalletId == w.id,
                                            onClick = { selectedWalletId = if (selectedWalletId == w.id) null else w.id },
                                            label = { Text(w.name) }
                                        )
                                    }
                                }
                            }

                            if (filteredTx.isEmpty()) {
                                item {
                                    Text("No hay movimientos registrados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                items(filteredTx, key = { it.id }) { tx ->
                                    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(tx.category, fontWeight = FontWeight.Bold)
                                                    Spacer(Modifier.width(6.dp))
                                                    HifaBadge(text = tx.scope)
                                                }
                                                if (tx.description.isNotBlank()) {
                                                    Text(tx.description, style = MaterialTheme.typography.bodySmall)
                                                }
                                                Text(
                                                    "${tx.date} · ${tx.wallet_name ?: "Billetera"} · ${tx.user_first_name ?: ""}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = (if (tx.kind == "ingreso") "+" else "-") + formatMoney(tx.amount, currency),
                                                color = if (tx.kind == "ingreso") HifaSuccess else HifaDanger,
                                                fontWeight = FontWeight.Bold
                                            )
                                            IconButton(onClick = { confirmDeleteTx = tx }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(econ.wallets, key = { it.id }) { w ->
                                val ownerLabel = when {
                                    w.owner_user_id == user.id -> user.first_name
                                    partner != null && w.owner_user_id == partner.id -> partner.first_name
                                    else -> "Compartida"
                                }
                                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(w.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text("$ownerLabel · ${w.type}${if (w.details.isNotBlank()) " · ${w.details}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            HifaBadge(text = w.type)
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = formatMoney(w.balance, currency),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "+${formatMoney(w.income, currency)} / -${formatMoney(w.expense, currency)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(onClick = {
                                                selectedWalletId = w.id
                                                subTab = 0
                                            }) {
                                                Text("Ver movimientos")
                                            }
                                            OutlinedButton(onClick = {
                                                editingWallet = w
                                                showWalletDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Editar")
                                            }
                                            IconButton(onClick = { confirmDeleteWallet = w }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val activeTotal = econ.recurringServices.filter { it.active == 1 }.sumOf { it.amount }
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Total mensual activo", style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                "${formatMoney(activeTotal, currency)} / mes",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = HifaDanger
                                            )
                                        }
                                        Button(onClick = {
                                            scope.launch {
                                                when (val res = repo.processRecurringServices()) {
                                                    is ApiResult.Success -> {
                                                        statusMsg = "Débitos procesados: ${res.data.applied}"
                                                        load()
                                                    }
                                                    is ApiResult.Error -> error = res.message
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Bolt, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Procesar")
                                        }
                                    }
                                }
                            }

                            items(econ.recurringServices, key = { it.id }) { svc ->
                                val isDebitedThisMonth = svc.last_processed_date == currentMonthIso()
                                val whoLabel = svc.user_first_name ?: "Ambos"
                                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(svc.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "Día ${svc.day_of_month} de cada mes · ${svc.wallet_name ?: "Billetera"}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    "A cargo de: $whoLabel · ${svc.scope}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                formatMoney(svc.amount, currency),
                                                fontWeight = FontWeight.Bold,
                                                color = HifaDanger
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = if (isDebitedThisMonth) {
                                                "✓ Descontado este mes"
                                            } else {
                                                "⏳ Pendiente para el día ${svc.day_of_month}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDebitedThisMonth) HifaSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            HifaBadge(text = if (svc.active == 1) "Activo" else "Pausado")
                                            Spacer(Modifier.weight(1f))
                                            TextButton(onClick = {
                                                scope.launch {
                                                    repo.toggleRecurringService(svc.id, svc.active == 0)
                                                    load()
                                                }
                                            }) {
                                                Text(if (svc.active == 1) "Pausar" else "Activar")
                                            }
                                            IconButton(onClick = {
                                                editingService = svc
                                                showServiceDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Editar")
                                            }
                                            IconButton(onClick = { confirmDeleteService = svc }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewTxDialog) {
        val wallets = data?.wallets.orEmpty()
        NewTransactionDialog(
            wallets = wallets,
            user = user,
            partner = partner,
            onDismiss = { showNewTxDialog = false },
            onSubmit = { req ->
                scope.launch {
                    when (val res = repo.createTransaction(req)) {
                        is ApiResult.Success -> {
                            showNewTxDialog = false
                            load()
                        }
                        is ApiResult.Error -> error = res.message
                    }
                }
            }
        )
    }

    if (showWalletDialog) {
        WalletFormDialog(
            existing = editingWallet,
            user = user,
            partner = partner,
            onDismiss = { showWalletDialog = false },
            onSubmit = { req ->
                scope.launch {
                    val res = if (editingWallet == null) {
                        repo.createWallet(req)
                    } else {
                        repo.updateWallet(editingWallet!!.id, req)
                    }
                    when (res) {
                        is ApiResult.Success -> {
                            showWalletDialog = false
                            load()
                        }
                        is ApiResult.Error -> error = res.message
                    }
                }
            }
        )
    }

    if (showServiceDialog) {
        ServiceFormDialog(
            existing = editingService,
            wallets = data?.wallets.orEmpty(),
            user = user,
            partner = partner,
            onDismiss = { showServiceDialog = false },
            onSubmit = { req ->
                scope.launch {
                    val res = if (editingService == null) {
                        repo.createRecurringService(req)
                    } else {
                        repo.updateRecurringService(editingService!!.id, req)
                    }
                    when (res) {
                        is ApiResult.Success -> {
                            showServiceDialog = false
                            load()
                        }
                        is ApiResult.Error -> error = res.message
                    }
                }
            }
        )
    }

    confirmDeleteTx?.let { tx ->
        ConfirmDeleteDialog(
            title = "Eliminar movimiento",
            message = "¿Seguro que quieres eliminar \"${tx.category}\" (${formatMoney(tx.amount, currency)})?",
            onDismiss = { confirmDeleteTx = null },
            onConfirm = {
                confirmDeleteTx = null
                scope.launch {
                    repo.deleteTransaction(tx.id)
                    load()
                }
            }
        )
    }

    confirmDeleteWallet?.let { w ->
        ConfirmDeleteDialog(
            title = "Eliminar billetera",
            message = "¿Seguro que quieres eliminar la billetera \"${w.name}\"?",
            onDismiss = { confirmDeleteWallet = null },
            onConfirm = {
                confirmDeleteWallet = null
                if (selectedWalletId == w.id) selectedWalletId = null
                scope.launch {
                    repo.deleteWallet(w.id)
                    load()
                }
            }
        )
    }

    confirmDeleteService?.let { svc ->
        ConfirmDeleteDialog(
            title = "Eliminar débito mensual",
            message = "¿Seguro que quieres eliminar el débito \"${svc.name}\"?",
            onDismiss = { confirmDeleteService = null },
            onConfirm = {
                confirmDeleteService = null
                scope.launch {
                    repo.deleteRecurringService(svc.id)
                    load()
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewTransactionDialog(
    wallets: List<WalletDto>,
    user: UserDto,
    partner: UserDto?,
    onDismiss: () -> Unit,
    onSubmit: (TransactionRequest) -> Unit
) {
    var walletId by remember { mutableIntStateOf(wallets.firstOrNull()?.id ?: 0) }
    var kind by remember { mutableStateOf("egreso") }
    var scopeVal by remember { mutableStateOf("compartido") }
    var mode by remember { mutableStateOf("transferencia") }
    var category by remember { mutableStateOf("Supermercado") }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayIsoDate()) }
    var userId by remember { mutableIntStateOf(user.id) }

    val modes = listOf(
        "transferencia" to "Transferencia",
        "efectivo" to "Efectivo",
        "tarjeta_credito" to "T. Crédito",
        "tarjeta_debito" to "T. Débito",
        "debito_automatico" to "Débito Auto",
        "qr" to "QR"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar Movimiento") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == "egreso", onClick = { kind = "egreso" }, label = { Text("Egreso") })
                    FilterChip(selected = kind == "ingreso", onClick = { kind = "ingreso" }, label = { Text("Ingreso") })
                }
                Text("Billetera", style = MaterialTheme.typography.labelMedium)
                wallets.forEach { w ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { walletId = w.id }
                    ) {
                        RadioButton(selected = walletId == w.id, onClick = { walletId = w.id })
                        Text(w.name)
                    }
                }
                Text("Modo de operación", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    modes.forEach { (k, lbl) ->
                        FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Categoría *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField(label = "Fecha", value = date, onValueChange = { date = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = scopeVal == "compartido", onClick = { scopeVal = "compartido" }, label = { Text("Compartido") })
                    FilterChip(selected = scopeVal == "particular", onClick = { scopeVal = "particular" }, label = { Text("Particular") })
                }
                if (partner != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = userId == user.id, onClick = { userId = user.id }, label = { Text(user.first_name) })
                        FilterChip(selected = userId == partner.id, onClick = { userId = partner.id }, label = { Text(partner.first_name) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    if (walletId > 0 && amt > 0 && category.isNotBlank()) {
                        onSubmit(
                            TransactionRequest(
                                wallet_id = walletId,
                                user_id = userId,
                                kind = kind,
                                scope = scopeVal,
                                mode = mode,
                                category = category,
                                amount = amt,
                                description = description,
                                date = date
                            )
                        )
                    }
                },
                enabled = walletId > 0 && (amountText.replace(",", ".").toDoubleOrNull() ?: 0.0) > 0 && category.isNotBlank()
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletFormDialog(
    existing: WalletDto?,
    user: UserDto,
    partner: UserDto?,
    onDismiss: () -> Unit,
    onSubmit: (WalletRequest) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: "billetera_virtual") }
    var ownerId by remember { mutableStateOf(existing?.owner_user_id) }
    var details by remember { mutableStateOf(existing?.details ?: "") }
    var initialText by remember { mutableStateOf(existing?.initial_balance?.toString() ?: "0") }

    val walletTypes = listOf(
        "billetera_virtual" to "Billetera Virtual",
        "tarjeta_credito" to "T. Crédito",
        "tarjeta_debito" to "T. Débito",
        "efectivo" to "Efectivo",
        "transferencia" to "Cuenta Bancaria"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Billetera" else "Editar Billetera") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    walletTypes.forEach { (k, lbl) ->
                        FilterChip(selected = type == k, onClick = { type = k }, label = { Text(lbl) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = ownerId == null, onClick = { ownerId = null }, label = { Text("Ambos") })
                    FilterChip(selected = ownerId == user.id, onClick = { ownerId = user.id }, label = { Text(user.first_name) })
                    if (partner != null) {
                        FilterChip(selected = ownerId == partner.id, onClick = { ownerId = partner.id }, label = { Text(partner.first_name) })
                    }
                }
                OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Alias / Banco / Detalles") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = initialText,
                    onValueChange = { initialText = it },
                    label = { Text("Saldo inicial") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        WalletRequest(
                            name = name,
                            type = type,
                            owner_user_id = ownerId,
                            details = details,
                            initial_balance = initialText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ServiceFormDialog(
    existing: RecurringServiceDto?,
    wallets: List<WalletDto>,
    user: UserDto,
    partner: UserDto?,
    onDismiss: () -> Unit,
    onSubmit: (RecurringServiceRequest) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var walletId by remember { mutableIntStateOf(existing?.wallet_id ?: (wallets.firstOrNull()?.id ?: 0)) }
    var userId by remember { mutableIntStateOf(existing?.user_id?.takeIf { it > 0 } ?: user.id) }
    var scopeVal by remember { mutableStateOf(existing?.scope?.ifBlank { "compartido" } ?: "compartido") }
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var dayText by remember { mutableStateOf((existing?.day_of_month ?: 1).toString()) }
    var category by remember { mutableStateOf(existing?.category ?: "Servicios y Suscripciones") }
    var description by remember { mutableStateOf(existing?.description ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nuevo Débito Mensual" else "Editar Débito Mensual") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Servicio (ej. Disney+, Internet) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Monto mensual *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Día del mes (1-31) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Categoría") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Alcance", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = scopeVal == "compartido", onClick = { scopeVal = "compartido" }, label = { Text("Compartido") })
                    FilterChip(selected = scopeVal == "particular", onClick = { scopeVal = "particular" }, label = { Text("Particular") })
                }
                if (partner != null) {
                    Text("Titular / Responsable", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = userId == user.id, onClick = { userId = user.id }, label = { Text(user.first_name) })
                        FilterChip(selected = userId == partner.id, onClick = { userId = partner.id }, label = { Text(partner.first_name) })
                    }
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Notas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Billetera", style = MaterialTheme.typography.labelMedium)
                wallets.forEach { w ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { walletId = w.id }
                    ) {
                        RadioButton(selected = walletId == w.id, onClick = { walletId = w.id })
                        Text(w.name)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val day = (dayText.toIntOrNull() ?: 1).coerceIn(1, 31)
                    if (walletId > 0 && name.isNotBlank() && amt > 0) {
                        onSubmit(
                            RecurringServiceRequest(
                                wallet_id = walletId,
                                user_id = userId,
                                name = name,
                                amount = amt,
                                day_of_month = day,
                                category = category,
                                scope = scopeVal,
                                mode = existing?.mode?.ifBlank { "debito_automatico" } ?: "debito_automatico",
                                description = description,
                                active = existing?.active != 0
                            )
                        )
                    }
                },
                enabled = walletId > 0 && name.isNotBlank() && (amountText.replace(",", ".").toDoubleOrNull() ?: 0.0) > 0
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
