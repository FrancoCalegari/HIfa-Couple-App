package com.example.hifa.franco.calegari.ui.screens.agenda

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.core.notifications.CalendarReminderScheduler
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.*
import com.example.hifa.franco.calegari.ui.theme.HifaSuccess
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaScreen(
    repo: HifaRepository,
    user: UserDto,
    partner: UserDto?,
    currency: String,
    debugMode: Boolean = false,
    syncRevision: Long = 0L,
    economyProductsRevision: Long = 0L
) {
    var subTab by remember { mutableIntStateOf(0) } // 0: Tareas, 1: Listas & Productos, 2: Calendario
    var listsSubTab by remember { mutableIntStateOf(0) } // 0: Mis Listas, 1: Productos, 2: Economía Global
    val initialTasks = remember { repo.getCachedTasks()?.data?.tasks.orEmpty() }
    val initialLists = remember { repo.getCachedLists()?.data?.lists.orEmpty() }
    val initialProducts = remember { repo.getCachedProducts()?.data?.products.orEmpty() }
    val initialEvents = remember { repo.getCachedCalendar()?.data?.events.orEmpty() }
    val hasAnyCache = remember {
        initialTasks.isNotEmpty() || initialLists.isNotEmpty() ||
            initialProducts.isNotEmpty() || initialEvents.isNotEmpty()
    }

    var tasks by remember { mutableStateOf(initialTasks) }
    var lists by remember { mutableStateOf(initialLists) }
    var products by remember { mutableStateOf(initialProducts) }
    var productsVersion by remember { mutableIntStateOf(0) }
    var events by remember { mutableStateOf(initialEvents) }
    var isLoading by remember { mutableStateOf(!hasAnyCache) }
    var tasksError by remember { mutableStateOf<String?>(null) }
    var listsError by remember { mutableStateOf<String?>(null) }
    var productsError by remember { mutableStateOf<String?>(null) }
    var calendarError by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var showNewTaskDialog by remember { mutableStateOf(false) }
    var showNewListDialog by remember { mutableStateOf(false) }
    var addItemTargetList by remember { mutableStateOf<ShoppingListDto?>(null) }
    var quickAddProductTargetList by remember { mutableStateOf<ShoppingListDto?>(null) }
    var exportTargetList by remember { mutableStateOf<ShoppingListDto?>(null) }
    var editingListItem by remember { mutableStateOf<ListItemDto?>(null) }
    var showNewEventDialog by remember { mutableStateOf(false) }

    var showProductEditor by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductDto?>(null) }
    var quickScanInitialBarcode by remember { mutableStateOf("") }
    var quickScanInitialBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var quickScanInitialExtraBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var showQuickProductScanner by remember { mutableStateOf(false) }
    var showReceiptScanner by remember { mutableStateOf(false) }

    var confirmDeleteTask by remember { mutableStateOf<TaskDto?>(null) }
    var confirmDeleteList by remember { mutableStateOf<ShoppingListDto?>(null) }
    var confirmDeleteItem by remember { mutableStateOf<ListItemDto?>(null) }
    var confirmDeleteProduct by remember { mutableStateOf<ProductDto?>(null) }
    var confirmDeleteEvent by remember { mutableStateOf<CalendarEventDto?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun loadAll(forceNetwork: Boolean = false) {
        if (!hasAnyCache && tasks.isEmpty() && lists.isEmpty() && products.isEmpty()) {
            isLoading = true
        }
        // Prioridad 1: Productos y listas de compras primero
        when (val pRes = repo.getProducts(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                products = pRes.data.products
                productsVersion++
                productsError = null
            }
            is ApiResult.Error -> {
                productsError = if (pRes.code == 404) {
                    if (debugMode) {
                        "El servidor actual aún no tiene publicado /api/v1/products (HTTP 404). Despliega la última versión del backend para activar el catálogo de productos."
                    } else {
                        "Los productos no están disponibles en este momento."
                    }
                } else {
                    pRes.message
                }
            }
        }
        when (val lRes = repo.getLists(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                lists = lRes.data.lists
                listsError = null
            }
            is ApiResult.Error -> listsError = lRes.message
        }
        // Prioridad 2: Tareas y calendario después
        when (val tRes = repo.getTasks(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                tasks = tRes.data.tasks
                tasksError = null
            }
            is ApiResult.Error -> tasksError = tRes.message
        }
        when (val cRes = repo.getCalendar(forceNetwork = forceNetwork)) {
            is ApiResult.Success -> {
                events = cRes.data.events
                calendarError = null
                CalendarReminderScheduler.syncEvents(
                    context = context,
                    events = events,
                    notificationsEnabled = user.notifications_enabled == 1
                )
            }
            is ApiResult.Error -> calendarError = cRes.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { loadAll() }

    // Al finalizar Chunk 1 (Economía y Productos) tras reconexión, refrescar Productos y Listas al instante
    LaunchedEffect(economyProductsRevision) {
        if (economyProductsRevision > 0L) {
            repo.getCachedProducts()?.data?.let {
                products = it.products
                productsVersion++
                productsError = null
            }
            repo.getCachedLists()?.data?.let {
                lists = it.lists
                listsError = null
            }
            isLoading = false
        }
    }

    // Al finalizar Chunk 2 (Inicio y Agenda), refrescar Tareas y Calendario desde caché actualizada
    LaunchedEffect(syncRevision) {
        if (syncRevision > 0L) {
            repo.getCachedTasks()?.data?.let {
                tasks = it.tasks
                tasksError = null
            }
            repo.getCachedCalendar()?.data?.let {
                events = it.events
                calendarError = null
                CalendarReminderScheduler.syncEvents(
                    context = context,
                    events = events,
                    notificationsEnabled = user.notifications_enabled == 1
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Agenda & Organización", fontWeight = FontWeight.Bold) },
                actions = {
                    if (subTab == 1) {
                        IconButton(onClick = { showReceiptScanner = true }) {
                            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = "Escanear ticket")
                        }
                        IconButton(onClick = { showQuickProductScanner = true }) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Escanear producto")
                        }
                    }
                    IconButton(onClick = { scope.launch { loadAll(forceNetwork = true) } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when {
                        subTab == 0 -> showNewTaskDialog = true
                        subTab == 1 && listsSubTab == 0 -> showNewListDialog = true
                        subTab == 1 && listsSubTab in 1..2 -> {
                            editingProduct = null
                            quickScanInitialBarcode = ""
                            quickScanInitialBitmap = null
                            quickScanInitialExtraBitmaps = emptyList()
                            showProductEditor = true
                        }
                        else -> showNewEventDialog = true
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
                listOf("Tareas", "Listas", "Calendario").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                    ) {
                        Text(label)
                    }
                }
            }

            if (subTab == 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    FilterChip(
                        selected = listsSubTab == 0,
                        onClick = { listsSubTab = 0 },
                        leadingIcon = { Icon(Icons.Rounded.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Mis Listas (${lists.size})") }
                    )
                    FilterChip(
                        selected = listsSubTab == 1,
                        onClick = { listsSubTab = 1 },
                        leadingIcon = { Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Productos (${products.size})") }
                    )
                    FilterChip(
                        selected = listsSubTab == 2,
                        onClick = { listsSubTab = 2 },
                        leadingIcon = { Icon(Icons.Rounded.QueryStats, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Economía Global") }
                    )
                }
            }

            val activeError = when {
                subTab == 0 -> tasksError
                subTab == 1 && listsSubTab == 0 -> listsError
                subTab == 1 && listsSubTab == 1 -> productsError
                subTab == 1 && listsSubTab == 2 -> null
                else -> calendarError
            }

            if (!activeError.isNullOrBlank()) {
                HifaErrorBanner(
                    message = activeError,
                    onDismiss = {
                        when {
                            subTab == 0 -> tasksError = null
                            subTab == 1 && listsSubTab == 0 -> listsError = null
                            subTab == 1 && listsSubTab == 1 -> productsError = null
                            subTab == 1 && listsSubTab == 2 -> Unit
                            else -> calendarError = null
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { statusMessage = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (isLoading && tasks.isEmpty() && lists.isEmpty() && products.isEmpty() && events.isEmpty()) {
                HifaLoadingBox("Cargando agenda...")
            } else {
                when (subTab) {
                    0 -> TasksTabContent(
                        tasks = tasks,
                        user = user,
                        partner = partner,
                        onToggle = { id, checked ->
                            scope.launch {
                                repo.toggleTask(id, checked)
                                loadAll()
                            }
                        },
                        onDelete = { task -> confirmDeleteTask = task }
                    )

                    1 -> when (listsSubTab) {
                        0 -> ListsTabContent(
                            lists = lists,
                            hasCatalogProducts = products.isNotEmpty(),
                            currency = currency,
                            onAddItem = { list -> addItemTargetList = list },
                            onQuickAddFromProducts = { list -> quickAddProductTargetList = list },
                            onExportListToProducts = { list -> exportTargetList = list },
                            onEditItem = { item -> editingListItem = item },
                            onToggleItem = { id, checked ->
                                scope.launch {
                                    when (val res = repo.toggleListItem(id, checked)) {
                                        is ApiResult.Success -> loadAll()
                                        is ApiResult.Error -> listsError = res.message
                                    }
                                }
                            },
                            onDeleteItem = { item -> confirmDeleteItem = item },
                            onDeleteList = { list -> confirmDeleteList = list }
                        )
                        1 -> ProductsTabContent(
                            products = products,
                            lists = lists,
                            currency = currency,
                            onOpenNewProduct = {
                                editingProduct = null
                                quickScanInitialBarcode = ""
                                quickScanInitialBitmap = null
                                quickScanInitialExtraBitmaps = emptyList()
                                showProductEditor = true
                            },
                            onOpenQuickScan = { showQuickProductScanner = true },
                            onOpenReceiptScanner = { showReceiptScanner = true },
                            onEditProduct = { prod ->
                                editingProduct = prod
                                quickScanInitialBarcode = ""
                                quickScanInitialBitmap = null
                                quickScanInitialExtraBitmaps = emptyList()
                                showProductEditor = true
                            },
                            onDeleteProduct = { prod -> confirmDeleteProduct = prod },
                            onAddProductToList = { prod, targetList ->
                                scope.launch {
                                    when (
                                        val res = repo.addListItem(
                                            targetList.id,
                                            CreateListItemRequest(
                                                name = prod.name,
                                                price = prod.price,
                                                quantity = prod.quantity.ifBlank { "1" },
                                                measure_value = prod.measure_value,
                                                measure_unit = prod.measure_unit,
                                                product_id = prod.id,
                                                category = prod.category
                                            )
                                        )
                                    ) {
                                        is ApiResult.Success -> {
                                            statusMessage = "\"${prod.name}\" agregado a \"${targetList.name}\"."
                                            loadAll()
                                        }
                                        is ApiResult.Error -> productsError = res.message
                                    }
                                }
                            }
                        )
                        else -> GlobalEconomyTabContent(
                            repo = repo,
                            lists = lists,
                            productsVersion = productsVersion,
                            currency = currency,
                            debugMode = debugMode,
                            onAddItemToList = { prod, targetList ->
                                scope.launch {
                                    when (
                                        val res = repo.addListItem(
                                            targetList.id,
                                            CreateListItemRequest(
                                                name = prod.name,
                                                price = prod.price,
                                                quantity = prod.quantity.ifBlank { "1" },
                                                measure_value = prod.measure_value,
                                                measure_unit = prod.measure_unit,
                                                product_id = prod.id,
                                                category = prod.category
                                            )
                                        )
                                    ) {
                                        is ApiResult.Success -> {
                                            statusMessage = "\"${prod.name}\" agregado a \"${targetList.name}\"."
                                            loadAll()
                                        }
                                        is ApiResult.Error -> listsError = res.message
                                    }
                                }
                            }
                        )
                    }

                    else -> CalendarTabContent(
                        events = events,
                        onDelete = { ev -> confirmDeleteEvent = ev }
                    )
                }
            }
        }
    }

    if (showNewTaskDialog) {
        val boardSuggestions = remember(tasks) {
            (listOf("General", "Hogar", "Compras y Trámites") + tasks.map { it.board_name })
                .filter { it.isNotBlank() }
                .distinct()
        }
        NewTaskDialog(
            user = user,
            partner = partner,
            boardSuggestions = boardSuggestions,
            onDismiss = { showNewTaskDialog = false },
            onSubmit = { req ->
                scope.launch {
                    when (val res = repo.createTask(req)) {
                        is ApiResult.Success -> {
                            showNewTaskDialog = false
                            loadAll()
                        }
                        is ApiResult.Error -> tasksError = res.message
                    }
                }
            }
        )
    }

    if (showNewListDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewListDialog = false },
            title = { Text("Nueva Lista Compartida") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre (ej. Supermercado)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repo.createList(name)
                            showNewListDialog = false
                            loadAll()
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showNewListDialog = false }) { Text("Cancelar") } }
        )
    }

    val itemCategorySuggestions = remember(lists, products) {
        (listOf("Frutas y verduras", "Almacén", "Lácteos", "Limpieza", "Carnicería", "Bebidas", "Feria", "Fríos comida", "Secos comida") +
            lists.flatMap { l -> l.items.map { it.category } } +
            products.map { it.category })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    if (addItemTargetList != null) {
        ListItemFormDialog(
            title = "Agregar ítem a ${addItemTargetList!!.name}",
            initialName = "",
            initialPrice = "",
            initialQty = "1",
            initialMeasureValue = null,
            initialMeasureUnit = "g",
            defaultMeasureUnitIfEmpty = "g",
            initialCategory = "",
            initialProductId = null,
            products = products,
            currency = currency,
            categorySuggestions = itemCategorySuggestions,
            onDismiss = { addItemTargetList = null },
            onSubmit = { n, p, q, mVal, mUnit, c, pid ->
                scope.launch {
                    when (
                        val res = repo.addListItem(
                            addItemTargetList!!.id,
                            CreateListItemRequest(
                                name = n,
                                price = p,
                                quantity = q,
                                measure_value = mVal,
                                measure_unit = mUnit,
                                product_id = pid,
                                category = c
                            )
                        )
                    ) {
                        is ApiResult.Success -> {
                            addItemTargetList = null
                            loadAll()
                        }
                        is ApiResult.Error -> listsError = res.message
                    }
                }
            }
        )
    }

    if (editingListItem != null) {
        val it = editingListItem!!
        ListItemFormDialog(
            title = "Editar ítem",
            initialName = it.name,
            initialPrice = if (it.price == 0.0) "" else if (it.price % 1.0 == 0.0) it.price.toLong().toString() else it.price.toString(),
            initialQty = it.quantity,
            initialMeasureValue = it.effectiveMeasureValue(),
            initialMeasureUnit = it.effectiveMeasureUnit(),
            defaultMeasureUnitIfEmpty = "",
            initialCategory = it.category,
            initialProductId = it.product_id,
            products = products,
            currency = currency,
            categorySuggestions = itemCategorySuggestions,
            onDismiss = { editingListItem = null },
            onSubmit = { n, p, q, mVal, mUnit, c, pid ->
                scope.launch {
                    val productIdToSend = when {
                        pid != null -> pid
                        it.product_id != null -> 0
                        else -> null
                    }
                    when (
                        val res = repo.updateListItem(
                            it.id,
                            EditListItemRequest(
                                name = n,
                                price = p,
                                quantity = q,
                                measure_value = mVal,
                                measure_unit = mUnit,
                                category = c,
                                product_id = productIdToSend
                            )
                        )
                    ) {
                        is ApiResult.Success -> {
                            editingListItem = null
                            loadAll()
                        }
                        is ApiResult.Error -> listsError = res.message
                    }
                }
            }
        )
    }

    if (showNewEventDialog) {
        NewEventDialog(
            onDismiss = { showNewEventDialog = false },
            onSubmit = { req ->
                scope.launch {
                    when (val res = repo.createCalendarEvent(req)) {
                        is ApiResult.Success -> {
                            showNewEventDialog = false
                            loadAll()
                        }
                        is ApiResult.Error -> calendarError = res.message
                    }
                }
            }
        )
    }

    confirmDeleteTask?.let { t ->
        ConfirmDeleteDialog(
            title = "Eliminar tarea",
            message = "¿Seguro que quieres eliminar \"${t.title}\"?",
            onDismiss = { confirmDeleteTask = null },
            onConfirm = {
                confirmDeleteTask = null
                scope.launch {
                    repo.deleteTask(t.id)
                    loadAll()
                }
            }
        )
    }

    confirmDeleteList?.let { list ->
        ConfirmDeleteDialog(
            title = "Eliminar lista",
            message = "¿Seguro que quieres eliminar la lista \"${list.name}\" y todos sus ítems?",
            onDismiss = { confirmDeleteList = null },
            onConfirm = {
                confirmDeleteList = null
                scope.launch {
                    repo.deleteList(list.id)
                    loadAll()
                }
            }
        )
    }

    confirmDeleteItem?.let { item ->
        ConfirmDeleteDialog(
            title = "Eliminar ítem",
            message = "¿Seguro que quieres quitar \"${item.name}\" de la lista?",
            onDismiss = { confirmDeleteItem = null },
            onConfirm = {
                confirmDeleteItem = null
                scope.launch {
                    repo.deleteListItem(item.id)
                    loadAll()
                }
            }
        )
    }

    confirmDeleteEvent?.let { ev ->
        ConfirmDeleteDialog(
            title = "Eliminar evento",
            message = "¿Seguro que quieres eliminar el evento \"${ev.title}\"?",
            onDismiss = { confirmDeleteEvent = null },
            onConfirm = {
                confirmDeleteEvent = null
                scope.launch {
                    repo.deleteCalendarEvent(ev.id)
                    loadAll()
                }
            }
        )
    }

    confirmDeleteProduct?.let { prod ->
        ConfirmDeleteDialog(
            title = "Eliminar producto",
            message = "¿Seguro que quieres eliminar \"${prod.name}\" del catálogo?",
            onDismiss = { confirmDeleteProduct = null },
            onConfirm = {
                confirmDeleteProduct = null
                scope.launch {
                    when (val res = repo.deleteProduct(prod.id)) {
                        is ApiResult.Success -> {
                            statusMessage = "Producto eliminado."
                            loadAll()
                        }
                        is ApiResult.Error -> productsError = res.message
                    }
                }
            }
        )
    }

    quickAddProductTargetList?.let { targetList ->
        QuickAddProductToListDialog(
            listName = targetList.name,
            products = products,
            currency = currency,
            onDismiss = { quickAddProductTargetList = null },
            onSelectProduct = { prod ->
                quickAddProductTargetList = null
                scope.launch {
                    when (
                        val res = repo.addListItem(
                            targetList.id,
                            CreateListItemRequest(
                                name = prod.name,
                                price = prod.price,
                                quantity = prod.quantity.ifBlank { "1" },
                                measure_value = prod.measure_value,
                                measure_unit = prod.measure_unit,
                                product_id = prod.id,
                                category = prod.category
                            )
                        )
                    ) {
                        is ApiResult.Success -> {
                            statusMessage = "\"${prod.name}\" sumado a \"${targetList.name}\"."
                            loadAll()
                        }
                        is ApiResult.Error -> listsError = res.message
                    }
                }
            }
        )
    }

    exportTargetList?.let { targetList ->
        ExportListToProductsDialog(
            repo = repo,
            list = targetList,
            catalogProducts = products,
            debugMode = debugMode,
            onDismiss = { exportTargetList = null },
            onExported = { res ->
                exportTargetList = null
                statusMessage = buildString {
                    append("Exportados ${res.exportedCount} producto(s) a Productos")
                    if (res.linkedCount > 0) append(" (${res.linkedCount} vinculado(s) en la lista)")
                    append(".")
                }
                scope.launch { loadAll() }
            }
        )
    }

    if (showReceiptScanner) {
        ReceiptScannerDialog(
            repo = repo,
            catalogProducts = products,
            currency = currency,
            debugMode = debugMode,
            onDismiss = { showReceiptScanner = false },
            onCommitted = { res ->
                showReceiptScanner = false
                listsSubTab = 1
                val parts = buildList {
                    if (res.createdCount > 0) add("${res.createdCount} nuevo(s)")
                    if (res.updatedCount > 0) add("${res.updatedCount} actualizado(s)")
                }
                statusMessage = if (parts.isNotEmpty()) {
                    "Ticket guardado: ${parts.joinToString(", ")}."
                } else {
                    "Ticket procesado."
                }
                scope.launch { loadAll() }
            }
        )
    }

    if (showQuickProductScanner) {
        ProductScannerDialog(
            debugMode = debugMode,
            onDismiss = { showQuickProductScanner = false },
            onScanComplete = { result ->
                showQuickProductScanner = false
                editingProduct = null
                quickScanInitialBarcode = result.barcode.orEmpty()
                quickScanInitialBitmap = result.mainBitmap
                quickScanInitialExtraBitmaps = result.extraBitmaps
                listsSubTab = 1
                showProductEditor = true
            }
        )
    }

    if (showProductEditor) {
        ProductEditorDialog(
            repo = repo,
            existingProduct = editingProduct,
            initialBarcode = quickScanInitialBarcode,
            initialCapturedBitmap = quickScanInitialBitmap,
            initialExtraBitmaps = quickScanInitialExtraBitmaps,
            debugMode = debugMode,
            onDismiss = {
                showProductEditor = false
                editingProduct = null
                quickScanInitialBarcode = ""
                quickScanInitialBitmap = null
                quickScanInitialExtraBitmaps = emptyList()
            },
            onSaved = {
                showProductEditor = false
                editingProduct = null
                quickScanInitialBarcode = ""
                quickScanInitialBitmap = null
                quickScanInitialExtraBitmaps = emptyList()
                statusMessage = "Producto guardado en el catálogo."
                scope.launch { loadAll() }
            }
        )
    }
}

@Composable
private fun TasksTabContent(
    tasks: List<TaskDto>,
    user: UserDto,
    partner: UserDto?,
    onToggle: (Int, Boolean) -> Unit,
    onDelete: (TaskDto) -> Unit
) {
    val boards = remember(tasks) {
        (listOf("General", "Hogar", "Compras y Trámites") + tasks.map { it.board_name }).distinct()
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(boards) { board ->
            val boardTasks = tasks.filter { it.board_name == board }
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "$board (${boardTasks.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    if (boardTasks.isEmpty()) {
                        Text("Sin tareas en este tablero.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        boardTasks.forEach { t ->
                            val who = when {
                                t.assigned_to == "both" -> "Ambos"
                                t.assigned_to.toIntOrNull() == user.id -> user.first_name
                                else -> partner?.first_name ?: "Pareja"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = t.completed == 1,
                                    onCheckedChange = { onToggle(t.id, it) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t.title,
                                        textDecoration = if (t.completed == 1) TextDecoration.LineThrough else null,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        HifaBadge(text = t.priority)
                                        HifaBadge(text = who)
                                    }
                                    if (t.due_datetime.isNotBlank()) {
                                        Text(
                                            t.due_datetime.replace("T", " "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onDelete(t) }) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListsTabContent(
    lists: List<ShoppingListDto>,
    hasCatalogProducts: Boolean,
    currency: String,
    onAddItem: (ShoppingListDto) -> Unit,
    onQuickAddFromProducts: (ShoppingListDto) -> Unit,
    onExportListToProducts: (ShoppingListDto) -> Unit,
    onEditItem: (ListItemDto) -> Unit,
    onToggleItem: (Int, Boolean) -> Unit,
    onDeleteItem: (ListItemDto) -> Unit,
    onDeleteList: (ShoppingListDto) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (lists.isEmpty()) {
            item {
                Text("No tienes listas aún. Toca + para crear una.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(lists, key = { it.id }) { list ->
                val sortedItems = remember(list.items) { list.items.sortedBy { it.checked } }
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(list.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Total: ${formatMoney(list.totalPrice, currency)} · Comprado: ${formatMoney(list.checkedPrice, currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HifaSuccess
                                )
                            }
                            if (sortedItems.isNotEmpty()) {
                                IconButton(onClick = { onExportListToProducts(list) }) {
                                    Icon(Icons.Rounded.IosShare, contentDescription = "Exportar a Productos")
                                }
                            }
                            if (hasCatalogProducts) {
                                IconButton(onClick = { onQuickAddFromProducts(list) }) {
                                    Icon(Icons.Rounded.Inventory2, contentDescription = "Sumar desde Productos")
                                }
                            }
                            IconButton(onClick = { onAddItem(list) }) {
                                Icon(Icons.Rounded.AddShoppingCart, contentDescription = "Agregar ítem")
                            }
                            IconButton(onClick = { onDeleteList(list) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar lista", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (sortedItems.isEmpty()) {
                            Text("Lista vacía.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            sortedItems.forEach { item ->
                                val effectiveCategory = item.category.ifBlank { item.product_category }
                                val measureLabel = item.effectiveMeasureLabel()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = item.checked == 1,
                                        onCheckedChange = { onToggleItem(item.id, it) }
                                    )
                                    if (item.product_image_url.isNotBlank()) {
                                        HifaNetworkImage(
                                            url = item.product_image_url,
                                            contentDescription = item.name,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.name} (${item.quantity})",
                                            textDecoration = if (item.checked == 1) TextDecoration.LineThrough else null,
                                            fontWeight = FontWeight.Medium
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                formatMoney(item.price, currency),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (measureLabel.isNotBlank()) {
                                                HifaBadge(text = measureLabel)
                                            }
                                            if (item.product_id != null) {
                                                Icon(
                                                    Icons.Rounded.Link,
                                                    contentDescription = "Vinculado a producto",
                                                    modifier = Modifier.size(14.dp),
                                                    tint = HifaSuccess
                                                )
                                            }
                                            if (effectiveCategory.isNotBlank()) {
                                                HifaBadge(text = effectiveCategory)
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onEditItem(item) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Editar", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteItem(item) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Eliminar", modifier = Modifier.size(18.dp))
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

@Composable
private fun CalendarTabContent(
    events: List<CalendarEventDto>,
    onDelete: (CalendarEventDto) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (events.isEmpty()) {
            item {
                Text("No hay eventos agendados todavía.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(events, key = { it.id }) { ev ->
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ev.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                ev.start_datetime.replace("T", " ") +
                                    if (ev.end_datetime.isNotBlank()) " → ${ev.end_datetime.replace("T", " ")}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            HifaBadge(text = "Recordar ${ev.remind_offset_value} ${ev.remind_offset_unit} antes")
                            if (ev.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(ev.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        IconButton(onClick = { onDelete(ev) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewTaskDialog(
    user: UserDto,
    partner: UserDto?,
    boardSuggestions: List<String>,
    onDismiss: () -> Unit,
    onSubmit: (TaskRequest) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var board by remember { mutableStateOf("General") }
    var priority by remember { mutableStateOf("media") }
    var assignedTo by remember { mutableStateOf("both") }
    var due by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Tarea") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    boardSuggestions.forEach { b ->
                        FilterChip(selected = board == b, onClick = { board = b }, label = { Text(b) })
                    }
                }
                OutlinedTextField(value = board, onValueChange = { board = it }, label = { Text("Tablero") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("alta", "media", "baja").forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = assignedTo == "both", onClick = { assignedTo = "both" }, label = { Text("Ambos") })
                    FilterChip(selected = assignedTo == user.id.toString(), onClick = { assignedTo = user.id.toString() }, label = { Text(user.first_name) })
                    if (partner != null) {
                        FilterChip(selected = assignedTo == partner.id.toString(), onClick = { assignedTo = partner.id.toString() }, label = { Text(partner.first_name) })
                    }
                }
                DateTimePickerField(label = "Fecha límite (opcional)", value = due, onValueChange = { due = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(TaskRequest(title, board, priority, assignedTo, due)) },
                enabled = title.isNotBlank()
            ) { Text("Agregar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListItemFormDialog(
    title: String,
    initialName: String,
    initialPrice: String,
    initialQty: String,
    initialMeasureValue: Double? = null,
    initialMeasureUnit: String = "",
    defaultMeasureUnitIfEmpty: String = "g",
    initialCategory: String = "",
    initialProductId: Int? = null,
    products: List<ProductDto> = emptyList(),
    currency: String = "ARS",
    categorySuggestions: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (String, Double, String, Double?, String, String, Int?) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var price by remember { mutableStateOf(initialPrice) }
    var qty by remember { mutableStateOf(initialQty) }
    var measureValueText by remember { mutableStateOf(MeasureHelper.formatMeasureNumber(initialMeasureValue)) }
    var measureUnit by remember {
        mutableStateOf(initialMeasureUnit.ifBlank { defaultMeasureUnitIfEmpty })
    }
    var category by remember { mutableStateOf(initialCategory) }
    var selectedProductId by remember { mutableStateOf(initialProductId) }

    val linkedProduct = remember(selectedProductId, products) {
        selectedProductId?.let { pid -> products.firstOrNull { it.id == pid } }
    }

    val matchingProducts = remember(name, products, selectedProductId) {
        val q = ProductLabelParser.normalizeSearch(name)
        if (selectedProductId != null || q.length < 2) {
            emptyList()
        } else {
            products
                .mapNotNull { prod ->
                    val nameN = ProductLabelParser.normalizeSearch(prod.name)
                    val catN = ProductLabelParser.normalizeSearch(prod.category)
                    val storeN = ProductLabelParser.normalizeSearch(prod.store_location)
                    val bcN = ProductLabelParser.normalizeSearch(prod.barcode)
                    val score = when {
                        nameN.startsWith(q) -> 0
                        nameN.contains(q) -> 1
                        catN.contains(q) || storeN.contains(q) || bcN.contains(q) -> 2
                        else -> -1
                    }
                    if (score >= 0) score to prod else null
                }
                .sortedWith(compareBy({ it.first }, { it.second.name }))
                .take(5)
                .map { it.second }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Producto *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedProductId != null) {
                    InputChip(
                        selected = true,
                        onClick = {
                            selectedProductId = null
                            measureValueText = ""
                            measureUnit = defaultMeasureUnitIfEmpty
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            Icon(Icons.Rounded.Close, contentDescription = "Desvincular", modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                "Vinculado: ${linkedProduct?.name ?: "Producto"}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                } else if (matchingProducts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Sugerencias del catálogo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        matchingProducts.forEach { prod ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        name = prod.name
                                        price = if (prod.price > 0.0) {
                                            if (prod.price % 1.0 == 0.0) prod.price.toLong().toString() else prod.price.toString()
                                        } else ""
                                        qty = prod.quantity.ifBlank { "1" }
                                        measureValueText = MeasureHelper.formatMeasureNumber(prod.measure_value)
                                        measureUnit = prod.measure_unit.ifBlank { defaultMeasureUnitIfEmpty }
                                        if (prod.category.isNotBlank() && prod.category != "General") {
                                            category = prod.category
                                        }
                                        selectedProductId = prod.id
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            prod.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            listOfNotNull(
                                                prod.quantity.ifBlank { null },
                                                prod.measureLabel().ifBlank { null },
                                                prod.store_location.ifBlank { null },
                                                prod.category.ifBlank { null }
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        formatMoney(prod.price, currency),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text("Precio") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it },
                        label = { Text("Cantidad comprada") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                MeasureInputGroup(
                    valueText = measureValueText,
                    onValueChange = { measureValueText = it },
                    unit = measureUnit,
                    onUnitChange = { measureUnit = it },
                    valueLabel = "Peso / Vol. neto",
                    valuePlaceholder = "Ej: 500, 1.5"
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Sección / Categoría (opcional)") },
                    placeholder = { Text("Ej: Limpieza, Feria, Fríos comida") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (categorySuggestions.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categorySuggestions.take(8).forEach { suggestion ->
                            FilterChip(
                                selected = category.equals(suggestion, ignoreCase = true),
                                onClick = {
                                    category = if (category.equals(suggestion, ignoreCase = true)) "" else suggestion
                                },
                                label = { Text(suggestion) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolvedMeasure = MeasureHelper.normalizeMeasure(measureValueText, measureUnit)
                    onSubmit(
                        name.trim(),
                        price.replace(",", ".").toDoubleOrNull() ?: 0.0,
                        qty.trim().ifBlank { "1" },
                        resolvedMeasure.value,
                        resolvedMeasure.unit,
                        category.trim(),
                        selectedProductId
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewEventDialog(
    onDismiss: () -> Unit,
    onSubmit: (CreateCalendarEventRequest) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(nowIsoDateTime()) }
    var end by remember { mutableStateOf("") }
    var remVal by remember { mutableStateOf("30") }
    var remUnit by remember { mutableStateOf("minutes") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo Evento") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                DateTimePickerField(label = "Inicio *", value = start, onValueChange = { start = it })
                DateTimePickerField(label = "Fin (opcional)", value = end, onValueChange = { end = it })
                OutlinedTextField(
                    value = remVal,
                    onValueChange = { remVal = it.filter { c -> c.isDigit() } },
                    label = { Text("Recordar antes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "minutes" to "Min",
                        "hours" to "Horas",
                        "days" to "Días",
                        "weeks" to "Semanas",
                        "months" to "Meses"
                    ).forEach { (u, lbl) ->
                        FilterChip(selected = remUnit == u, onClick = { remUnit = u }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Notas / Lugar") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        CreateCalendarEventRequest(
                            title = title,
                            start_datetime = start,
                            end_datetime = end,
                            remind_offset_value = remVal.toIntOrNull() ?: 30,
                            remind_offset_unit = remUnit,
                            description = desc
                        )
                    )
                },
                enabled = title.isNotBlank() && start.isNotBlank()
            ) { Text("Agendar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
