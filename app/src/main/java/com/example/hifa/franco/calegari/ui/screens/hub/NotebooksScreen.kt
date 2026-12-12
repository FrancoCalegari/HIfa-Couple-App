package com.example.hifa.franco.calegari.ui.screens.hub

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.hifa.franco.calegari.core.network.ApiResult
import com.example.hifa.franco.calegari.data.model.NotebookDto
import com.example.hifa.franco.calegari.data.model.NotebookPageDto
import com.example.hifa.franco.calegari.data.repository.HifaRepository
import com.example.hifa.franco.calegari.ui.components.ConfirmDeleteDialog
import com.example.hifa.franco.calegari.ui.components.FullscreenImageDialog
import com.example.hifa.franco.calegari.ui.components.HifaErrorBanner
import com.example.hifa.franco.calegari.ui.components.HifaLoadingBox
import com.example.hifa.franco.calegari.ui.components.HifaNetworkImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebooksScreen(
    repo: HifaRepository,
    onBack: () -> Unit
) {
    var notebooks by remember { mutableStateOf<List<NotebookDto>>(emptyList()) }
    var selectedNbId by remember { mutableStateOf<Int?>(null) }
    var selectedPageId by remember { mutableStateOf<Int?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var previewMode by remember { mutableStateOf(true) }

    var showNewNbDialog by remember { mutableStateOf(false) }
    var showNewPageDialog by remember { mutableStateOf(false) }
    var confirmDeleteNb by remember { mutableStateOf<NotebookDto?>(null) }
    var confirmDeletePage by remember { mutableStateOf<NotebookPageDto?>(null) }
    var fullscreenImageUrl by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingNavigation by remember { mutableStateOf<(() -> Unit)?>(null) }

    var editTitle by remember { mutableStateOf("") }
    var editMarkdown by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun syncPageEditor(page: NotebookPageDto?) {
        editTitle = page?.title ?: ""
        editMarkdown = page?.markdown_content ?: ""
    }

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = repo.getNotebooks()) {
            is ApiResult.Success -> {
                notebooks = res.data.notebooks
                val nb = notebooks.find { it.id == selectedNbId } ?: notebooks.firstOrNull()
                selectedNbId = nb?.id
                val pg = nb?.pages?.find { it.id == selectedPageId } ?: nb?.pages?.firstOrNull()
                selectedPageId = pg?.id
                syncPageEditor(pg)
            }
            is ApiResult.Error -> error = res.message
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { load() }

    val activeNb = notebooks.find { it.id == selectedNbId }
    val activePage = activeNb?.pages?.find { it.id == selectedPageId }
    val hasUnsavedChanges = activePage != null &&
        (editTitle != activePage.title || editMarkdown != activePage.markdown_content)

    fun attemptSwitch(action: () -> Unit) {
        if (hasUnsavedChanges) {
            pendingNavigation = action
        } else {
            action()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                when (val up = repo.uploadImageUri(context, uri)) {
                    is ApiResult.Success -> {
                        editMarkdown += "\n![Foto](${up.data})\n"
                        statusMsg = "Foto insertada en el Markdown. Toca Guardar."
                    }
                    is ApiResult.Error -> error = up.message
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cuadernos Markdown", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { attemptSwitch(onBack) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = { showNewNbDialog = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Nuevo Cuaderno")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading && notebooks.isEmpty()) {
            HifaLoadingBox("Cargando cuadernos...", Modifier.padding(padding))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HifaErrorBanner(message = error, onDismiss = { error = null })
                if (!statusMsg.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(statusMsg!!, modifier = Modifier.padding(10.dp))
                    }
                }

                // Notebooks selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(notebooks, key = { it.id }) { nb ->
                        FilterChip(
                            selected = nb.id == activeNb?.id,
                            onClick = {
                                if (nb.id != activeNb?.id) {
                                    attemptSwitch {
                                        selectedNbId = nb.id
                                        val firstPage = nb.pages.firstOrNull()
                                        selectedPageId = firstPage?.id
                                        syncPageEditor(firstPage)
                                    }
                                }
                            },
                            label = { Text("${nb.icon} ${nb.title} (${nb.pages.size})") }
                        )
                    }
                }

                if (activeNb != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${activeNb.icon} ${activeNb.title}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Row {
                            OutlinedButton(onClick = { showNewPageDialog = true }) {
                                Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Página")
                            }
                            IconButton(onClick = { confirmDeleteNb = activeNb }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar cuaderno", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    // Pages selector + quick delete page
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(activeNb.pages, key = { it.id }) { p ->
                                FilterChip(
                                    selected = p.id == activePage?.id,
                                    onClick = {
                                        if (p.id != activePage?.id) {
                                            attemptSwitch {
                                                selectedPageId = p.id
                                                syncPageEditor(p)
                                            }
                                        }
                                    },
                                    label = { Text(p.title) }
                                )
                            }
                        }
                        if (activePage != null) {
                            IconButton(onClick = { confirmDeletePage = activePage }) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = "Eliminar página",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    if (activePage != null) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = previewMode,
                                onClick = { previewMode = true },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) { Text("Vista Previa") }
                            SegmentedButton(
                                selected = !previewMode,
                                onClick = { previewMode = false },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) { Text(if (hasUnsavedChanges) "Editar *" else "Editar Markdown") }
                        }

                        if (previewMode) {
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    if (editTitle.isNotBlank()) {
                                        Text(
                                            text = editTitle,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    }
                                    MarkdownInteractivePreview(
                                        markdown = editMarkdown,
                                        onToggleCheckbox = { lineIdx, checked ->
                                            val lines = editMarkdown.split("\n").toMutableList()
                                            if (lineIdx in lines.indices) {
                                                lines[lineIdx] = if (checked) {
                                                    lines[lineIdx].replaceFirst(Regex("^-\\s+\\[ ]"), "- [x]")
                                                } else {
                                                    lines[lineIdx].replaceFirst(Regex("^-\\s+\\[[xX]]"), "- [ ]")
                                                }
                                                editMarkdown = lines.joinToString("\n")
                                                scope.launch {
                                                    repo.updateNotebookPage(activePage.id, editTitle, editMarkdown)
                                                }
                                            }
                                        },
                                        onImageClick = { url, alt ->
                                            fullscreenImageUrl = url to alt
                                        }
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Título de página") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = editMarkdown,
                                onValueChange = { editMarkdown = it },
                                label = { Text("Contenido Markdown") },
                                minLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Foto")
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            repo.updateNotebookPage(activePage.id, editTitle, editMarkdown)
                                            statusMsg = "Página guardada."
                                            load()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Guardar")
                                }
                                IconButton(onClick = { confirmDeletePage = activePage }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar página", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewNbDialog) {
        var icon by remember { mutableStateOf("📓") }
        var title by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewNbDialog = false },
            title = { Text("Nuevo Cuaderno") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = icon, onValueChange = { icon = it }, label = { Text("Emoji ícono") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = repo.createNotebook(title, icon.ifBlank { "📓" })
                            if (res is ApiResult.Success) selectedNbId = res.data.id
                            showNewNbDialog = false
                            load()
                        }
                    },
                    enabled = title.isNotBlank()
                ) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showNewNbDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showNewPageDialog && activeNb != null) {
        var pageTitle by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPageDialog = false },
            title = { Text("Nueva Página") },
            text = {
                OutlinedTextField(value = pageTitle, onValueChange = { pageTitle = it }, label = { Text("Título *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val res = repo.createNotebookPage(activeNb.id, pageTitle)
                            if (res is ApiResult.Success) selectedPageId = res.data.id
                            showNewPageDialog = false
                            load()
                        }
                    },
                    enabled = pageTitle.isNotBlank()
                ) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { showNewPageDialog = false }) { Text("Cancelar") } }
        )
    }

    confirmDeleteNb?.let { nb ->
        ConfirmDeleteDialog(
            title = "Eliminar cuaderno",
            message = "¿Seguro que quieres eliminar el cuaderno \"${nb.title}\" y todas sus páginas?",
            onDismiss = { confirmDeleteNb = null },
            onConfirm = {
                confirmDeleteNb = null
                scope.launch {
                    repo.deleteNotebook(nb.id)
                    selectedNbId = null
                    selectedPageId = null
                    load()
                }
            }
        )
    }

    confirmDeletePage?.let { page ->
        ConfirmDeleteDialog(
            title = "Eliminar página",
            message = "¿Seguro que quieres eliminar la página \"${page.title}\"?",
            onDismiss = { confirmDeletePage = null },
            onConfirm = {
                confirmDeletePage = null
                scope.launch {
                    repo.deleteNotebookPage(page.id)
                    selectedPageId = null
                    load()
                }
            }
        )
    }

    pendingNavigation?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingNavigation = null },
            title = { Text("Cambios sin guardar") },
            text = { Text("Tienes cambios sin guardar en esta página. ¿Qué quieres hacer?") },
            confirmButton = {
                Button(onClick = {
                    val pageId = activePage?.id
                    val nextAction = action
                    pendingNavigation = null
                    scope.launch {
                        if (pageId != null) {
                            repo.updateNotebookPage(pageId, editTitle, editMarkdown)
                            load()
                        }
                        nextAction()
                    }
                }) { Text("Guardar y salir") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingNavigation = null }) { Text("Cancelar") }
                    TextButton(onClick = {
                        val nextAction = action
                        pendingNavigation = null
                        nextAction()
                    }) { Text("Descartar") }
                }
            }
        )
    }

    fullscreenImageUrl?.let { (url, alt) ->
        FullscreenImageDialog(
            url = url,
            title = alt,
            onDismiss = { fullscreenImageUrl = null }
        )
    }
}

@Composable
private fun MarkdownInteractivePreview(
    markdown: String,
    onToggleCheckbox: (lineIndex: Int, checked: Boolean) -> Unit,
    onImageClick: (url: String, alt: String) -> Unit
) {
    val lines = markdown.split("\n")
    val imgRegex = Regex("!\\[([^\\]]*)]\\(([^)]+)\\)")
    val checkUnchecked = Regex("^-\\s+\\[ ]\\s*(.*)$")
    val checkChecked = Regex("^-\\s+\\[[xX]]\\s*(.*)$")
    val bulletRegex = Regex("^[-*]\\s+(.*)$")
    val numberedRegex = Regex("^(\\d+)\\.\\s+(.*)$")
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant

    lines.forEachIndexed { idx, raw ->
        val line = raw.trimEnd()
        when {
            line.trim() == "---" || line.trim() == "***" -> {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            }
            line.startsWith("### ") -> {
                Text(
                    text = buildMarkdownInlineAnnotated(line.drop(4), linkColor, codeBg),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            line.startsWith("## ") -> {
                Text(
                    text = buildMarkdownInlineAnnotated(line.drop(3), linkColor, codeBg),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            line.startsWith("# ") -> {
                Text(
                    text = buildMarkdownInlineAnnotated(line.drop(2), linkColor, codeBg),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            checkUnchecked.matches(line) -> {
                val text = checkUnchecked.find(line)?.groupValues?.getOrNull(1) ?: ""
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = false, onCheckedChange = { onToggleCheckbox(idx, true) })
                    Text(buildMarkdownInlineAnnotated(text, linkColor, codeBg))
                }
            }
            checkChecked.matches(line) -> {
                val text = checkChecked.find(line)?.groupValues?.getOrNull(1) ?: ""
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = true, onCheckedChange = { onToggleCheckbox(idx, false) })
                    Text(
                        text = buildMarkdownInlineAnnotated(text, linkColor, codeBg),
                        textDecoration = TextDecoration.LineThrough,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            imgRegex.containsMatchIn(line) -> {
                val m = imgRegex.find(line)!!
                val alt = m.groupValues[1]
                val url = m.groupValues[2]
                HifaNetworkImage(
                    url = url,
                    contentDescription = alt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clickable { onImageClick(url, alt) }
                )
            }
            line.startsWith("> ") -> {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildMarkdownInlineAnnotated(line.drop(2), linkColor, codeBg),
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            bulletRegex.matches(line) -> {
                val content = bulletRegex.find(line)?.groupValues?.getOrNull(1) ?: ""
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("•", fontWeight = FontWeight.Bold)
                    Text(buildMarkdownInlineAnnotated(content, linkColor, codeBg))
                }
            }
            numberedRegex.matches(line) -> {
                val m = numberedRegex.find(line)!!
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${m.groupValues[1]}.", fontWeight = FontWeight.Bold)
                    Text(buildMarkdownInlineAnnotated(m.groupValues[2], linkColor, codeBg))
                }
            }
            line.isNotBlank() -> {
                Text(buildMarkdownInlineAnnotated(line, linkColor, codeBg))
            }
        }
    }
}

internal fun buildMarkdownInlineAnnotated(
    input: String,
    linkColor: androidx.compose.ui.graphics.Color,
    codeBackground: androidx.compose.ui.graphics.Color
): AnnotatedString {
    val tokenRegex = Regex("""(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`|\[[^\[\]]+]\([^)]+\))""")
    return buildAnnotatedString {
        var cursor = 0
        for (match in tokenRegex.findAll(input)) {
            if (match.range.first > cursor) {
                append(input.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("**") && token.endsWith("**") && token.length > 4 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("*") && token.endsWith("*") && token.length > 2 -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                token.startsWith("`") && token.endsWith("`") && token.length > 2 -> {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                token.startsWith("[") -> {
                    val splitIdx = token.indexOf("](")
                    if (splitIdx > 0) {
                        val label = token.substring(1, splitIdx)
                        val url = token.substring(splitIdx + 2, token.length - 1)
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        ) {
                            append(label)
                        }
                    } else {
                        append(token)
                    }
                }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            append(input.substring(cursor))
        }
    }
}

