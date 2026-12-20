package com.example.hifa.franco.calegari

import com.example.hifa.franco.calegari.core.cache.HifaCacheKeys
import com.example.hifa.franco.calegari.core.cache.OfflineCacheStore
import com.example.hifa.franco.calegari.core.diagnostics.BugReportCategory
import com.example.hifa.franco.calegari.core.diagnostics.BugReportEmailHelper
import com.example.hifa.franco.calegari.core.diagnostics.DiagnosticBuffer
import com.example.hifa.franco.calegari.core.diagnostics.DiagnosticLevel
import com.example.hifa.franco.calegari.core.network.ConnectivityObserver
import com.example.hifa.franco.calegari.core.network.MediaResolver
import com.example.hifa.franco.calegari.core.notifications.CalendarReminderScheduler
import com.example.hifa.franco.calegari.core.scanner.LocalReceiptParser
import com.example.hifa.franco.calegari.core.scanner.OcrBoxLine
import com.example.hifa.franco.calegari.core.scanner.OcrLineCandidate
import com.example.hifa.franco.calegari.core.scanner.OpenFoodFactsClient
import com.example.hifa.franco.calegari.core.scanner.ProductLabelParser
import com.example.hifa.franco.calegari.core.scanner.ReceiptScanHelper
import com.example.hifa.franco.calegari.core.scanner.ReceiptSocOptimizer
import com.example.hifa.franco.calegari.core.scanner.SocHardwareProfile
import com.example.hifa.franco.calegari.core.scanner.SocVendor
import com.example.hifa.franco.calegari.core.sync.ChunkExecutionReport
import com.example.hifa.franco.calegari.core.sync.ChunkedSyncManager
import com.example.hifa.franco.calegari.core.sync.SyncChunk
import com.example.hifa.franco.calegari.core.sync.SyncChunkExecutor
import com.example.hifa.franco.calegari.core.updater.AppUpdateManager
import com.example.hifa.franco.calegari.core.updater.AppUpdateVersionHelper
import com.example.hifa.franco.calegari.core.updater.GitHubReleaseAssetDto
import com.example.hifa.franco.calegari.core.updater.GitHubReleaseDto
import com.example.hifa.franco.calegari.data.model.*
import com.example.hifa.franco.calegari.ui.components.formatMoney
import com.example.hifa.franco.calegari.ui.screens.hub.Dice3DMath
import com.example.hifa.franco.calegari.ui.screens.hub.RoulettePortabilityUtils
import com.example.hifa.franco.calegari.widget.WidgetSnapshotHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class HifaCoreUnitTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Test
    fun mediaResolver_resolvesRelativeAndAbsoluteUrls() {
        assertNull(MediaResolver.resolveUrl(null))
        assertNull(MediaResolver.resolveUrl("   "))

        assertEquals(
            "https://hifa-proyecto.vercel.app/uploads/avatar.jpg",
            MediaResolver.resolveUrl("/uploads/avatar.jpg")
        )
        assertEquals(
            "https://hifa-proyecto.vercel.app/api/storage/remote/42",
            MediaResolver.resolveUrl(" /api/storage/remote/42 ")
        )
        assertEquals(
            "https://cdn.example.com/photo.png",
            MediaResolver.resolveUrl("https://cdn.example.com/photo.png")
        )
        assertEquals(
            "data:image/svg+xml;utf8,%3Csvg%3E%3C/svg%3E",
            MediaResolver.resolveUrl("data:image/svg+xml;utf8,%3Csvg%3E%3C/svg%3E")
        )
    }

    @Test
    fun uploadRequest_usesDataUrlField() {
        val req = MediaResolver.buildUploadRequest("nota.webp", "data:image/webp;base64,AAAA")
        val serialized = json.encodeToString(UploadRequest.serializer(), req)
        assertTrue(serialized.contains("\"filename\":\"nota.webp\""))
        assertTrue(serialized.contains("\"dataUrl\":\"data:image/webp;base64,AAAA\""))
    }

    @Test
    fun mediaResolver_compressionHelpers_subsampleAndNormalizeExtensions() {
        assertEquals(1, MediaResolver.calculateInSampleSize(1080, 800, 1080))
        assertEquals(2, MediaResolver.calculateInSampleSize(4000, 3000, 1080))
        assertEquals(4, MediaResolver.calculateInSampleSize(8000, 6000, 1080))
        assertEquals("foto_vacaciones.webp", MediaResolver.replaceExtension("foto_vacaciones.jpg", "webp"))
        assertEquals("captura.webp", MediaResolver.replaceExtension("captura", "webp"))
    }

    @Test
    fun formatMoney_formatsCurrenciesCorrectly() {
        val usd = formatMoney(1250.5, "USD")
        assertTrue(usd.startsWith("US$"))

        val eur = formatMoney(-99.0, "EUR")
        assertTrue(eur.startsWith("-€"))

        val ars = formatMoney(500.0, "ARS")
        assertTrue(ars.startsWith("$"))
    }

    @Test
    fun meResponse_deserializesWithSqliteFlagsAndNulls() {
        val payload = """
            {
              "user": {
                "id": 1,
                "first_name": "Franco",
                "last_name": "Calegari",
                "age": 24,
                "email": "franco@hifa.app",
                "avatar_url": "/api/storage/remote/1",
                "couple_id": 10,
                "pair_code": "HIFA-1234",
                "theme": "dark",
                "language": "es",
                "currency": "ARS",
                "notifications_enabled": 1,
                "profile_completed": 1,
                "tastes": {
                  "favorite_food": "Milanesa",
                  "favorite_color": "Azul"
                }
              },
              "partner": {
                "id": 2,
                "first_name": "Sofi",
                "last_name": "Gomez",
                "age": 23,
                "email": "sofi@hifa.app",
                "couple_id": 10,
                "profile_completed": 1
              },
              "couple": {
                "id": 10,
                "relationship_start": "2023-02-14",
                "shared_info": { "motto": "Siempre juntos" },
                "streak_count": 7
              },
              "notifications": [
                {
                  "id": 5,
                  "couple_id": 10,
                  "title": "Nueva nota",
                  "body": "Te dejé un dibujo",
                  "read": 0,
                  "created_at": "2026-04-01"
                }
              ],
              "unreadNotifications": 1
            }
        """.trimIndent()

        val me = json.decodeFromString<MeResponse>(payload)
        assertEquals(1, me.user.id)
        assertEquals(10, me.user.couple_id)
        assertEquals(1, me.user.profile_completed)
        assertEquals("Milanesa", me.user.tastes.favorite_food)
        assertEquals("Sofi", me.partner?.first_name)
        assertEquals("Siempre juntos", me.couple?.shared_info?.motto)
        assertEquals(1, me.notifications.size)
        assertEquals(0, me.notifications.first().read)
    }

    @Test
    fun dashboardEconomyCycleAndLifestyle_deserializeCleanly() {
        val dashJson = """
            {
              "days_together": 1150,
              "relationship_start": "2023-02-14",
              "motto": "Equipo",
              "balance": 150000.5,
              "month_expense": 32000.0,
              "streak_count": 12,
              "longest_streak": 20,
              "answered_today": 1,
              "pending_tasks": [{"id": 1, "title": "Comprar café", "priority": "alta"}],
              "upcoming_events": [{"id": 2, "title": "Cena", "start_datetime": "2026-04-10T21:00"}],
              "active_goals": [{"id": 3, "title": "Viaje", "goal_type": "monetary", "current_value": 500.0, "target_value": 1000.0}],
              "pending_cravings": 2,
              "next_capsule": {"title": "Aniversario", "unlock_at": "2027-02-14T00:00"},
              "week_plan": {"title": "Picnic", "category": "Cita"},
              "next_period": "2026-04-20",
              "me": {"first_name": "Franco"},
              "partner": {"first_name": "Sofi"}
            }
        """.trimIndent()
        val dash = json.decodeFromString<DashboardResponse>(dashJson)
        assertEquals(1150, dash.days_together)
        assertEquals(2, dash.pending_cravings)
        assertEquals("Picnic", dash.week_plan?.title)

        val econJson = """
            {
              "wallets": [{"id": 1, "name": "MercadoPago", "type": "billetera_virtual", "balance": 25000.0}],
              "transactions": [{"id": 9, "wallet_id": 1, "kind": "egreso", "amount": 1500.0, "category": "Comida"}],
              "recurringServices": [{"id": 4, "wallet_id": 1, "name": "Spotify", "amount": 4000.0, "day_of_month": 5, "active": 1}],
              "globalAnalytics": {"totalIncome": 50000.0, "totalExpense": 25000.0, "netBalance": 25000.0, "byCategory": [{"kind": "egreso", "category": "Comida", "total": 1500.0, "count": 1}]}
            }
        """.trimIndent()
        val econ = json.decodeFromString<EconomyResponse>(econJson)
        assertEquals(1, econ.wallets.size)
        assertEquals(1, econ.recurringServices.first().active)

        val cycleJson = """
            {
              "month": "2026-04",
              "settings": {"lastStart": "2026-04-01", "periodDays": 5, "cycleDays": 28, "contraceptive_method": "pastillas_28"},
              "projections": {"nextPeriodStart": "2026-04-29", "upcomingCycles": [{"cycleNumber": 1, "periodStart": "2026-04-29", "periodEnd": "2026-05-03"}]},
              "analysis": {"algorithmActive": true, "cyclesRecorded": 4, "regularity": "Regular"},
              "logs": [{"id": 1, "date": "2026-04-01", "intimacy": 1, "flow": "moderado", "is_period_start": 1}]
            }
        """.trimIndent()
        val cycle = json.decodeFromString<CycleResponse>(cycleJson)
        assertTrue(cycle.analysis.algorithmActive)
        assertEquals(1, cycle.logs.first().is_period_start)

        val capsuleJson = """
            {"capsules": [{"id": 1, "title": "2027", "unlock_at": "2027-01-01T00:00", "locked": true, "body": ""}]}
        """.trimIndent()
        val capsules = json.decodeFromString<CapsulesResponse>(capsuleJson)
        assertTrue(capsules.capsules.first().locked)

        val dqJson = """
            {"date": "2026-04-01", "question": {"id": 1, "question_text": "¿Qué agradeces hoy?"}, "streak_broken": false, "streak_count": 3}
        """.trimIndent()
        val dq = json.decodeFromString<DailyQuestionResponse>(dqJson)
        assertFalse(dq.streak_broken)
        assertEquals(3, dq.streak_count)
    }

    @Test
    fun calendarReminderScheduler_computesTriggerMillisForAllUnits() {
        val start = "2026-06-15T18:30"
        val base = CalendarReminderScheduler.computeReminderTriggerMillis(start, 0, "minutes")!!
        val cal = java.util.Calendar.getInstance()

        cal.timeInMillis = CalendarReminderScheduler.computeReminderTriggerMillis(start, 30, "minutes")!!
        assertEquals(base - 30L * 60_000L, cal.timeInMillis)

        cal.timeInMillis = CalendarReminderScheduler.computeReminderTriggerMillis(start, 2, "hours")!!
        assertEquals(base - 2L * 3_600_000L, cal.timeInMillis)

        cal.timeInMillis = CalendarReminderScheduler.computeReminderTriggerMillis(start, 3, "days")!!
        assertEquals(12, cal.get(java.util.Calendar.DAY_OF_MONTH))

        cal.timeInMillis = CalendarReminderScheduler.computeReminderTriggerMillis(start, 2, "weeks")!!
        assertEquals(1, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.JUNE, cal.get(java.util.Calendar.MONTH))

        cal.timeInMillis = CalendarReminderScheduler.computeReminderTriggerMillis(start, 1, "months")!!
        assertEquals(java.util.Calendar.MAY, cal.get(java.util.Calendar.MONTH))
        assertEquals(15, cal.get(java.util.Calendar.DAY_OF_MONTH))

        assertNull(CalendarReminderScheduler.computeReminderTriggerMillis("", 10, "minutes"))
        assertNull(CalendarReminderScheduler.computeReminderTriggerMillis("invalid-date", 10, "minutes"))
    }

    @Test
    fun markdownInlineAnnotated_parsesBoldItalicCodeAndLinks() {
        val annotated = com.example.hifa.franco.calegari.ui.screens.hub.buildMarkdownInlineAnnotated(
            input = "Hola **amor** *lindo* `codigo` y [web](https://hifa-proyecto.vercel.app)",
            linkColor = androidx.compose.ui.graphics.Color.Blue,
            codeBackground = androidx.compose.ui.graphics.Color.LightGray
        )
        assertEquals("Hola amor lindo codigo y web", annotated.text)
        assertTrue(annotated.spanStyles.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold })
        assertTrue(annotated.spanStyles.any { it.item.fontStyle == androidx.compose.ui.text.font.FontStyle.Italic })
        assertTrue(annotated.spanStyles.any { it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace })
        val links = annotated.getLinkAnnotations(0, annotated.text.length)
        assertEquals(1, links.size)
        val urlAnnotation = links.first().item as androidx.compose.ui.text.LinkAnnotation.Url
        assertEquals("https://hifa-proyecto.vercel.app", urlAnnotation.url)
    }

    @Test
    fun listItemRequests_doNotSerializeNullFields() {
        val togglePayload = json.encodeToString(ToggleListItemRequest.serializer(), ToggleListItemRequest(checked = true))
        assertEquals("{\"checked\":true}", togglePayload)

        val createPayload = json.encodeToString(
            CreateListItemRequest.serializer(),
            CreateListItemRequest(name = "Lavandina", price = 1200.0, quantity = "2", category = "Limpieza")
        )
        assertTrue(createPayload.contains("\"name\":\"Lavandina\""))
        assertTrue(createPayload.contains("\"category\":\"Limpieza\""))

        val editPayload = json.encodeToString(
            EditListItemRequest.serializer(),
            EditListItemRequest(name = "Café", price = 4500.0, quantity = "2", category = "Almacén")
        )
        assertFalse(editPayload.contains("\"checked\""))
        assertFalse(editPayload.contains("\"product_id\""))
        assertTrue(editPayload.contains("\"measure_value\":null"))
        assertTrue(editPayload.contains("\"name\":\"Café\""))
        assertTrue(editPayload.contains("\"category\":\"Almacén\""))

        val parsedItem = json.decodeFromString<ListItemDto>(
            """{"id":1,"list_id":2,"couple_id":3,"name":"Huevos","price":4200,"quantity":"1 maple","checked":0,"category":"Feria"}"""
        )
        assertEquals("Feria", parsedItem.category)
        val parsedLegacyItem = json.decodeFromString<ListItemDto>(
            """{"id":2,"list_id":2,"couple_id":3,"name":"Pan","price":1500,"quantity":"1","checked":1}"""
        )
        assertEquals("", parsedLegacyItem.category)
    }

    @Test
    fun productsApiResponses_deserializeCleanly() {
        val listJson = """
            {
              "products": [
                {
                  "id": 7,
                  "couple_id": 10,
                  "created_by": 1,
                  "name": "Leche Descremada 1L",
                  "description": "Marca: La Serenísima · Contenido neto: 1 L",
                  "price": 1850.5,
                  "quantity": "1 L",
                  "is_pack": false,
                  "category": "Lácteos",
                  "barcode": "7790742000105",
                  "image_url": "/uploads/leche.jpg",
                  "extra_images": ["/uploads/nutricional.jpg"],
                  "visibility": "public",
                  "ocr_raw_text": "LA SERENISIMA LECHE 1 L",
                  "can_edit": true
                }
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<ProductsResponse>(listJson)
        assertEquals(1, parsed.products.size)
        val p = parsed.products.first()
        assertEquals("Leche Descremada 1L", p.name)
        assertEquals("public", p.visibility)
        assertTrue(p.can_edit)
        assertEquals(1, p.extra_images.size)

        val scanJson = """
            {
              "ok": true,
              "ready": true,
              "provider": "gemini-vision-ocr",
              "model": "gemini-2.5-flash",
              "imagesReceived": 2,
              "extracted": {
                "name": "Yerba Mate Suave",
                "description": "Pack familiar",
                "category": "Bebidas",
                "quantity": "1 kg",
                "is_pack": true,
                "barcode": "7790387012345",
                "ocr_text": "YERBA MATE 1 KG"
              }
            }
        """.trimIndent()
        val scan = json.decodeFromString<ProductAiScanResponse>(scanJson)
        assertTrue(scan.ok)
        assertEquals("Yerba Mate Suave", scan.extracted?.name)
        assertTrue(scan.extracted?.is_pack == true)
    }

    @Test
    fun productLabelParser_parsesVlmJsonAndRawOcr() {
        val vlmOutput = """
            ```json
            {
              "nombre": "Yogur Bebible Frutilla",
              "marca": "La Serenísima",
              "contenido_neto": "900 g",
              "categoria": "Lácteos"
            }
            ```
        """.trimIndent()
        val structured = ProductLabelParser.parseStructuredJson(vlmOutput)
        assertNotNull(structured)
        assertEquals("Yogur Bebible Frutilla", structured?.nombre)
        assertEquals("La Serenísima", structured?.marca)
        assertEquals("900 g", structured?.contenido_neto)
        assertEquals("Lácteos", structured?.categoria)

        val rawOcr = """
            LA VIRGINIA
            Café Molido Clásico
            Pack 6 x 250 g
            $ 4.850,50
            INDUSTRIA ARGENTINA
        """.trimIndent()
        val ocrParsed = ProductLabelParser.parseFromRawOcr(rawOcr)
        assertEquals("LA VIRGINIA", ocrParsed.structured.marca)
        assertTrue(ocrParsed.structured.nombre.contains("Café Molido", ignoreCase = true))
        assertEquals("6 x 250 g", ocrParsed.structured.contenido_neto)
        assertEquals("Bebidas", ocrParsed.structured.categoria)
        assertTrue(ocrParsed.isPack)
        assertEquals(4850.5, ocrParsed.detectedPrice ?: 0.0, 0.01)
    }

    @Test
    fun openFoodFactsClient_parsesProductResponse() {
        val offJson = """
            {
              "status": 1,
              "product": {
                "product_name_es": "Galletitas Chocolinas",
                "brands": "Bagley, Arcor",
                "quantity": "250 g",
                "categories": "Snacks, Galletitas dulces",
                "image_front_url": "https://images.openfoodfacts.org/chocolinas.jpg"
              }
            }
        """.trimIndent()
        val match = OpenFoodFactsClient.parseResponse(offJson, "7790040123456")
        assertNotNull(match)
        assertEquals("Galletitas Chocolinas", match?.structured?.nombre)
        assertEquals("Bagley", match?.structured?.marca)
        assertEquals("250 g", match?.structured?.contenido_neto)
        assertEquals("Panadería / Snacks", match?.structured?.categoria)
        assertEquals("https://images.openfoodfacts.org/chocolinas.jpg", match?.imageUrl)
    }

    @Test
    fun productLabelParser_supportsFrutasYVerdurasAndQuickSections() {
        assertEquals("Frutas y verduras", ProductLabelParser.DEFAULT_CATEGORIES.first())
        assertTrue(ProductLabelParser.QUICK_PRODUCT_SECTIONS.contains("Frutas y verduras"))
        assertEquals("Frutas y verduras", ProductLabelParser.mapToHifaCategory("Manzana Roja Seleccionada"))
        assertEquals("Frutas y verduras", ProductLabelParser.mapToHifaCategory("Papa Negra Lavada 1 kg"))
        assertEquals("Carnicería", ProductLabelParser.mapToHifaCategory("Asado de tira"))

        assertTrue(ProductLabelParser.matchesCategoryFilter("Frutas y verduras", "Frutas y verduras"))
        assertTrue(ProductLabelParser.matchesCategoryFilter("Feria", "Frutas y verduras"))
        assertTrue(ProductLabelParser.matchesCategoryFilter("Verdulería", "Frutas y verduras"))
        assertTrue(ProductLabelParser.matchesCategoryFilter("Carnicería / Verdulería", "Frutas y verduras"))
        assertFalse(ProductLabelParser.matchesCategoryFilter("Lácteos", "Frutas y verduras"))
    }

    @Test
    fun productLabelParser_separatesShortNameFromDescriptionForIndependentScans() {
        // Caso 1: Nombre en Title Case sin marca separada + frase descriptiva debajo
        val milkCandidates = listOf(
            OcrLineCandidate(text = "Leche Entera", heightPx = 78, isFrontImage = true),
            OcrLineCandidate(text = "Larga vida fortificada con vitaminas A y D", heightPx = 28, isFrontImage = true),
            OcrLineCandidate(text = "Cont. Neto 1 L", heightPx = 24, isFrontImage = true),
            OcrLineCandidate(text = "INFORMACIÓN NUTRICIONAL", heightPx = 26, isFrontImage = false),
            OcrLineCandidate(text = "Valor energético 120 kcal por porción", heightPx = 20, isFrontImage = false),
            OcrLineCandidate(text = "Elaborado por Establecimiento Lácteo S.A.", heightPx = 18, isFrontImage = false)
        )
        val milkParsed = ProductLabelParser.parseFromOcrCandidates(milkCandidates)
        assertEquals("Leche Entera", milkParsed.structured.nombre)
        assertEquals("", milkParsed.structured.marca)
        assertEquals("1 L", milkParsed.structured.contenido_neto)
        assertEquals("Lácteos", milkParsed.structured.categoria)

        val milkDesc = ProductLabelParser.buildProductDescription(
            milkParsed.structured,
            milkParsed.extraDescriptionNotes
        )
        assertFalse(milkDesc.equals(milkParsed.structured.nombre, ignoreCase = true))
        assertTrue(milkDesc.contains("1 L"))

        // Caso 2: Foto trasera con mucha descripción / octógonos + foto frontal con marca y nombre grande
        val soyCandidates = listOf(
            OcrLineCandidate(text = "ADES", heightPx = 64, isFrontImage = true),
            OcrLineCandidate(text = "Alimento de Soja", heightPx = 72, isFrontImage = true),
            OcrLineCandidate(text = "Sabor Manzana", heightPx = 44, isFrontImage = true),
            OcrLineCandidate(text = "Sin azúcares agregados", heightPx = 26, isFrontImage = true),
            OcrLineCandidate(text = "EXCESO EN AZÚCARES", heightPx = 40, isFrontImage = false),
            OcrLineCandidate(text = "Ingredientes: agua, jugo de manzana, proteína de soja", heightPx = 20, isFrontImage = false),
            OcrLineCandidate(text = "1 L", heightPx = 30, isFrontImage = false)
        )
        val soyParsed = ProductLabelParser.parseFromOcrCandidates(soyCandidates)
        assertEquals("ADES", soyParsed.structured.marca)
        assertEquals("Alimento de Soja", soyParsed.structured.nombre)
        assertEquals("1 L", soyParsed.structured.contenido_neto)

        val soyDesc = ProductLabelParser.buildProductDescription(
            soyParsed.structured,
            soyParsed.extraDescriptionNotes
        )
        assertTrue(soyDesc.contains("Marca: ADES"))
        assertTrue(soyDesc.contains("Sabor Manzana"))
        assertTrue(soyDesc.contains("Contenido neto: 1 L"))
        assertFalse(soyDesc.contains("EXCESO EN"))
        assertFalse(soyDesc.contains("Ingredientes"))
    }

    @Test
    fun globalEconomyAndStoreLocation_deserializeAndSerializeCleanly() {
        val ecoJson = """
            {
              "ok": true,
              "summary": {
                "totalProducts": 12,
                "publicCount": 9,
                "privateCount": 3,
                "avgPrice": 2150.5,
                "minPrice": 800.0,
                "maxPrice": 5200.0,
                "storesCount": 2,
                "categoriesCount": 4
              },
              "categories": ["Frutas y verduras", "Almacén"],
              "stores": ["Carrefour", "Feria"],
              "storesSummary": [
                {"store_location": "Feria", "count": 4, "avgPrice": 1350.0, "minPrice": 800.0}
              ],
              "cheapestComparisons": [
                {
                  "key": "nm:tomate perita",
                  "name": "Tomate Perita",
                  "barcode": "",
                  "category": "Frutas y verduras",
                  "cheapestStore": "Feria",
                  "cheapestPrice": 1200.0,
                  "highestStore": "Carrefour",
                  "highestPrice": 1800.0,
                  "savingsAmount": 600.0,
                  "offersCount": 2,
                  "offers": [
                    {"id": 10, "store_location": "Feria", "price": 1200.0, "quantity": "1 kg"}
                  ]
                }
              ],
              "totalFiltered": 1,
              "limit": 40,
              "offset": 0,
              "items": [
                {
                  "id": 11,
                  "couple_id": 0,
                  "name": "Tomate Perita",
                  "price": 1800.0,
                  "quantity": "1 kg",
                  "category": "Frutas y verduras",
                  "store_location": "Carrefour",
                  "visibility": "public",
                  "cheapest_store": "Feria",
                  "cheapest_price": 1200.0
                }
              ]
            }
        """.trimIndent()

        val eco = json.decodeFromString<GlobalEconomyResponse>(ecoJson)
        assertTrue(eco.ok)
        assertEquals(12, eco.summary.totalProducts)
        assertEquals("Feria", eco.cheapestComparisons.first().cheapestStore)
        assertEquals(600.0, eco.cheapestComparisons.first().savingsAmount, 0.01)
        assertEquals("Carrefour", eco.items.first().store_location)
        assertEquals("Feria", eco.items.first().cheapest_store)
        assertEquals(1200.0, eco.items.first().cheapest_price, 0.01)

        val upsertJson = json.encodeToString(
            ProductUpsertRequest.serializer(),
            ProductUpsertRequest(name = "Tomate Perita", store_location = "Feria", category = "Frutas y verduras")
        )
        assertTrue(upsertJson.contains("\"store_location\":\"Feria\""))

        val unlinkEdit = json.encodeToString(
            EditListItemRequest.serializer(),
            EditListItemRequest(name = "Tomate", price = 1200.0, quantity = "1 kg", product_id = 0)
        )
        assertTrue(unlinkEdit.contains("\"product_id\":0"))
    }

    @Test
    fun receiptScanModels_deserializeCommitAndMergeBatchesCleanly() {
        val scanJson = """
            {
              "ok": true,
              "provider": "gemini-vision-receipt",
              "imagesReceived": 2,
              "store": {
                "name": "Tadicor Las Heras",
                "address": "Manuel Saez s/n",
                "cuit": "30-69847147-2",
                "date": "2026-12-06",
                "time": "13:22",
                "total": 51925.0
              },
              "items": [
                {
                  "index": 0,
                  "sku": "2120978",
                  "rawName": "BUD.PA.CH.CCH160",
                  "name": "Budín Chips Chocolate Pamela",
                  "brand": "PAMELA",
                  "quantity": "160g",
                  "isPack": false,
                  "receiptUnits": 2,
                  "unitPrice": 1299.0,
                  "lineTotal": 2598.0,
                  "category": "Panadería / Snacks",
                  "photoIndex": 0,
                  "matchStatus": "new",
                  "matchedProduct": null,
                  "commitAction": "create",
                  "included": true
                },
                {
                  "index": 1,
                  "sku": "3420063",
                  "rawName": "LACTAL VENEZX600",
                  "name": "Pan Lactal Veneziana",
                  "brand": "",
                  "quantity": "600g",
                  "isPack": false,
                  "receiptUnits": 1,
                  "unitPrice": 3190.0,
                  "lineTotal": 3190.0,
                  "category": "Panadería / Snacks",
                  "photoIndex": 1,
                  "matchStatus": "existing_price_diff",
                  "matchedProduct": {
                    "id": 42,
                    "name": "Pan Lactal Veneziana",
                    "price": 2950.0,
                    "category": "Panadería / Snacks",
                    "store_location": "Tadicor",
                    "visibility": "private",
                    "can_edit": true
                  },
                  "commitAction": "update_price",
                  "included": true
                }
              ],
              "summary": {
                "totalItems": 2,
                "newCount": 1,
                "priceDiffCount": 1,
                "samePriceCount": 0,
                "estimatedTicketTotal": 5788.0
              }
            }
        """.trimIndent()

        val batch1 = json.decodeFromString<ScanReceiptResponse>(scanJson)
        assertTrue(batch1.ok)
        assertEquals("Tadicor Las Heras", batch1.store.name)
        assertEquals(2, batch1.items.size)
        assertEquals(1299.0, batch1.items[0].unitPrice, 0.01)
        assertEquals(2598.0, batch1.items[0].lineTotal, 0.01)
        assertEquals(42, batch1.items[1].matchedProduct?.id)

        // Simular un 2º lote con 1 línea solapada al inicio (SKU 3420063) + 1 ítem nuevo
        val batch2 = ScanReceiptResponse(
            ok = true,
            provider = "gemini-vision-receipt",
            imagesReceived = 2,
            store = ReceiptStoreDto(total = 51925.0),
            items = listOf(
                batch1.items[1].copy(index = 0, photoIndex = 4),
                ReceiptScannedItemDto(
                    index = 1,
                    sku = "7790895000997",
                    rawName = "COCA COLA 2250",
                    name = "Coca Cola 2.25L",
                    quantity = "2.25L",
                    receiptUnits = 1.0,
                    unitPrice = 3400.0,
                    lineTotal = 3400.0,
                    category = "Bebidas",
                    photoIndex = 5,
                    matchStatus = "new",
                    commitAction = "create",
                    included = true
                )
            )
        )

        val merged = ReceiptScanHelper.mergeBatchResponses(listOf(batch1, batch2))
        assertEquals(4, merged.imagesReceived)
        assertEquals(3, merged.items.size)
        assertEquals("Tadicor Las Heras", merged.store.name)
        assertEquals(2, merged.summary.newCount)
        assertEquals(1, merged.summary.priceDiffCount)
        assertEquals(9188.0, merged.summary.estimatedTicketTotal, 0.01)

        val commitReq = ReceiptScanHelper.buildCommitRequest(
            storeLocation = "Tadicor Las Heras",
            defaultVisibility = "private",
            items = merged.items
        )
        val commitJson = json.encodeToString(CommitReceiptRequest.serializer(), commitReq)
        assertTrue(commitJson.contains("\"storeLocation\":\"Tadicor Las Heras\""))
        assertTrue(commitJson.contains("\"matchedProductId\":42"))
        assertFalse("matchedProductId null no debe serializarse", commitJson.contains("\"matchedProductId\":null"))
    }

    @Test
    fun receiptSocOptimizer_tunesQualcommMediaTekAndUnisocCorrectly() {
        assertEquals(SocVendor.QUALCOMM, ReceiptSocOptimizer.classifyVendor("Qualcomm SM8550 qcom"))
        assertEquals(SocVendor.MEDIATEK, ReceiptSocOptimizer.classifyVendor("MediaTek MT6893 Dimensity"))
        assertEquals(SocVendor.UNISOC, ReceiptSocOptimizer.classifyVendor("Unisoc T616 ums9230"))

        val qcomTuning = ReceiptSocOptimizer.tuningFor(
            SocHardwareProfile(
                vendor = SocVendor.QUALCOMM,
                socLabel = "Qualcomm SM8550",
                cpuCores = 8,
                totalRamMb = 8192,
                isLowRam = false,
                isHighTier = true
            )
        )
        assertTrue(qcomTuning.ocrConcurrency >= 3)
        assertTrue(qcomTuning.allowOnDeviceVlm)

        val mtkEcoTuning = ReceiptSocOptimizer.tuningFor(
            SocHardwareProfile(
                vendor = SocVendor.MEDIATEK,
                socLabel = "MediaTek Helio G35",
                cpuCores = 8,
                totalRamMb = 3072,
                isLowRam = false,
                isHighTier = false
            )
        )
        assertEquals(1, mtkEcoTuning.ocrConcurrency)
        assertTrue(mtkEcoTuning.eagerRecycleAfterOcr)
        assertFalse(mtkEcoTuning.allowOnDeviceVlm)

        val unisocTuning = ReceiptSocOptimizer.tuningFor(
            SocHardwareProfile(
                vendor = SocVendor.UNISOC,
                socLabel = "Unisoc Tiger T612",
                cpuCores = 8,
                totalRamMb = 4096,
                isLowRam = false,
                isHighTier = true
            )
        )
        assertEquals(2, unisocTuning.ocrConcurrency)
        assertTrue(unisocTuning.useContrastLut)
        assertTrue(unisocTuning.eagerRecycleAfterOcr)
        assertFalse("Unisoc debe omitir VLM AICore IPC", unisocTuning.allowOnDeviceVlm)
    }

    @Test
    fun localReceiptParser_handlesColumnsCencosudWeighedDiscountsAndCatalogMatch() {
        // Reconstrucción de columnas ML Kit izquierda/derecha en misma fila Y
        val reconstructed = LocalReceiptParser.reconstructLinesFromOcr(
            listOf(
                OcrBoxLine("2120978 BUD.PA.CH.CCH160", left = 20, top = 100, right = 420, bottom = 132),
                OcrBoxLine("2598.00", left = 650, top = 103, right = 790, bottom = 133),
                OcrBoxLine("PAMELA 2x1299.00x UN", left = 22, top = 150, right = 450, bottom = 180)
            )
        )
        assertEquals(2, reconstructed.size)
        val tadicorParsed = LocalReceiptParser.parseReceiptTextLocal(reconstructed.joinToString("\n"))
        assertEquals(1, tadicorParsed.items.size)
        assertEquals(1299.0, tadicorParsed.items.first().unitPrice, 0.01)
        assertEquals(2.0, tadicorParsed.items.first().receiptUnits, 0.01)
        assertEquals("PAMELA", tadicorParsed.items.first().brand)

        // Ticket Cencosud Vea con pesables, descuentos y pie fiscal en 2 fotos partidas
        val veaP1 = LocalReceiptParser.parseReceiptTextLocal(
            """
            VEA 26 PALMARES OPEN
            MALL
            10/12/2026 13:25:32   NRO.COMP: 13671-00066383
            FACTURA B
            Lechuga Repollada S/E 1 Kg (10.50)
            0,814x1,490.00 / 91201                        1,212.86
            ANSES                                          -121.28
            Alfajor COFLER BLOCK X40g PAQ 40 gr. (21.00)
            """.trimIndent(),
            photoIndex = 0
        )
        val veaP2 = LocalReceiptParser.parseReceiptTextLocal(
            """
            2x1,490.00 / 7790040143654                    2,980.00
            2do al 80% BONOBON                           -1,192.00
            SUBTOTAL SIN DESCUENTOS                      16,457.64
            TOTAL                                        13,917.88
            CENCOSUD MASTERCARD                          13,917.88
            """.trimIndent(),
            photoIndex = 1
        )

        val merged = LocalReceiptParser.mergePages(listOf(veaP1, veaP2))
        assertEquals("Vea 26 Palmares Open Mall", merged.store.name)
        assertEquals("2026-12-10", merged.store.date)
        assertEquals("13:25", merged.store.time)
        assertEquals(13917.88, merged.store.total, 0.01)
        assertEquals(2, merged.items.size)

        val lechuga = merged.items[0]
        assertEquals("kg", lechuga.unitMeasure)
        assertEquals("1 kg", lechuga.quantity)
        assertEquals(0.814, lechuga.receiptUnits, 0.001)
        assertEquals(1490.0, lechuga.unitPrice, 0.01)
        assertEquals(121.28, lechuga.discountAmount, 0.01)
        assertEquals("Frutas y verduras", lechuga.category)

        val cofler = merged.items[1]
        assertEquals("7790040143654", cofler.sku)
        assertEquals(1490.0, cofler.unitPrice, 0.01)
        assertEquals(1192.0, cofler.discountAmount, 0.01)
        assertEquals(894.0, cofler.discountedUnitPrice, 0.01)
        assertEquals("40g", cofler.quantity)

        val matched = LocalReceiptParser.matchWithCatalog(
            merged.items,
            catalogProducts = listOf(
                ProductDto(
                    id = 99,
                    name = "Alfajor Cofler Block 40g",
                    price = 1350.0,
                    barcode = "7790040143654",
                    store_location = "Vea",
                    can_edit = true
                )
            )
        )
        assertEquals("new", matched[0].matchStatus)
        assertEquals("existing_price_diff", matched[1].matchStatus)
        assertEquals("update_price", matched[1].commitAction)
        assertEquals(99, matched[1].matchedProduct?.id)
    }

    @Test
    fun localReceiptParser_filtersLowConfidenceAndAvoidsSubstringCategoryFalsePositives() {
        // Ignora ruido con confianza < 0.15, conserva cajas con confianza desconocida (-1f)
        // y respeta espacios simples vs separación amplia de columna
        val lines = LocalReceiptParser.reconstructLinesFromOcr(
            listOf(
                OcrBoxLine("ruido", left = 5, top = 100, right = 40, bottom = 120, confidence = 0.08f),
                OcrBoxLine("2120978", left = 20, top = 100, right = 100, bottom = 124, confidence = 0.96f),
                OcrBoxLine("BUD.PA.CH.CCH160", left = 108, top = 101, right = 340, bottom = 125, confidence = -1f),
                OcrBoxLine("2598.00", left = 520, top = 102, right = 630, bottom = 126, confidence = 0.98f)
            )
        )
        assertEquals(1, lines.size)
        assertEquals("2120978 BUD.PA.CH.CCH160   2598.00", lines.first())

        // Límites de palabra en categorías: no confundir "pan" en "Empanada", "sal" en "Salsa" ni "uva" en "Nueva"
        assertEquals("General", LocalReceiptParser.inferCategoryFromName("Empanada Criolla"))
        assertEquals("Almacén", LocalReceiptParser.inferCategoryFromName("Té Verde 20 Saquitos"))
        assertEquals("Frutas y verduras", LocalReceiptParser.inferCategoryFromName("Papa Negra Lavada"))
        assertEquals("Almacén", LocalReceiptParser.inferCategoryFromName("Salsa Nueva 500g"))

        val hybridReq = ScanReceiptRequest(
            ocrEngine = "mlkit-android-qualcomm",
            storeHint = "Vea",
            useAiRefinement = true,
            ocrPages = listOf(
                OcrPagePayloadDto(
                    photoIndex = 0,
                    lines = listOf(
                        OcrLineBoxDto(
                            text = "2120978 BUD.PA.CH.CCH160",
                            bbox = listOf(20.0, 100.0, 340.0, 125.0),
                            confidence = 0.96
                        )
                    )
                )
            )
        )
        val hybridJson = json.encodeToString(ScanReceiptRequest.serializer(), hybridReq)
        assertTrue(hybridJson.contains("\"ocrPages\""))
        assertTrue(hybridJson.contains("\"useAiRefinement\":true"))
        assertTrue(hybridJson.contains("\"ocrEngine\":\"mlkit-android-qualcomm\""))
    }

    @Test
    fun measureHelper_normalizesParsesFormatsAndResolvesEffectiveMeasures() {
        assertEquals("g", MeasureHelper.normalizeMeasureUnit("grs."))
        assertEquals("kg", MeasureHelper.normalizeMeasureUnit("Kilos"))
        assertEquals("L", MeasureHelper.normalizeMeasureUnit("lts."))
        assertEquals("ml", MeasureHelper.normalizeMeasureUnit("ML"))
        assertEquals("un", MeasureHelper.normalizeMeasureUnit("unidades"))
        assertEquals("", MeasureHelper.normalizeMeasureUnit("botellas"))

        val commaDecimal = MeasureHelper.normalizeMeasure("1,500", "litros")
        assertEquals(1.5, commaDecimal.value ?: 0.0, 0.0001)
        assertEquals("L", commaDecimal.unit)

        val emptyValueClearsUnit = MeasureHelper.normalizeMeasure("", "kg")
        assertNull(emptyValueClearsUnit.value)
        assertEquals("", emptyValueClearsUnit.unit)

        val parsed = MeasureHelper.parseMeasureString("Leche 900 gr.")
        assertEquals(900.0, parsed.value ?: 0.0, 0.001)
        assertEquals("g", parsed.unit)
        assertEquals("900 g", MeasureHelper.formatMeasureLabel(parsed.value, parsed.unit))
        assertEquals("1.5 L", MeasureHelper.formatMeasureLabel(1.5, "L"))
        assertEquals("", MeasureHelper.formatMeasureLabel(null, "g"))

        val itemWithOwnMeasure = ListItemDto(
            id = 1,
            name = "Azúcar",
            measure_value = 500.0,
            measure_unit = "g",
            product_measure_value = 1.0,
            product_measure_unit = "kg"
        )
        assertEquals("500 g", itemWithOwnMeasure.effectiveMeasureLabel())

        val itemInheritingProductMeasure = ListItemDto(
            id = 2,
            name = "Azúcar",
            measure_value = null,
            measure_unit = "",
            product_measure_value = 1.0,
            product_measure_unit = "kg"
        )
        assertEquals("1 kg", itemInheritingProductMeasure.effectiveMeasureLabel())

        val prod = ProductDto(id = 10, name = "Aceite", measure_value = 900.0, measure_unit = "ml")
        assertEquals("900 ml", prod.measureLabel())
        val ecoProd = GlobalEconomyProductDto(id = 11, name = "Yerba", measure_value = 1.0, measure_unit = "kg")
        assertEquals("1 kg", ecoProd.measureLabel())
    }

    @Test
    fun localReceiptParserAndCommitRequest_extractAndPropagateMeasureFields() {
        val packInfo = LocalReceiptParser.extractQuantityInfoFromReceiptName("ACTIMEL X 6 UN")
        assertTrue(packInfo.isPack)
        assertEquals(6.0, packInfo.measureValue ?: 0.0, 0.01)
        assertEquals("un", packInfo.measureUnit)

        val literInfo = LocalReceiptParser.extractQuantityInfoFromReceiptName("COCA COLA 2500L")
        assertEquals(2.5, literInfo.measureValue ?: 0.0, 0.01)
        assertEquals("L", literInfo.measureUnit)

        val gramInfo = LocalReceiptParser.extractQuantityInfoFromReceiptName("BUD.PA.CH.CCH 160")
        assertEquals(160.0, gramInfo.measureValue ?: 0.0, 0.01)
        assertEquals("g", gramInfo.measureUnit)

        val catalogMatch = LocalReceiptParser.matchWithCatalog(
            items = listOf(
                ReceiptScannedItemDto(
                    index = 0,
                    sku = "7790001112223",
                    name = "Yerba Taragüi",
                    quantity = "1",
                    measureValue = null,
                    measureUnit = "",
                    unitPrice = 4200.0
                )
            ),
            catalogProducts = listOf(
                ProductDto(
                    id = 55,
                    name = "Yerba Taragüi 1kg",
                    price = 3900.0,
                    barcode = "7790001112223",
                    measure_value = 1.0,
                    measure_unit = "kg",
                    can_edit = true
                )
            )
        )
        assertEquals(1.0, catalogMatch.first().measureValue ?: 0.0, 0.01)
        assertEquals("kg", catalogMatch.first().measureUnit)

        val commitReq = ReceiptScanHelper.buildCommitRequest(
            storeLocation = "Vea",
            defaultVisibility = "private",
            items = listOf(
                ReceiptScannedItemDto(
                    index = 0,
                    name = "Arroz Gallo",
                    quantity = "2",
                    measureValue = 500.0,
                    measureUnit = "g",
                    unitPrice = 1500.0,
                    included = true,
                    commitAction = "create"
                ),
                ReceiptScannedItemDto(
                    index = 1,
                    name = "Gaseosa Cola",
                    quantity = "2.25 L",
                    measureValue = null,
                    measureUnit = "",
                    unitPrice = 3200.0,
                    included = true,
                    commitAction = "create"
                )
            )
        )
        assertEquals(500.0, commitReq.items[0].measureValue ?: 0.0, 0.01)
        assertEquals("g", commitReq.items[0].measureUnit)
        assertEquals(2.25, commitReq.items[1].measureValue ?: 0.0, 0.01)
        assertEquals("L", commitReq.items[1].measureUnit)
    }

    @Test
    fun exportListToProductsAndConvertModels_serializeAndDeserializeCleanly() {
        val exportReq = ExportListToProductsRequest(
            storeLocation = "Carrefour",
            defaultVisibility = "private",
            defaultCategory = "Almacén",
            linkItems = true,
            items = listOf(
                ExportListProductItemRequest(
                    included = true,
                    itemId = 101,
                    name = "Fideos Matarazzo",
                    price = 1450.0,
                    quantity = "2",
                    measure_value = 500.0,
                    measure_unit = "g",
                    is_pack = false,
                    category = "Almacén",
                    storeLocation = "Carrefour"
                ),
                ExportListProductItemRequest(
                    included = true,
                    itemId = null,
                    name = "Pan Casero",
                    price = 2100.0,
                    quantity = "1",
                    measure_value = null,
                    measure_unit = "",
                    visibility = null
                )
            )
        )
        val encoded = json.encodeToString(ExportListToProductsRequest.serializer(), exportReq)
        assertTrue(encoded.contains("\"itemId\":101"))
        assertTrue(encoded.contains("\"measure_value\":500.0"))
        assertTrue(encoded.contains("\"measure_unit\":\"g\""))
        assertFalse("itemId null debe omitirse", encoded.contains("\"itemId\":null"))
        assertFalse("visibility null debe omitirse", encoded.contains("\"visibility\":null"))

        val responseJson = """
            {
              "ok": true,
              "exportedCount": 2,
              "linkedCount": 1,
              "products": [
                {
                  "id": 500,
                  "name": "Fideos Matarazzo",
                  "price": 1450.0,
                  "quantity": "2",
                  "measure_value": 500,
                  "measure_unit": "g",
                  "category": "Almacén",
                  "store_location": "Carrefour",
                  "can_edit": true
                }
              ],
              "listItems": [
                {
                  "id": 101,
                  "list_id": 8,
                  "name": "Fideos Matarazzo",
                  "price": 1450.0,
                  "quantity": "2",
                  "measure_value": 500,
                  "measure_unit": "g",
                  "product_id": 500
                }
              ],
              "listTotals": { "totalPrice": 5000.0, "checkedPrice": 1450.0 }
            }
        """.trimIndent()
        val parsedResp = json.decodeFromString<ExportListToProductsResponse>(responseJson)
        assertTrue(parsedResp.ok)
        assertEquals(2, parsedResp.exportedCount)
        assertEquals(1, parsedResp.linkedCount)
        assertEquals("500 g", parsedResp.products.first().measureLabel())
        assertEquals(500, parsedResp.listItems.first().product_id)
        assertEquals(5000.0, parsedResp.listTotals?.totalPrice ?: 0.0, 0.01)

        val convertJson = """
            {
              "ok": true,
              "product": { "id": 501, "name": "Pan", "measure_value": 1, "measure_unit": "kg", "can_edit": true },
              "item": { "id": 102, "name": "Pan", "product_id": 501, "measure_value": 1, "measure_unit": "kg" },
              "listTotals": { "totalPrice": 6000.0, "checkedPrice": 1450.0 }
            }
        """.trimIndent()
        val parsedConvert = json.decodeFromString<ConvertListItemToProductResponse>(convertJson)
        assertEquals(501, parsedConvert.product?.id)
        assertEquals("1 kg", parsedConvert.item?.effectiveMeasureLabel())
    }

    @Test
    fun cycleUpdates_supportDoublePillAndCalibrationBannerVisibility() {
        val cycleJson = """
            {
              "month": "2026-12",
              "settings": {
                "lastStart": "2026-12-01",
                "periodDays": 5,
                "cycleDays": 28,
                "contraceptive_method": "pastillas_28",
                "showCalibrationBanner": false
              },
              "analysis": { "algorithmActive": false, "cyclesRecorded": 1, "regularity": "Aprendiendo" },
              "logs": [
                { "id": 10, "date": "2026-12-11", "contraceptive": "doble", "flow": "ninguno", "intimacy": 0 }
              ]
            }
        """.trimIndent()
        val cycle = json.decodeFromString<CycleResponse>(cycleJson)
        assertFalse(cycle.settings.showCalibrationBanner)
        assertEquals("doble", cycle.logs.first().contraceptive)

        val defaultBanner = json.decodeFromString<CycleSettingsDto>("""{"cycleDays": 28}""")
        assertTrue(defaultBanner.showCalibrationBanner)

        val bannerPayload = json.encodeToString(
            CycleCalibrationBannerRequest.serializer(),
            CycleCalibrationBannerRequest(showCalibrationBanner = false)
        )
        assertEquals("{\"showCalibrationBanner\":false}", bannerPayload)

        val doubleLogPayload = json.encodeToString(
            CycleLogRequest.serializer(),
            CycleLogRequest(date = "2026-12-11", contraceptive = "doble")
        )
        assertTrue(doubleLogPayload.contains("\"contraceptive\":\"doble\""))
    }

    @Test
    fun widgetSnapshotHelpers_computeDaysPeriodCountdownAndLabels() {
        val today = LocalDate.of(2026, 12, 11)
        assertEquals(
            1031,
            WidgetSnapshotHelpers.computeDaysTogether("2024-02-14", fallbackDays = 0, today = today)
        )
        assertEquals(
            120,
            WidgetSnapshotHelpers.computeDaysTogether("", fallbackDays = 120, today = today)
        )
        assertEquals(
            "En período (día 2)",
            WidgetSnapshotHelpers.computePeriodCountdown("2026-12-10", "2026-12-14", today = today)
        )
        assertEquals(
            "En período (día 1)",
            WidgetSnapshotHelpers.computePeriodCountdown("2026-12-11", "2026-12-15", today = today)
        )
        assertEquals(
            "Inicia hoy",
            WidgetSnapshotHelpers.computePeriodCountdown("2026-12-11", "", today = today)
        )
        assertEquals(
            "En 4 días",
            WidgetSnapshotHelpers.computePeriodCountdown("2026-12-15", "2026-12-19", today = today)
        )
        assertEquals("Pastilla doble (×2)", WidgetSnapshotHelpers.formatContraceptiveLabel("doble"))
        assertEquals("Tomada ✓", WidgetSnapshotHelpers.formatContraceptiveLabel("tomado"))
        assertEquals("11/12 14:30", WidgetSnapshotHelpers.formatNotitaTimestamp("2026-12-11T14:30:00Z"))
    }

    @Test
    fun shortcutRouter_mapsRoutesToActionsCorrectly() {
        assertEquals(
            HifaShortcutRouter.ACTION_OPEN_CYCLE,
            HifaShortcutRouter.actionForRoute(HifaShortcutRouter.ROUTE_CYCLE)
        )
        assertEquals(
            HifaShortcutRouter.ACTION_OPEN_NOTITAS,
            HifaShortcutRouter.actionForRoute(HifaShortcutRouter.ROUTE_NOTITAS)
        )
        assertEquals(
            HifaShortcutRouter.ACTION_OPEN_DAYS,
            HifaShortcutRouter.actionForRoute(HifaShortcutRouter.ROUTE_DASHBOARD)
        )
    }

    @Test
    fun appUpdateVersionHelper_comparesVersionsAndParsesGitHubReleases() {
        assertTrue(AppUpdateVersionHelper.isNewerVersion("v1.0.1", "1.0"))
        assertTrue(AppUpdateVersionHelper.isNewerVersion("v1.2.0", "1.0"))
        assertTrue(AppUpdateVersionHelper.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(AppUpdateVersionHelper.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(AppUpdateVersionHelper.isNewerVersion("v0.9.9", "1.0"))
        assertTrue(AppUpdateVersionHelper.isNewerVersion("v1.1.0-rc1", "1.0"))

        val preferred = AppUpdateVersionHelper.pickApkAsset(
            listOf(
                GitHubReleaseAssetDto("HIfa-Couple-App-v1.1.0-mapping.txt", "https://example.com/map.txt", 1000L),
                GitHubReleaseAssetDto("app-debug.apk", "https://example.com/debug.apk", 5000L),
                GitHubReleaseAssetDto("HIfa-Couple-App-v1.1.0.apk", "https://example.com/release.apk", 18_500_000L)
            )
        )
        assertEquals("HIfa-Couple-App-v1.1.0.apk", preferred?.name)
        assertEquals("https://example.com/release.apk", preferred?.browser_download_url)

        val releaseJson = """
            {
              "tag_name": "v1.1.0",
              "name": "HIfa Couple App v1.1.0",
              "body": "- Widgets y accesos directos\n- Actualizador automático",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/FrancoCalegari/HIfa-Couple-App/releases/tag/v1.1.0",
              "published_at": "2026-12-12T00:00:00Z",
              "assets": [
                {
                  "name": "HIfa-Couple-App-v1.1.0.apk",
                  "browser_download_url": "https://github.com/FrancoCalegari/HIfa-Couple-App/releases/download/v1.1.0/HIfa-Couple-App-v1.1.0.apk",
                  "size": 19398656,
                  "content_type": "application/vnd.android.package-archive"
                }
              ]
            }
        """.trimIndent()

        val update = AppUpdateVersionHelper.parseSingleRelease(releaseJson, currentVersionName = "1.0")
        assertNotNull(update)
        assertEquals("v1.1.0", update?.tagName)
        assertEquals("1.1.0", update?.versionName)
        assertEquals("18.5 MB", AppUpdateVersionHelper.formatBytes(update?.assetSizeBytes ?: 0L))

        assertNull(AppUpdateVersionHelper.parseSingleRelease(releaseJson, currentVersionName = "1.1.0"))
    }

    @Test
    fun appUpdateVersionHelper_parsesBackendVersionForceUpdateAndSha256() {
        val sampleSha = "a".repeat(64)
        val backendJson = """
            {
              "ok": true,
              "channel": "stable",
              "updateAvailable": true,
              "forceUpdate": false,
              "repositoryUrl": "https://github.com/FrancoCalegari/HIfa-Couple-App",
              "downloadEndpoint": "https://hifa-proyecto.vercel.app/api/v1/mobile/releases/latest/download",
              "latest": {
                "versionCode": 10200,
                "versionName": "1.2.0",
                "minSupportedVersionCode": 10106,
                "mandatory": false,
                "changelog": "- Dado del Kamasutra\n- OTA con verificación SHA-256",
                "apkUrl": "https://github.com/FrancoCalegari/HIfa-Couple-App/releases/download/v1.2.0/HIfa-Couple-App-v1.2.0.apk",
                "fileName": "HIfa-Couple-App-v1.2.0.apk",
                "sha256": "${sampleSha.uppercase()}",
                "sizeBytes": 21500000,
                "publishedAt": "2026-12-14T12:00:00Z",
                "source": "github_release"
              }
            }
        """.trimIndent()

        // Client older than minSupportedVersionCode -> forceUpdate must become true
        val forcedOutcome = AppUpdateVersionHelper.parseBackendVersionResponse(
            rawJson = backendJson,
            currentVersionName = "1.1.5",
            currentVersionCode = 10105
        )
        assertNotNull(forcedOutcome?.update)
        assertEquals("v1.2.0", forcedOutcome?.update?.tagName)
        assertEquals(sampleSha, forcedOutcome?.update?.sha256)
        assertTrue(forcedOutcome?.update?.forceUpdate == true)

        // Client at minSupportedVersionCode -> optional update
        val optionalOutcome = AppUpdateVersionHelper.parseBackendVersionResponse(
            rawJson = backendJson,
            currentVersionName = "1.1.6",
            currentVersionCode = 10106
        )
        assertNotNull(optionalOutcome?.update)
        assertFalse(optionalOutcome?.update?.forceUpdate == true)

        // Client already on 1.2.0 -> no update
        val upToDate = AppUpdateVersionHelper.parseBackendVersionResponse(
            rawJson = backendJson,
            currentVersionName = "1.2.0",
            currentVersionCode = 10200
        )
        assertNotNull(upToDate)
        assertNull(upToDate?.update)
        assertEquals("1.2.0", upToDate?.latestKnownVersionName)

        // Extract SHA-256 from release body
        assertEquals(
            sampleSha,
            AppUpdateVersionHelper.extractSha256FromText("Notas\nSHA-256: `${sampleSha.uppercase()}`\n")
        )

        // Verify real SHA-256 file hashing matches NIST FIPS 180-4 test vector for "abc"
        val tmp = File.createTempFile("hifa-sha-test", ".bin")
        try {
            tmp.writeBytes("abc".toByteArray(Charsets.UTF_8))
            val computed = AppUpdateManager.computeFileSha256(tmp)
            assertEquals(64, computed.length)
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                computed
            )
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun kamasutraModels_deserializeGameAndRollPayloads() {
        val gamePayloadJson = """
            {
              "ok": true,
              "rarities": [
                { "key": "common", "label": "Común", "order": 1, "color": "#94a3b8" },
                { "key": "legendary", "label": "Legendario", "order": 4, "color": "#f59e0b" }
              ],
              "diceTables": {
                "oneDie": {
                  "1": { "common": 78, "rare": 18, "epic": 4, "legendary": 0 },
                  "6": { "common": 6, "rare": 24, "epic": 40, "legendary": 30 }
                },
                "twoDice": {
                  "12": { "common": 0, "rare": 10, "epic": 35, "legendary": 55 }
                }
              },
              "collectionStats": {
                "totalPoses": 20,
                "unlockedCount": 4,
                "completedPosesCount": 2,
                "favoritePosesCount": 1,
                "totalRolls": 7
              },
              "poses": [
                {
                  "key": "yab_yum",
                  "name": "Yab Yum",
                  "sanskritName": "Unión Tántrica",
                  "rarity": "legendary",
                  "rating": 9.8,
                  "durationMin": 15,
                  "durationMax": 30,
                  "durationMinutes": 20,
                  "durationLabel": "15 – 30 min",
                  "difficulty": "Tántrica",
                  "vibe": "Conexión profunda",
                  "summary": "Abrazo tántrico sentado.",
                  "instructions": "Sentarse frente a frente.",
                  "rarityLabel": "Legendario",
                  "rarityColor": "#f59e0b",
                  "unlocked": true,
                  "timesRolled": 2,
                  "isFavorite": true,
                  "completedCount": 1,
                  "lastRolledAt": "2026-12-14T11:00:00Z"
                }
              ],
              "rolls": [
                {
                  "id": 42,
                  "coupleId": 1,
                  "userId": 2,
                  "rolledByName": "Franco",
                  "gameType": "kamasutra_dice",
                  "diceCount": 2,
                  "diceValues": [6, 6],
                  "diceValue": 12,
                  "rarity": "legendary",
                  "rarityLabel": "Legendario",
                  "poseKey": "yab_yum",
                  "poseName": "Yab Yum",
                  "durationMinutes": 20,
                  "liked": true,
                  "completed": false,
                  "createdAt": "2026-12-14T11:00:00Z"
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<KamasutraGamesResponse>(gamePayloadJson)
        assertTrue(parsed.ok)
        assertEquals(20, parsed.collectionStats.totalPoses)
        assertEquals(4, parsed.collectionStats.unlockedCount)
        assertEquals(55, parsed.diceTables.twoDice["12"]?.legendary)
        assertEquals("yab_yum", parsed.poses.first().key)
        assertEquals(listOf(6, 6), parsed.rolls.first().diceValues)
        assertTrue(parsed.rolls.first().liked)

        val manifestJson = """
            {
              "app": "HIFA",
              "api_version": "1",
              "latest_android_version": "1.2.0",
              "latest_android_version_code": 10200,
              "min_supported_android_version": "1.1.0",
              "min_supported_android_version_code": 10100,
              "appUpdate": {
                "latestVersionEndpoint": "/api/v1/mobile/version",
                "latest": {
                  "versionCode": 10200,
                  "versionName": "1.2.0",
                  "mandatory": false
                }
              }
            }
        """.trimIndent()
        val manifest = json.decodeFromString<MobileManifestResponse>(manifestJson)
        assertEquals("1.2.0", manifest.latest_android_version)
        assertEquals(10200, manifest.appUpdate?.latest?.versionCode)
    }

    @Test
    fun dice3DMath_alwaysOrientsWinningFaceStraightToFront() {
        for (face in 1..6) {
            val (pitch, yaw) = Dice3DMath.targetAnglesForFace(face)

            // En reposo (ambos dados, izq y der)
            assertEquals(
                "Cara $face debe quedar al frente (dado izq)",
                face,
                Dice3DMath.frontFaceValueForAngles(pitch, yaw, 0f, Dice3DMath.REST_VIEW_PITCH_DEG, Dice3DMath.REST_VIEW_YAW_DEG)
            )
            assertEquals(
                "Cara $face debe quedar al frente (dado der)",
                face,
                Dice3DMath.frontFaceValueForAngles(pitch, yaw, 0f, Dice3DMath.REST_VIEW_PITCH_DEG, -Dice3DMath.REST_VIEW_YAW_DEG)
            )

            // Tras múltiples giros en sentido positivo y negativo
            val landedPitchPos = Dice3DMath.nextDirectionalAngle(currentDeg = 742f, targetBaseDeg = pitch, directionSign = 1f)
            val landedYawNeg = Dice3DMath.nextDirectionalAngle(currentDeg = -915f, targetBaseDeg = yaw, directionSign = -1f)
            val landedRollPos = Dice3DMath.nextDirectionalAngle(currentDeg = 510f, targetBaseDeg = 0f, directionSign = 1f, minExtraTurns = 0)
            assertTrue(landedPitchPos > 742f)
            assertTrue(landedYawNeg < -915f)
            assertEquals(
                "Cara $face debe quedar al frente tras aterrizaje físico",
                face,
                Dice3DMath.frontFaceValueForAngles(landedPitchPos, landedYawNeg, landedRollPos)
            )
        }
    }

    @Test
    fun offlineCacheStore_persistsAcrossInstancesAndHandlesCorruption() {
        val tempDir = Files.createTempDirectory("hifa_cache_test").toFile()
        try {
            val store1 = OfflineCacheStore(tempDir)
            val sampleEconomy = EconomyResponse(
                wallets = listOf(WalletDto(id = 1, name = "Mercado Pago", type = "virtual", balance = 45000.0)),
                transactions = emptyList(),
                recurringServices = emptyList()
            )
            store1.put(HifaCacheKeys.ECONOMY, EconomyResponse.serializer(), sampleEconomy, nowEpochMs = 1_700_000_000_000L)

            val summary1 = store1.getSummary()
            assertEquals(1, summary1.entryCount)
            assertTrue(summary1.totalBytes > 0L)

            // Reabrir desde disco en una instancia limpia (simula reinicio de app sin internet)
            val store2 = OfflineCacheStore(tempDir)
            val restored = store2.get(HifaCacheKeys.ECONOMY, EconomyResponse.serializer())
            assertNotNull(restored)
            assertEquals(1_700_000_000_000L, restored?.savedAtEpochMs)
            assertEquals("Mercado Pago", restored?.data?.wallets?.firstOrNull()?.name)
            assertEquals(45000.0, restored?.data?.wallets?.firstOrNull()?.balance ?: 0.0, 0.01)

            // Tolerancia a archivo corrupto
            File(tempDir, "${HifaCacheKeys.sanitize(HifaCacheKeys.PRODUCTS_DEFAULT)}.json").writeText("{corrupt_json")
            assertNull(store2.get(HifaCacheKeys.PRODUCTS_DEFAULT, ProductsResponse.serializer()))

            // Claves determinísticas
            assertEquals(HifaCacheKeys.PRODUCTS_DEFAULT, HifaCacheKeys.products(null, "", "  "))
            assertEquals(
                HifaCacheKeys.GLOBAL_ECONOMY_DEFAULT,
                HifaCacheKeys.globalEconomy(null, null, null, "recent", 40, 0)
            )

            store2.clearAll()
            assertEquals(0, store2.getSummary().entryCount)
            assertNull(store2.get(HifaCacheKeys.ECONOMY, EconomyResponse.serializer()))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun chunkedSyncManager_prioritizesEconomyAndProductsFirstAndSyncsOnReconnect() = runBlocking {
        val onlineFlow = MutableStateFlow(false)
        val reconnectFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
        val fakeConnectivity = object : ConnectivityObserver {
            override val isOnline: StateFlow<Boolean> = onlineFlow
            override val reconnectedEvents: SharedFlow<Unit> = reconnectFlow
            override fun isCurrentlyOnline(): Boolean = onlineFlow.value
        }

        val executedOrder = mutableListOf<SyncChunk>()
        val fakeExecutor = object : SyncChunkExecutor {
            override fun canSync(): Boolean = true
            override suspend fun syncChunk(chunk: SyncChunk): ChunkExecutionReport {
                executedOrder.add(chunk)
                return ChunkExecutionReport(chunk = chunk, succeeded = 3, failed = 0)
            }
        }

        val manager = ChunkedSyncManager(
            connectivityObserver = fakeConnectivity,
            executor = fakeExecutor,
            dispatcher = Dispatchers.Unconfined
        )

        // Sin conexión no debe ejecutar ningún chunk
        val offlineResult = manager.syncNow("Prueba sin red")
        assertFalse(offlineResult)
        assertTrue(executedOrder.isEmpty())

        // Al volver internet, debe disparar sincronización en orden estricto de prioridad
        onlineFlow.value = true
        val onlineResult = manager.syncNow("Conexión restablecida")
        assertTrue(onlineResult)
        assertEquals(
            listOf(
                SyncChunk.ECONOMY_AND_PRODUCTS,
                SyncChunk.CORE_APP,
                SyncChunk.SECONDARY_HUB
            ),
            executedOrder
        )
        assertTrue(manager.state.value.economyProductsRevision >= 1L)
        assertEquals(3L, manager.state.value.syncRevision)
        assertNotNull(manager.state.value.lastEconomyProductsSyncAtMs)

        // Evento de reconexión automático también respeta el orden Economía y Productos primero
        executedOrder.clear()
        reconnectFlow.tryEmit(Unit)
        assertEquals(
            listOf(
                SyncChunk.ECONOMY_AND_PRODUCTS,
                SyncChunk.CORE_APP,
                SyncChunk.SECONDARY_HUB
            ),
            executedOrder
        )
    }

    @Test
    fun bugReportEmailHelper_targetsFrancoEmailAndFormatsMailtoUri() {
        assertEquals("francocalegari55@gmail.com", BugReportEmailHelper.BUG_REPORT_EMAIL)

        val subject = BugReportEmailHelper.buildSubject(
            category = BugReportCategory.BUG,
            area = "Economía",
            title = "Error al guardar gasto"
        )
        assertEquals("[Hifa] [Bug] Economía - Error al guardar gasto", subject)

        val body = BugReportEmailHelper.buildBody(
            category = BugReportCategory.BUG,
            area = "Economía",
            title = "Error al guardar gasto",
            description = "Al perder internet el monto no se refrescó.",
            stepsToReproduce = "1. Abrir Economía\n2. Desactivar Wi-Fi",
            reporterName = "Franco Calegari",
            reporterEmail = "user@test.com",
            diagnosticBlock = "--- Diagnóstico técnico Hifa ---\nApp: v1.0.5"
        )
        assertTrue(body.contains("Tipo: Reportar error"))
        assertTrue(body.contains("Sección: Economía"))
        assertTrue(body.contains("Franco Calegari (user@test.com)"))
        assertTrue(body.contains("Pasos para reproducirlo:"))
        assertTrue(body.contains("--- Diagnóstico técnico Hifa ---"))

        val mailto = BugReportEmailHelper.buildMailtoUriString(subject = subject, body = body)
        assertTrue(mailto.startsWith("mailto:francocalegari55@gmail.com?subject="))
        assertTrue(mailto.contains("&body="))
        // Asegura %20 en lugar de '+' para compatibilidad con Gmail/Outlook
        assertFalse(mailto.contains("+"))
    }

    @Test
    fun diagnosticBuffer_capsEntriesPersistsAndCountsErrors() {
        val tempFile = Files.createTempFile("hifa_diag_test", ".log").toFile()
        try {
            val buffer = DiagnosticBuffer(maxEntries = 3, logFile = tempFile)
            buffer.record(DiagnosticLevel.INFO, "SYNC", "Inicio sync", timestampMs = 1000L)
            buffer.record(DiagnosticLevel.ERROR, "API:economy", "Timeout 504", httpCode = 504, timestampMs = 2000L)
            buffer.record(DiagnosticLevel.ERROR, "NET:products", "UnknownHostException", timestampMs = 3000L)
            buffer.record(DiagnosticLevel.INFO, "SYNC", "Reconexión ok", timestampMs = 4000L)

            val recent = buffer.getRecent(limit = 10)
            assertEquals(3, recent.size)
            assertEquals("Reconexión ok", recent.first().message)
            assertEquals(2, buffer.countErrors())

            // Recargar desde disco
            val reloaded = DiagnosticBuffer(maxEntries = 3, logFile = tempFile)
            assertEquals(3, reloaded.getRecent(limit = 10).size)
            assertEquals(2, reloaded.countErrors())

            reloaded.clear()
            assertEquals(0, reloaded.countErrors())
            assertTrue(reloaded.getRecent(limit = 10).isEmpty())
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun appUpdateVersionHelper_sanitizesReleaseNotesAndKeepsHiddenOtaMetadata() {
        val fakeSha = "a".repeat(64)
        val rawBody = """
            ### Novedades
            - Nuevo módulo Juegos+ con dados 3D y físicas.
            - Caché offline con prioridad para Economía y Productos.
            - Firmado con el keystore configurado en GitHub Secrets.
            - Incluye únicamente el APK instalable firmado (`HIfa-Couple-App-v1.1.7.apk`).

            <!-- hifa-ota: versionCode=10107 minSupportedVersionCode=1 mandatory=false sha256=$fakeSha -->
        """.trimIndent()

        val release = GitHubReleaseDto(
            tag_name = "v1.1.7",
            name = "HIfa Couple App v1.1.7",
            body = rawBody,
            assets = listOf(
                GitHubReleaseAssetDto(
                    name = "HIfa-Couple-App-v1.1.7.apk",
                    browser_download_url = "https://example.com/HIfa-Couple-App-v1.1.7.apk",
                    size = 15_000_000L
                )
            )
        )
        val update = AppUpdateVersionHelper.toAvailableUpdate(
            release = release,
            currentVersionName = "1.1.6",
            currentVersionCode = 10106
        )
        assertNotNull(update)
        assertEquals(fakeSha, update?.sha256)
        assertEquals(10107, update?.versionCode)
        val notes = update?.releaseNotes.orEmpty()
        assertTrue(notes.contains("Nuevo módulo Juegos+"))
        assertTrue(notes.contains("Caché offline"))
        assertFalse(notes.lowercase().contains("keystore"))
        assertFalse(notes.lowercase().contains("apk"))
        assertFalse(notes.contains("hifa-ota"))
    }

    @Test
    fun rouletteSingleResponse_parsesDeduplicatedMetadataAndDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val dedupPayload = """
            {
              "ok": true,
              "deduplicated": true,
              "reason": "idempotency_key",
              "id": 42,
              "roulette": {
                "id": 42,
                "couple_id": 7,
                "name": "¿Qué comemos hoy?",
                "options": ["Pizza", "Sushi"]
              }
            }
        """.trimIndent()
        val parsedDedup = json.decodeFromString(RouletteSingleResponse.serializer(), dedupPayload)
        assertTrue(parsedDedup.ok)
        assertTrue(parsedDedup.deduplicated)
        assertEquals("idempotency_key", parsedDedup.reason)
        assertEquals(42, parsedDedup.id)
        assertEquals("¿Qué comemos hoy?", parsedDedup.roulette?.name)
        assertEquals(listOf("Pizza", "Sushi"), parsedDedup.roulette?.options)

        val normalPayload = """{"ok": true, "id": 43, "roulette": {"id": 43, "name": "Cine", "options": ["Acción", "Comedia"]}}"""
        val parsedNormal = json.decodeFromString(RouletteSingleResponse.serializer(), normalPayload)
        assertFalse(parsedNormal.deduplicated)
        assertNull(parsedNormal.reason)
        assertEquals(43, parsedNormal.roulette?.id)
    }

    @Test
    fun roulettePortability_parsesPreviewCommitExportAndHelpers() {
        val json = Json { ignoreUnknownKeys = true }

        val previewPayload = """
            {
              "ok": true,
              "provider": "decision_roulette",
              "providersSupported": ["hifa", "decision_roulette"],
              "items": [
                {
                  "name": "materias",
                  "options": ["contratos", "obligaciones"],
                  "valid": true,
                  "error": null,
                  "provider": "decision_roulette",
                  "sourceFile": "decisionroulette_20261220.tdr",
                  "duplicateOfId": 5,
                  "duplicateOfName": "materias",
                  "duplicateKind": "name",
                  "meta": {
                    "app": "es.treebit.decisionroulette",
                    "fileformat": "v1",
                    "appversion": "3.0.114",
                    "platform": "android",
                    "colors": ["#FFD157", "#FF2842"]
                  }
                }
              ],
              "summary": { "total": 1, "validCount": 1, "invalidCount": 0, "duplicateCount": 1 }
            }
        """.trimIndent()

        val preview = json.decodeFromString(RouletteImportPreviewResponse.serializer(), previewPayload)
        assertTrue(preview.ok)
        assertEquals("decision_roulette", preview.provider)
        assertEquals(1, preview.items.size)
        assertEquals("materias", preview.items[0].name)
        assertEquals(5, preview.items[0].duplicateOfId)
        assertEquals(listOf("#FFD157", "#FF2842"), preview.items[0].meta?.colors)
        assertEquals(1, preview.summary.duplicateCount)

        val exportPayload = """
            {
              "ok": true,
              "format": "tdr",
              "filename": "materias.tdr",
              "mimeType": "text/plain; charset=utf-8",
              "content": "app:es.treebit.decisionroulette\nfileformat:v1",
              "count": 1
            }
        """.trimIndent()
        val export = json.decodeFromString(RouletteExportResponse.serializer(), exportPayload)
        assertEquals("tdr", export.format)
        assertEquals("materias.tdr", export.filename)
        assertEquals("text/plain", RoulettePortabilityUtils.shareMimeType(export.mimeType, export.format))

        val commitPayload = """
            {
              "ok": true,
              "duplicateStrategy": "rename",
              "createdCount": 1,
              "updatedCount": 0,
              "skippedCount": 0,
              "roulettes": [{ "id": 12, "couple_id": 1, "name": "materias (2)", "options": ["contratos", "obligaciones"] }]
            }
        """.trimIndent()
        val commit = json.decodeFromString(RouletteImportCommitResponse.serializer(), commitPayload)
        assertEquals(1, commit.createdCount)
        assertEquals("materias (2)", commit.roulettes.first().name)
        assertTrue(RoulettePortabilityUtils.formatCommitSummary(commit).contains("1 creada(s)"))
        assertEquals("Decision Roulette (.tdr)", RoulettePortabilityUtils.providerLabel("decision_roulette"))
        assertEquals("Hifa (.json)", RoulettePortabilityUtils.providerLabel("hifa"))
        assertNotNull(RoulettePortabilityUtils.parseHexColorOrNull("#FFD157"))
        assertNull(RoulettePortabilityUtils.parseHexColorOrNull("invalid"))
    }
}
