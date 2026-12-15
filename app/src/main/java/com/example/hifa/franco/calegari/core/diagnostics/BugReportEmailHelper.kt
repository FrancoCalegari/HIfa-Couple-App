package com.example.hifa.franco.calegari.core.diagnostics

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

enum class BugReportCategory(
    val id: String,
    val label: String,
    val subjectPrefix: String
) {
    BUG("bug", "Reportar error", "[Bug]"),
    IMPROVEMENT("improvement", "Sugerir mejora", "[Mejora]"),
    CONNECTION("connection", "Conexión / Lentitud", "[Conexión]"),
    OTHER("other", "Otro comentario", "[Feedback]")
}

object BugReportEmailHelper {
    const val BUG_REPORT_EMAIL = "francocalegari55@gmail.com"

    val AFFECTED_AREAS: List<String> = listOf(
        "Economía",
        "Productos",
        "Inicio",
        "Agenda y Listas",
        "Juegos+",
        "Ciclo Menstrual",
        "Notitas y Notas",
        "Planes y Citas",
        "Caché / Conexión",
        "Otra sección"
    )

    fun buildSubject(
        category: BugReportCategory,
        area: String,
        title: String
    ): String {
        val cleanArea = area.trim().ifBlank { "General" }
        val cleanTitle = title.trim().ifBlank { "Reporte desde Hifa Android" }
        return "[Hifa] ${category.subjectPrefix} $cleanArea - $cleanTitle"
    }

    fun buildBody(
        category: BugReportCategory,
        area: String,
        title: String,
        description: String,
        stepsToReproduce: String = "",
        reporterName: String? = null,
        reporterEmail: String? = null,
        diagnosticBlock: String? = null
    ): String {
        return buildString {
            appendLine("Tipo: ${category.label}")
            appendLine("Sección: ${area.trim().ifBlank { "General" }}")
            if (title.isNotBlank()) {
                appendLine("Resumen: ${title.trim()}")
            }
            if (!reporterName.isNullOrBlank() || !reporterEmail.isNullOrBlank()) {
                val author = listOfNotNull(
                    reporterName?.trim()?.takeIf { it.isNotBlank() },
                    reporterEmail?.trim()?.takeIf { it.isNotBlank() }?.let { "($it)" }
                ).joinToString(" ")
                if (author.isNotBlank()) {
                    appendLine("Usuario: $author")
                }
            }
            appendLine()
            appendLine("Descripción:")
            appendLine(description.trim().ifBlank { "(Sin descripción adicional)" })

            if (stepsToReproduce.isNotBlank()) {
                appendLine()
                appendLine("Pasos para reproducirlo:")
                appendLine(stepsToReproduce.trim())
            }

            if (!diagnosticBlock.isNullOrBlank()) {
                appendLine()
                appendLine(diagnosticBlock.trim())
            }
        }.trimEnd()
    }

    fun buildMailtoUriString(
        subject: String,
        body: String,
        recipient: String = BUG_REPORT_EMAIL
    ): String {
        val encodedSubject = encodeMailtoParam(subject)
        val encodedBody = encodeMailtoParam(body)
        return "mailto:$recipient?subject=$encodedSubject&body=$encodedBody"
    }

    internal fun encodeMailtoParam(value: String): String {
        return URLEncoder.encode(value, Charsets.UTF_8.name())
            .replace("+", "%20")
            .replace("%0A", "%0D%0A")
    }

    /**
     * Abre directamente la app de correo del usuario con destinatario, asunto y cuerpo prellenados.
     * Devuelve true si se pudo lanzar un cliente de correo.
     */
    fun openEmailApp(
        context: Context,
        subject: String,
        body: String,
        recipient: String = BUG_REPORT_EMAIL
    ): Boolean {
        val mailtoUri = Uri.parse(buildMailtoUriString(subject, body, recipient))
        val sendToIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = mailtoUri
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(sendToIntent)
            return true
        } catch (_: ActivityNotFoundException) {
            // Intentar fallback con ACTION_SEND filtrado a message/rfc822
        } catch (_: Exception) {
            // Intentar fallback
        }

        val fallbackSend = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(fallbackSend, "Enviar reporte por correo").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
