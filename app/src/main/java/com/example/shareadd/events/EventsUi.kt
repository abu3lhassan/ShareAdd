package com.example.shareadd.events

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.shareadd.ImagePreview
import com.example.shareadd.ImageThumbnails
import com.example.shareadd.Place
import com.example.shareadd.copyText
import com.example.shareadd.isShareAddPrivateImage
import com.example.shareadd.isTrustedImageRef
import com.example.shareadd.normalizeMapUrl
import com.example.shareadd.shareAddImageUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

fun newEventId(): String = "ev-" + UUID.randomUUID()
fun newTemplateId(): String = "tpl-" + UUID.randomUUID()

fun snapshotOf(place: Place) = PlaceSnapshot(placeName = place.placeName, title = place.title, url = place.url)

/** How the linked place relates to the details saved in the event. */
enum class PlaceLink { NONE, SAME, CHANGED, DELETED }

fun placeLinkState(event: ShareEvent, places: List<Place>): PlaceLink {
    val id = event.placeId ?: return PlaceLink.NONE
    val place = places.firstOrNull { it.id == id } ?: return PlaceLink.DELETED
    return if (snapshotOf(place) == event.place) PlaceLink.SAME else PlaceLink.CHANGED
}

private val EditorEventSaver = Saver<ShareEvent, String>(
    save = { eventsToJson(listOf(it)) },
    restore = { parseEventsStrict(it)?.firstOrNull() }
)

/** Saver for an optional event (e.g. the event open in an editor), kept as JSON text. */
val ShareEventSaver = Saver<ShareEvent?, String>(
    save = { e -> if (e == null) "" else eventsToJson(listOf(e)) },
    restore = { s -> if (s.isEmpty()) null else parseEventsStrict(s)?.firstOrNull() }
)

private fun sortEvents(events: List<ShareEvent>) =
    events.sortedWith(compareBy<ShareEvent>({ it.date.isBlank() }, { it.date }, { it.time }, { -it.updatedAt }))

// ======================================================================= Events page (inside the main LazyColumn)

fun LazyListScope.eventsPageItems(
    arabic: Boolean,
    events: List<ShareEvent>,
    places: List<Place>,
    onNewEvent: () -> Unit,
    onManageTemplates: () -> Unit,
    onPreview: (ShareEvent) -> Unit,
    onEdit: (ShareEvent) -> Unit,
    onDuplicate: (ShareEvent) -> Unit,
    onDelete: (ShareEvent) -> Unit
) {
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    if (arabic) "المناسبات والدعوات" else "Events & Invitations",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (arabic) "أنشئ دعوة من موقع محفوظ، واختر قالبًا، وشارك النص والرابط ورمز QR."
                    else "Create an invitation from a saved place, pick a template, then share the text, link and QR code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onNewEvent, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Text(if (arabic) "+ مناسبة جديدة" else "+ New Event")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onManageTemplates, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Text(if (arabic) "إدارة القوالب" else "Manage Templates")
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (arabic) "المناسبات المحفوظة: ${events.size}" else "Saved events: ${events.size}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        if (events.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🎟️", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (arabic) "لا توجد مناسبات بعد" else "No events yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
    items(sortEvents(events), key = { it.id }) { event ->
        EventCard(arabic, event, placeLinkState(event, places), onPreview, onEdit, onDuplicate, onDelete)
    }
}

@Composable
private fun EventCard(
    arabic: Boolean,
    event: ShareEvent,
    link: PlaceLink,
    onPreview: (ShareEvent) -> Unit,
    onEdit: (ShareEvent) -> Unit,
    onDuplicate: (ShareEvent) -> Unit,
    onDelete: (ShareEvent) -> Unit
) {
    var showMore by remember { mutableStateOf(false) }
    val uiLang = if (arabic) "ar" else "en"
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                event.title.ifBlank { if (arabic) "مناسبة بدون عنوان" else "Untitled event" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f), shape = RoundedCornerShape(50)) {
                    Text(
                        "🎟️ " + eventTypeLabel(event.type, arabic),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(if (event.language == "en") "EN" else "عربي", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            }
            val dateLine = listOf(formatEventDateShort(event.date, uiLang), formatEventTime(event.time, uiLang)).filter { it.isNotBlank() }.joinToString(" — ")
            if (dateLine.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("📅 $dateLine", fontWeight = FontWeight.SemiBold)
            }
            if (event.place.placeName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("📍 ${event.place.placeName}", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
            }
            PlaceLinkNote(arabic, link)
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onPreview(event) }, modifier = Modifier.weight(1.3f)) {
                    Text(if (arabic) "معاينة ومشاركة" else "Preview & Share")
                }
                FilledTonalButton(onClick = { onEdit(event) }, modifier = Modifier.weight(1f)) {
                    Text(if (arabic) "تعديل" else "Edit")
                }
                Box {
                    OutlinedButton(onClick = { showMore = true }) { Text(if (arabic) "المزيد" else "More") }
                    DropdownMenu(expanded = showMore, onDismissRequest = { showMore = false }) {
                        DropdownMenuItem(text = { Text(if (arabic) "نسخة لإعادة الاستخدام" else "Duplicate") }, onClick = { showMore = false; onDuplicate(event) })
                        DropdownMenuItem(text = { Text(if (arabic) "حذف" else "Delete") }, onClick = { showMore = false; onDelete(event) })
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceLinkNote(arabic: Boolean, link: PlaceLink) {
    val text = when (link) {
        PlaceLink.CHANGED -> if (arabic) "⚠️ تغيّرت بيانات الموقع المحفوظ؛ الدعوة تستخدم البيانات القديمة حتى تحدّثها." else "⚠️ The saved place changed; this invitation keeps the old details until you update it."
        PlaceLink.DELETED -> if (arabic) "⚠️ حُذف الموقع المرتبط؛ احتُفظ ببيانات الموقع داخل المناسبة." else "⚠️ The linked place was deleted; its details are kept in this event."
        else -> null
    } ?: return
    Spacer(Modifier.height(6.dp))
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
}

// ======================================================================= Event editor

/**
 * Create / edit / duplicate. The invitation text follows the template until the user edits it by hand;
 * after that it is kept as written (a reset button brings back the template text).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorDialog(
    arabic: Boolean,
    initial: ShareEvent,
    isNew: Boolean,
    places: List<Place>,
    customTemplates: List<InvitationTemplate>,
    onDismiss: () -> Unit,
    onSave: (ShareEvent) -> Unit
) {
    var draft by rememberSaveable(stateSaver = EditorEventSaver) { mutableStateOf(initial) }
    val baseline = rememberSaveable { eventsToJson(listOf(initial)) }
    var showPlaceMenu by remember { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(!isNew) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf<String?>(null) } // "time", "opening" or "iqama"
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var pendingTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUpdateText by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }

    // the stored template is the source of truth; a missing one is replaced by the stored default of the type (shown below)
    val resolved = resolveEventTemplate(customTemplates, draft.templateId, draft.language, draft.type)
    val choices = templateChoices(customTemplates, draft.language)
    val template = resolved.template
    val rendered = renderEvent(draft, template.body)
    // text the template gave when the user edited the invitation by hand: a later value change makes the edit out of date
    var editedFrom by rememberSaveable {
        mutableStateOf(if (initial.textEdited) renderEvent(initial, resolveEventTemplate(customTemplates, initial.templateId, initial.language, initial.type).template.body).text else "")
    }
    val live = liveInvitationText(rendered.text, if (draft.textEdited) draft.invitationText else null, editedFrom)
    val shownText = live.text
    val uiLang = if (arabic) "ar" else "en"

    fun requestClose() {
        if (eventsToJson(listOf(draft)) != baseline) confirmDiscard = true else onDismiss()
    }

    AlertDialog(
        onDismissRequest = { requestClose() },
        title = {
            Text(
                if (isNew) if (arabic) "مناسبة جديدة" else "New Event"
                else if (arabic) "تعديل المناسبة" else "Edit Event"
            )
        },
        text = {
            LazyColumn {
                item {
                    Text(if (arabic) "نوع المناسبة" else "Event type")
                    Column {
                        EventTypes.all.chunked(2).forEach { options ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.forEach { type ->
                                    FilterChip(
                                        selected = draft.type == type,
                                        onClick = {
                                            val followTemplate = draft.templateId.isBlank() || template.id == defaultTemplateId(defaultTemplateFor(draft.type), draft.language)
                                            var next = draft.copy(type = type)
                                            if (followTemplate) next = next.copy(templateId = defaultTemplateId(defaultTemplateFor(type), draft.language))
                                            if (type == EventTypes.PRAYER && next.prayer.isBlank()) next = next.copy(prayer = Prayers.FAJR)
                                            if (type == EventTypes.PRAYER && (next.title.isBlank() || next.title == defaultPrayerTitle(draft.prayer, draft.language))) {
                                                next = next.copy(title = defaultPrayerTitle(next.prayer, next.language))
                                            }
                                            draft = next
                                        },
                                        modifier = Modifier.weight(1f),
                                            label = { Text(eventTypeLabel(type, arabic)) }
                                    )
                                }
                            }
                        }
                    }

                    if (draft.type == EventTypes.PRAYER) {
                        Spacer(Modifier.height(8.dp))
                        Text(if (arabic) "الصلاة" else "Prayer")
                        Column {
                            Prayers.all.chunked(2).forEach { options ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    options.forEach { p ->
                                        FilterChip(
                                            selected = draft.prayer == p,
                                            onClick = {
                                                val keepTitle = draft.title.isNotBlank() && draft.title != defaultPrayerTitle(draft.prayer, draft.language)
                                                draft = draft.copy(prayer = p, title = if (keepTitle) draft.title else defaultPrayerTitle(p, draft.language))
                                            },
                                            modifier = Modifier.weight(1f),
                                                label = { Text(Prayers.label(p, arabic)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(if (arabic) "لغة الدعوة" else "Invitation language")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ar" to "عربي", "en" to "English").forEach { (lang, label) ->
                            FilterChip(
                                selected = draft.language == lang,
                                onClick = {
                                    val wasDefaultTitle = draft.type == EventTypes.PRAYER && draft.title == defaultPrayerTitle(draft.prayer, draft.language)
                                    draft = draft.copy(language = lang, title = if (wasDefaultTitle) defaultPrayerTitle(draft.prayer, lang) else draft.title)
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.title,
                        onValueChange = { draft = draft.copy(title = it) },
                        label = { Text(if (arabic) "عنوان المناسبة" else "Event title") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(if (arabic) "الموقع المحفوظ" else "Saved place")
                    Box {
                        OutlinedButton(onClick = { showPlaceMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                draft.place.placeName.ifBlank { if (arabic) "اختيار موقع من العناوين المحفوظة" else "Choose a saved place" },
                                maxLines = 1
                            )
                        }
                        DropdownMenu(expanded = showPlaceMenu, onDismissRequest = { showPlaceMenu = false }) {
                            if (places.isEmpty()) {
                                DropdownMenuItem(text = { Text(if (arabic) "لا توجد عناوين محفوظة" else "No saved places") }, onClick = { showPlaceMenu = false })
                            }
                            places.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(if (p.title.isNotBlank()) "${p.placeName} — ${p.title}" else p.placeName) },
                                    onClick = {
                                        // the remembered house photo belongs to the previous place
                                        draft = draft.copy(placeId = p.id, place = snapshotOf(p), invitationPhoto = if (p.id == draft.placeId) draft.invitationPhoto else "")
                                        showPlaceMenu = false
                                    }
                                )
                            }
                        }
                    }
                    PlaceLinkNote(arabic, placeLinkState(draft, places))

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.host,
                        onValueChange = { draft = draft.copy(host = it) },
                        label = { Text(if (arabic) "اسم المستضيف (اختياري)" else "Host name (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.weight(1f)) {
                            Text(formatEventDateShort(draft.date, uiLang).ifBlank { if (arabic) "📅 التاريخ" else "📅 Date" }, maxLines = 1)
                        }
                        OutlinedButton(onClick = { pickTime = "time" }, modifier = Modifier.weight(1f)) {
                            Text(
                                formatEventTime(draft.time, uiLang).ifBlank {
                                    if (draft.type == EventTypes.PRAYER) if (arabic) "⏰ وقت الصلاة" else "⏰ Prayer time"
                                    else if (arabic) "⏰ الوقت" else "⏰ Time"
                                },
                                maxLines = 1
                            )
                        }
                    }
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(if (showAdvanced) {
                            if (arabic) "إخفاء إعدادات الدعوة" else "Hide invitation options"
                        } else {
                            if (arabic) "إعدادات الدعوة والقالب" else "Invitation and template options"
                        })
                    }
                }
                if (showAdvanced) item {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { pickTime = "opening" }, modifier = Modifier.weight(1f)) {
                            Text(
                                if (draft.openingTime.isBlank()) if (arabic) "🚪 وقت فتح الباب (اختياري)" else "🚪 Doors open (optional)"
                                else (if (arabic) "🚪 فتح الباب: " else "🚪 Doors open: ") + formatEventTime(draft.openingTime, uiLang),
                                maxLines = 1
                            )
                        }
                        if (draft.openingTime.isNotBlank()) {
                            TextButton(onClick = { draft = draft.copy(openingTime = "") }) { Text(if (arabic) "مسح" else "Clear") }
                        }
                    }
                    if (draft.type == EventTypes.PRAYER) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { pickTime = "iqama" }, modifier = Modifier.weight(1f)) {
                                Text(
                                    if (draft.iqamaTime.isBlank()) if (arabic) "🕋 وقت الإقامة (اختياري)" else "🕋 Iqama time (optional)"
                                    else (if (arabic) "🕋 الإقامة: " else "🕋 Iqama: ") + formatEventTime(draft.iqamaTime, uiLang),
                                    maxLines = 1
                                )
                            }
                            if (draft.iqamaTime.isNotBlank()) {
                                TextButton(onClick = { draft = draft.copy(iqamaTime = "") }) { Text(if (arabic) "مسح" else "Clear") }
                            }
                        }
                    }

                    // which optional details the invitation shows (the weekday always comes with the title when a date is set)
                    Spacer(Modifier.height(6.dp))
                    CheckRow(
                        checked = draft.showDate,
                        label = if (arabic) "إظهار التاريخ في الدعوة" else "Show the date in the invitation"
                    ) { draft = draft.copy(showDate = it) }
                    CheckRow(
                        checked = draft.showPlaceName,
                        label = if (arabic) "إظهار اسم المكان في الدعوة" else "Show the place name in the invitation"
                    ) { draft = draft.copy(showPlaceName = it) }
                    Text(
                        if (arabic) "اسم اليوم يظهر بجانب العنوان عند اختيار تاريخ." else "The weekday is shown next to the title when a date is set.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    if (draft.type == EventTypes.PRAYER) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = draft.imamLine,
                            onValueChange = { draft = draft.copy(imamLine = it) },
                            label = { Text(if (arabic) "عبارة الإمامة (اختياري)" else "Imam line (optional)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { draft = draft.copy(description = it) },
                        label = { Text(if (arabic) "وصف مختصر (اختياري)" else "Short description (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = draft.notes,
                        onValueChange = { draft = draft.copy(notes = it) },
                        label = { Text(if (arabic) "التنويهات (اختياري)" else "Notices (optional)") },
                        supportingText = {
                            Text(if (arabic) "سطر لكل بند. عنوان التنويهات يأتي من القالب." else "One item per line. The notices heading comes from the template.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        minLines = 3
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(if (arabic) "القالب" else "Template")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(choices) { c ->
                            FilterChip(
                                selected = template.id == c.id,
                                onClick = {
                                    // a hand-edited text is never replaced silently by another template
                                    if (c.id != template.id && draft.textEdited) pendingTemplateId = c.id
                                    else draft = draft.copy(templateId = c.id)
                                },
                                label = { Text(c.name) }
                            )
                        }
                    }
                    if (resolved.fallback) {
                        Text(
                            if (arabic) "قالب هذه المناسبة لم يعد موجودًا؛ يُستخدم بدلًا منه «${template.name}». المناسبة لم تتغير حتى تحفظها."
                            else "This event's template no longer exists; \"${template.name}\" is used instead. The event is unchanged until you save it.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (rendered.unknownVariables.isNotEmpty()) {
                        Text(
                            (if (arabic) "متغيرات غير معروفة في القالب لم تُستخدم: " else "Unknown template variables were left out: ") +
                                rendered.unknownVariables.joinToString(", ") { "{$it}" },
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                }
                item {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = shownText,
                        onValueChange = {
                            if (!draft.textEdited) editedFrom = rendered.text
                            draft = draft.copy(invitationText = it, textEdited = true)
                        },
                        label = { Text(if (arabic) "نص الدعوة (قابل للتعديل)" else "Invitation text (editable)") },
                        modifier = Modifier.fillMaxWidth(),
                        // each line takes its direction from its own text (Arabic invitation inside an English UI and vice versa)
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        minLines = 6
                    )
                    if (live.manual) {
                        if (live.stale) {
                            Text(
                                if (arabic) "تغيّرت القيم (الوقت أو الإقامة أو التاريخ أو التنويهات أو القالب) بعد تعديلك اليدوي؛ النص أعلاه لا يحتوي القيم الجديدة."
                                else "Values (time, iqama, date, notices or template) changed after your manual edit; the text above does not contain the new values.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                if (arabic) "عدّلت النص يدويًا؛ لن يتغير تلقائيًا عند تغيير الحقول." else "You edited the text; it no longer follows field changes automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        TextButton(onClick = { confirmUpdateText = true }) {
                            Text(if (arabic) "تحديث النص بأحدث القيم" else "Update text with latest values")
                        }
                    }

                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (draft.title.isBlank()) {
                    error = if (arabic) "اكتب عنوان المناسبة" else "Enter the event title"
                    return@Button
                }
                val now = System.currentTimeMillis()
                onSave(
                    draft.copy(
                        templateId = template.id,
                        invitationText = shownText,
                        createdAt = if (draft.createdAt == 0L) now else draft.createdAt,
                        updatedAt = now
                    )
                )
            }) { Text(if (arabic) "حفظ" else "Save") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(if (arabic) "إلغاء" else "Cancel") }
        }
    )

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = parseDateMillis(draft.date) ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { draft = draft.copy(date = millisToDate(it)) }
                    pickDate = false
                }) { Text(if (arabic) "تم" else "OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        ) { DatePicker(state = state) }
    }

    pendingTemplateId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingTemplateId = null },
            title = { Text(if (arabic) "استبدال النص؟" else "Replace the text?") },
            text = { Text(if (arabic) "نص الدعوة معدّل يدويًا. اختيار قالب آخر يستبدل تعديلاتك بنص القالب." else "The invitation text was edited by hand. Choosing another template replaces your edits with the template text.") },
            confirmButton = {
                Button(onClick = { draft = draft.copy(templateId = id, textEdited = false, invitationText = ""); pendingTemplateId = null }) {
                    Text(if (arabic) "استبدال" else "Replace")
                }
            },
            dismissButton = { OutlinedButton(onClick = { pendingTemplateId = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    if (confirmUpdateText) {
        AlertDialog(
            onDismissRequest = { confirmUpdateText = false },
            title = { Text(if (arabic) "تحديث النص بأحدث القيم؟" else "Update text with latest values?") },
            text = { Text(if (arabic) "سيُستبدل نصك المعدّل يدويًا بنص القالب «${template.name}» مع القيم الحالية. تعديلاتك اليدوية ستُفقد." else "Your hand-edited text is replaced by the \"${template.name}\" template text with the current values. Your manual edits will be lost.") },
            confirmButton = {
                Button(onClick = { draft = draft.copy(textEdited = false, invitationText = ""); confirmUpdateText = false }) {
                    Text(if (arabic) "تحديث النص" else "Update text")
                }
            },
            dismissButton = { OutlinedButton(onClick = { confirmUpdateText = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    pickTime?.let { which ->
        val current = when (which) {
            "opening" -> draft.openingTime
            "iqama" -> draft.iqamaTime.ifBlank { draft.time }
            else -> draft.time
        }
        val (h, m) = current.split(":").mapNotNull { it.toIntOrNull() }.let { if (it.size == 2) it[0] to it[1] else 18 to 0 }
        val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = null },
            title = {
                Text(
                    if (which == "opening") if (arabic) "وقت فتح الباب" else "Doors open"
                    else if (which == "iqama") if (arabic) "وقت الإقامة" else "Iqama time"
                    else if (draft.type == EventTypes.PRAYER) if (arabic) "وقت الصلاة" else "Prayer time"
                    else if (arabic) "الوقت" else "Time"
                )
            },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val value = "%02d:%02d".format(Locale.ROOT, state.hour, state.minute)
                    draft = when (which) {
                        "opening" -> draft.copy(openingTime = value)
                        "iqama" -> draft.copy(iqamaTime = value)
                        else -> draft.copy(time = value)
                    }
                    pickTime = null
                }) { Text(if (arabic) "تم" else "OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(if (arabic) "تجاهل التعديلات؟" else "Discard changes?") },
            text = { Text(if (arabic) "لديك تعديلات غير محفوظة على هذه المناسبة." else "You have unsaved changes to this event.") },
            confirmButton = { Button(onClick = { confirmDiscard = false; onDismiss() }) { Text(if (arabic) "تجاهل" else "Discard") } },
            dismissButton = { OutlinedButton(onClick = { confirmDiscard = false }) { Text(if (arabic) "متابعة التعديل" else "Keep editing") } }
        )
    }
}

private fun parseDateMillis(date: String): Long? = try {
    SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC"); isLenient = false }.parse(date)?.time
} catch (_: Exception) {
    null
}

private fun millisToDate(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(java.util.Date(millis))

// ======================================================================= Preview & share

/** Shares plain text (the link stays inside the text). */
fun shareText(context: Context, text: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}

/** QR block reused by the event preview and the saved-place QR dialog. Returns false when the link is not usable. */
@Composable
fun QrPreview(arabic: Boolean, link: String, sizeDp: Int = 200): Boolean {
    val valid = normalizeMapUrl(link)
    if (valid == null) {
        Text(
            if (arabic) "لا يمكن إنشاء رمز QR: رابط الموقع غير صالح أو غير موجود." else "No QR code: the place link is missing or not valid.",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
        )
        return false
    }
    val bitmap = remember(valid) { QrCodes.bitmap(valid, 480) }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp)) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = if (arabic) "رمز QR لرابط الموقع" else "QR code for the place link",
                modifier = Modifier.size(sizeDp.dp)
            )
        }
    }
    return true
}

/**
 * Shares the invitation text with the chosen attachments: the house photo and/or the QR image (both as FileProvider /
 * trusted content URIs). Text only → ACTION_SEND text; one image → ACTION_SEND; photo + QR → ACTION_SEND_MULTIPLE.
 */
fun shareInvitation(context: Context, text: String, photoUri: Uri?, qrFile: File?, chooserTitle: String) {
    val uris = ArrayList<Uri>()
    photoUri?.let { uris.add(it) }
    qrFile?.let { uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)) }
    if (uris.isEmpty()) {
        shareText(context, text, chooserTitle)
        return
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris[0]) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) }
    }
    intent.type = "image/*"
    if (text.isNotBlank()) intent.putExtra(Intent.EXTRA_TEXT, text)
    val clip = ClipData.newRawUri("ShareAdd", uris[0])
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    intent.clipData = clip
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}

/** The selected house photo, shown whole (not cropped), decoded off the main thread at display size. */
@Composable
private fun HousePhotoPreview(ref: String, description: String) {
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { 200.dp.roundToPx() }
    val bitmap by produceState(initialValue = ImageThumbnails.cached(ref, targetPx), ref, targetPx) {
        if (value == null) value = withContext(Dispatchers.IO) { ImageThumbnails.load(context, ref, targetPx) }
    }
    val shown = bitmap ?: return
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = shown.asImageBitmap(),
            contentDescription = description,
            modifier = Modifier.heightIn(max = 180.dp).clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun CheckRow(checked: Boolean, enabled: Boolean = true, label: String, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = if (enabled) onChange else null, enabled = enabled)
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvitationPreviewDialog(
    arabic: Boolean,
    event: ShareEvent,
    places: List<Place>,
    customTemplates: List<InvitationTemplate>,
    onClose: () -> Unit,
    onUpdateEvent: (ShareEvent) -> Unit
) {
    val context = LocalContext.current
    val uiLang = if (arabic) "ar" else "en"
    var confirmRegenerate by remember { mutableStateOf(false) }
    val link = placeLinkState(event, places)
    val chooser = if (arabic) "مشاركة الدعوة عبر" else "Share invitation with"
    val isPrayer = event.type == EventTypes.PRAYER

    // ---- share session: values for this share only; the saved event is not changed by them
    var sessionTime by rememberSaveable(event.id) { mutableStateOf(event.time) }
    var sessionOpening by rememberSaveable(event.id) { mutableStateOf(event.openingTime) }
    var sessionDate by rememberSaveable(event.id) { mutableStateOf(event.date) }
    var sessionIqama by rememberSaveable(event.id) { mutableStateOf(event.iqamaTime) }
    var sessionShowDate by rememberSaveable(event.id) { mutableStateOf(event.showDate) }
    var sessionNotes by rememberSaveable(event.id) { mutableStateOf(event.notes) }
    var sessionTemplateId by rememberSaveable(event.id) { mutableStateOf(event.templateId) }
    // the final text as edited in this dialog (null = the generated text); [editedBase] = generated text it started from
    var finalTextEdit by rememberSaveable(event.id) { mutableStateOf<String?>(null) }
    var editedBase by rememberSaveable(event.id) { mutableStateOf("") }
    // explicit "rebuild from the template for this share" over a hand-edited text
    var forceTemplate by rememberSaveable(event.id) { mutableStateOf(false) }
    var pendingTemplateId by rememberSaveable(event.id) { mutableStateOf<String?>(null) }
    var confirmForceTemplate by rememberSaveable(event.id) { mutableStateOf(false) }
    var pickShareDate by rememberSaveable(event.id) { mutableStateOf(false) }
    var updateEventTimes by rememberSaveable(event.id) { mutableStateOf(false) }
    var includePhoto by rememberSaveable(event.id) { mutableStateOf(false) }
    var includeQr by rememberSaveable(event.id) { mutableStateOf(false) }
    var pickTimeFor by rememberSaveable(event.id) { mutableStateOf<String?>(null) } // "time", "opening" or "iqama"
    var showPhotoPicker by rememberSaveable(event.id) { mutableStateOf(false) }

    val times = ShareTimes(sessionTime, sessionOpening, sessionDate, sessionIqama, sessionShowDate, sessionNotes, sessionTemplateId)
    val templateOptions = templateChoices(customTemplates, event.language)
    // the stored template chosen for this share (the event's own one at first); a missing one falls back to the type's default
    val sessionTemplate = resolveEventTemplate(customTemplates, sessionTemplateId, event.language, event.type)
    val shareTextResult = shareInvitationText(event, times, sessionTemplate.template.body, regenerate = forceTemplate)
    // what the template gives right now for the session values (the preview follows it unless the text was edited by hand)
    val freshText = renderEvent(times.sessionEvent(event), sessionTemplate.template.body).text
    // the text shown in the preview is exactly the text copied / shared
    val text = finalTextEdit ?: shareTextResult.text
    // a manual text (edited here, or saved hand-edited) is kept; it is out of date once a value changed after the edit
    val editStale = if (finalTextEdit != null) editedBase != freshText else shareTextResult.valuesDiffer
    val timesChanged = times != savedTimes(event) || finalTextEdit != null || forceTemplate

    fun chooseTemplate(id: String) {
        if (id == sessionTemplate.template.id) return
        // never replace a hand-edited text silently
        if (finalTextEdit != null || (event.textEdited && !forceTemplate)) pendingTemplateId = id
        else { sessionTemplateId = id; finalTextEdit = null }
    }

    // ---- house photo: one of the linked place's own images (trusted store / readable legacy URI)
    val linkedPlace = event.placeId?.let { id -> places.firstOrNull { it.id == id } }
    val photoChoice = invitationPhotoChoice(
        event,
        linkedPlace,
        usablePlaceImage = { ref -> isTrustedImageRef(context, ref) && (!File(ref).isAbsolute || File(ref).exists()) },
        usableOrphanImage = { ref -> isShareAddPrivateImage(context, ref) }
    )
    val selectedPhoto = photoChoice.selected
    val photoToShare = if (includePhoto) selectedPhoto else null

    val qrLink = normalizeMapUrl(event.place.url)
    val qrToShare = includeQr && qrLink != null

    fun regenerate(e: ShareEvent): ShareEvent? {
        val resolved = resolveEventTemplate(customTemplates, e.templateId, e.language, e.type)
        if (resolved.fallback) return null
        return e.copy(templateId = resolved.template.id, invitationText = renderEvent(e, resolved.template.body).text, textEdited = false, updatedAt = System.currentTimeMillis())
    }

    /**
     * Saved only through a share/copy action, in one update:
     *  - the session date and times, when "update the event with these values" is ticked (never otherwise);
     *  - the house photo actually shared, so the event remembers it (the place photo itself is untouched).
     */
    fun saveInvitationEdits() {
        val now = System.currentTimeMillis()
        var updated = event
        val saveTimes = updateEventTimes && timesChanged
        // the template actually used is saved by its stored id (an old built-in id or a missing template is not kept)
        if (saveTimes) updated = applyShareTimes(updated, times, shareTextResult, now, finalText = text).copy(templateId = sessionTemplate.template.id)
        if (updated == event) return
        onUpdateEvent(updated)
        if (saveTimes) {
            updateEventTimes = false
            Toast.makeText(context, if (arabic) "تم حفظ التعديلات في المناسبة" else "Changes saved to the event", Toast.LENGTH_SHORT).show()
        }
    }

    fun timeLabel(value: String) = formatEventTime(value, uiLang)

    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                if (arabic) "معاينة الدعوة" else "Invitation Preview",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlaceLinkNote(arabic, link)
                if (link == PlaceLink.CHANGED) {
                    OutlinedButton(
                        onClick = {
                            val place = places.firstOrNull { it.id == event.placeId } ?: return@OutlinedButton
                            var updated = event.copy(place = snapshotOf(place), updatedAt = System.currentTimeMillis())
                            if (!event.textEdited) regenerate(updated)?.let { updated = it }
                            onUpdateEvent(updated)
                            Toast.makeText(
                                context,
                                if (event.textEdited)
                                    if (arabic) "تم تحديث بيانات الموقع؛ نصك المعدّل بقي كما هو" else "Place details updated; your edited text was kept"
                                else
                                    if (arabic) "تم تحديث بيانات الموقع ونص الدعوة" else "Place details and invitation text updated",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (arabic) "تحديث بيانات الموقع من العنوان المحفوظ" else "Update place details from the saved place") }
                }

                // ---- date and times for this share
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (arabic) "تاريخ وأوقات هذه المشاركة" else "Date and times for this share", fontWeight = FontWeight.SemiBold)
                        // the weekday shown here is derived from the chosen date; it is never chosen separately
                        OutlinedButton(onClick = { pickShareDate = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("📅 " + formatEventDate(sessionDate, uiLang).ifBlank { if (arabic) "التاريخ: اختيار" else "Date: Choose" })
                        }
                        Text(if (arabic) "طريقة عرض الموعد" else "Show the day as", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !sessionShowDate, onClick = { sessionShowDate = false }, label = { Text(if (arabic) "اليوم فقط" else "Day only") })
                            FilterChip(selected = sessionShowDate, onClick = { sessionShowDate = true }, label = { Text(if (arabic) "اليوم والتاريخ" else "Day and date") })
                        }
                        OutlinedButton(onClick = { pickTimeFor = "time" }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                (if (isPrayer) if (arabic) "⏰ وقت الصلاة: " else "⏰ Prayer time: " else if (arabic) "⏰ الوقت: " else "⏰ Time: ") +
                                    timeLabel(sessionTime).ifBlank { if (arabic) "اختيار" else "Choose" },
                                maxLines = 1
                            )
                        }
                        OutlinedButton(onClick = { pickTimeFor = "opening" }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                if (sessionOpening.isBlank()) if (arabic) "🚪 فتح الباب (اختياري)" else "🚪 Doors open (optional)"
                                else (if (arabic) "🚪 فتح الباب: " else "🚪 Doors open: ") + timeLabel(sessionOpening),
                                maxLines = 1
                            )
                        }
                        if (sessionOpening.isNotBlank()) {
                            TextButton(onClick = { sessionOpening = "" }) { Text(if (arabic) "مسح وقت فتح الباب" else "Clear doors-open time") }
                        }
                        if (isPrayer) {
                            OutlinedButton(onClick = { pickTimeFor = "iqama" }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    if (sessionIqama.isBlank()) if (arabic) "🕋 وقت الإقامة (اختياري)" else "🕋 Iqama time (optional)"
                                    else (if (arabic) "🕋 وقت الإقامة: " else "🕋 Iqama: ") + timeLabel(sessionIqama),
                                    maxLines = 1
                                )
                            }
                            if (sessionIqama.isNotBlank()) {
                                TextButton(onClick = { sessionIqama = "" }) { Text(if (arabic) "مسح وقت الإقامة" else "Clear iqama time") }
                            }
                        }
                        OutlinedTextField(
                            value = sessionNotes,
                            onValueChange = { sessionNotes = it },
                            label = { Text(if (arabic) "التنويهات (لهذه المشاركة)" else "Notices (for this share)") },
                            supportingText = {
                                Text(if (arabic) "سطر لكل بند. عنوان التنويهات يأتي من القالب." else "One item per line. The notices heading comes from the template.")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            minLines = 3
                        )
                        Text(if (arabic) "القالب" else "Template", style = MaterialTheme.typography.bodySmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(templateOptions, key = { it.id }) { c ->
                                FilterChip(selected = sessionTemplate.template.id == c.id, onClick = { chooseTemplate(c.id) }, label = { Text(c.name) })
                            }
                        }
                        if (sessionTemplate.fallback) {
                            Text(
                                if (arabic) "قالب هذه المناسبة لم يعد موجودًا؛ يُستخدم بدلًا منه «${sessionTemplate.template.name}»."
                                else "This event's template no longer exists; \"${sessionTemplate.template.name}\" is used instead.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (timesChanged) {
                            Text(
                                (if (arabic) "لهذه المشاركة فقط. المحفوظ في المناسبة: " else "For this share only. Saved in the event: ") +
                                    listOf(formatEventDateShort(event.date, uiLang), timeLabel(event.time), timeLabel(event.openingTime).let { if (it.isBlank()) "" else (if (arabic) "فتح الباب " else "doors ") + it })
                                        .filter { it.isNotBlank() }.joinToString(" — ").ifBlank { "—" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CheckRow(
                                checked = updateEventTimes,
                                label = if (arabic) "حفظ هذه التعديلات في المناسبة" else "Save these changes to the event",
                                onChange = { updateEventTimes = it }
                            )
                            TextButton(onClick = {
                                sessionTime = event.time; sessionOpening = event.openingTime; sessionDate = event.date
                                sessionIqama = event.iqamaTime; sessionShowDate = event.showDate; sessionNotes = event.notes
                                sessionTemplateId = event.templateId; finalTextEdit = null; forceTemplate = false; updateEventTimes = false
                            }) {
                                Text(if (arabic) "الرجوع للقيم المحفوظة" else "Back to saved values")
                            }
                        }
                    }
                }

                // ---- house photo
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (arabic) "📷 صورة المنزل" else "📷 House photo", fontWeight = FontWeight.SemiBold)
                        if (photoChoice.previousUnavailable) {
                            Text(
                                if (arabic) "صورة الدعوة المختارة سابقًا لم تعد متاحة. اختر صورة أخرى أو شارك بدون صورة."
                                else "The invitation photo chosen before is no longer available. Choose another photo or share without one.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (photoChoice.available.isEmpty()) {
                            if (!photoChoice.previousUnavailable) {
                                Text(
                                    if (linkedPlace == null && event.placeId != null)
                                        if (arabic) "الموقع المرتبط محذوف ولا توجد صورة محفوظة لهذه الدعوة." else "The linked place was deleted and this invitation has no saved photo."
                                    else if (arabic) "لا توجد صور محفوظة لهذا الموقع." else "This place has no saved photos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            if (selectedPhoto != null) {
                                CheckRow(
                                    checked = includePhoto,
                                    label = if (arabic) "إرفاق صورة المنزل" else "Attach the house photo",
                                    onChange = { includePhoto = it }
                                )
                                if (includePhoto) HousePhotoPreview(selectedPhoto, if (arabic) "صورة المنزل المختارة" else "Selected house photo")
                            }
                            if (linkedPlace != null) {
                                OutlinedButton(onClick = { showPhotoPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        if (selectedPhoto == null) if (arabic) "اختيار صورة (${photoChoice.available.size})" else "Choose a photo (${photoChoice.available.size})"
                                        else if (arabic) "تغيير الصورة (${photoChoice.available.size})" else "Change photo (${photoChoice.available.size})"
                                    )
                                }
                            }
                        }
                    }
                }

                // ---- QR
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CheckRow(
                            checked = qrToShare,
                            enabled = qrLink != null,
                            label = if (arabic) "إرفاق رمز QR لرابط الموقع" else "Attach the QR code of the place link",
                            onChange = { includeQr = it }
                        )
                        if (qrLink == null || includeQr) QrPreview(arabic, event.place.url, 160)
                    }
                }

                // ---- the invitation exactly as it will be shared
                Text(if (arabic) "نص الدعوة" else "Invitation text", fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = {
                            if (finalTextEdit == null) editedBase = freshText
                            finalTextEdit = it
                        },
                        modifier = Modifier.fillMaxWidth().padding(6.dp),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        minLines = 6
                    )
                }
                Text(
                    if (arabic) "يمكنك تعديل النص هنا لهذه المشاركة فقط؛ ما تراه هو ما سيُرسل." else "You can edit the text here for this share only; what you see is what is sent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // a manual text is never overwritten by a value change: warn, and update it only on an explicit, confirmed action
                val manualText = finalTextEdit != null || shareTextResult.source == ShareTextSource.MANUAL_KEPT
                if (manualText) {
                    if (editStale) {
                        Text(
                            if (arabic) "تغيّرت القيم (الوقت أو الإقامة أو فتح الباب أو التاريخ أو التنويهات أو القالب) بعد تعديل النص يدويًا؛ النص أعلاه لا يحتوي القيم الجديدة."
                            else "Values (time, iqama, doors open, date, notices or template) changed after the text was edited by hand; the text above does not contain the new values.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            if (arabic) "النص معدّل يدويًا؛ لا يتغير تلقائيًا عند تغيير القيم." else "The text is edited by hand; it does not change automatically when values change.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    TextButton(onClick = { confirmForceTemplate = true }) {
                        Text(if (arabic) "تحديث النص بأحدث القيم" else "Update text with latest values")
                    }
                }

                val parts = listOfNotNull(
                    if (arabic) "النص" else "text",
                    if (photoToShare != null) if (arabic) "صورة المنزل" else "house photo" else null,
                    if (qrToShare) if (arabic) "رمز QR" else "QR code" else null
                )
                Text(
                    (if (arabic) "سيُرسل: " else "Will send: ") + parts.joinToString(" + "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (updateEventTimes && timesChanged) {
                    OutlinedButton(onClick = { saveInvitationEdits() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (arabic) "حفظ التغييرات في المناسبة" else "Save changes to event")
                    }
                }
                Button(
                    onClick = {
                        val photoUri = photoToShare?.let { shareAddImageUri(context, it) }
                        if (photoToShare != null && photoUri == null) {
                            Toast.makeText(
                                context,
                                if (arabic) "تعذر إرفاق صورة المنزل؛ ستُشارك الدعوة بدونها" else "The house photo could not be attached; sharing without it",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        val qrFile = if (qrToShare) QrCodes.savePng(context, qrLink!!) else null
                        shareInvitation(context, text, photoUri, qrFile, chooser)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (arabic) "مشاركة الدعوة" else "Share invitation") }
                if (qrLink != null) {
                    OutlinedButton(
                        onClick = { QrCodes.share(context, QrCodes.savePng(context, qrLink), null, chooser) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (arabic) "مشاركة رمز QR كصورة" else "Share QR image") }
                }
                OutlinedButton(
                    onClick = {
                        copyText(context, text)
                        Toast.makeText(context, if (arabic) "تم نسخ نص الدعوة" else "Invitation text copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (arabic) "نسخ النص" else "Copy text") }
                TextButton(onClick = { if (event.textEdited) confirmRegenerate = true else regenerate(event)?.let(onUpdateEvent) ?: Toast.makeText(context, if (arabic) "القالب غير موجود" else "Template not found", Toast.LENGTH_SHORT).show() }) {
                    Text(if (arabic) "إعادة إنشاء النص من القالب" else "Rebuild text from template")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text(if (arabic) "إغلاق" else "Close") } }
    )

    if (pickShareDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = parseDateMillis(sessionDate) ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { pickShareDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { sessionDate = millisToDate(it) }
                    pickShareDate = false
                }) { Text(if (arabic) "تم" else "OK") }
            },
            dismissButton = { TextButton(onClick = { pickShareDate = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        ) { DatePicker(state = state) }
    }

    pendingTemplateId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingTemplateId = null },
            title = { Text(if (arabic) "استبدال النص؟" else "Replace the text?") },
            text = { Text(if (arabic) "نص الدعوة معدّل يدويًا. تطبيق قالب آخر يستبدل النص في هذه المشاركة." else "The invitation text was edited by hand. Using another template replaces the text in this share.") },
            // confirmed: the text of this share now comes from the chosen template (the manual text is replaced)
            confirmButton = { Button(onClick = { sessionTemplateId = id; finalTextEdit = null; forceTemplate = true; pendingTemplateId = null }) { Text(if (arabic) "استبدال" else "Replace") } },
            dismissButton = { OutlinedButton(onClick = { pendingTemplateId = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    if (confirmForceTemplate) {
        AlertDialog(
            onDismissRequest = { confirmForceTemplate = false },
            title = { Text(if (arabic) "تحديث النص بأحدث القيم؟" else "Update text with latest values?") },
            text = { Text(if (arabic) "سيُستبدل النص المعدّل يدويًا بنص القالب «${sessionTemplate.template.name}» مع قيم هذه المشاركة. تعديلاتك اليدوية ستُفقد." else "The hand-edited text is replaced by the \"${sessionTemplate.template.name}\" template text with this share's values. Your manual edits will be lost.") },
            confirmButton = { Button(onClick = { forceTemplate = true; finalTextEdit = null; confirmForceTemplate = false }) { Text(if (arabic) "تحديث النص" else "Update text") } },
            dismissButton = { OutlinedButton(onClick = { confirmForceTemplate = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    pickTimeFor?.let { which ->
        val current = when (which) {
            "opening" -> sessionOpening.ifBlank { sessionTime }
            "iqama" -> sessionIqama.ifBlank { sessionTime }
            else -> sessionTime
        }
        val (h, m) = current.split(":").mapNotNull { it.toIntOrNull() }.let { if (it.size == 2) it[0] to it[1] else 18 to 0 }
        val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTimeFor = null },
            title = {
                Text(
                    if (which == "opening") if (arabic) "وقت فتح الباب" else "Doors open"
                    else if (which == "iqama") if (arabic) "وقت الإقامة" else "Iqama time"
                    else if (isPrayer) if (arabic) "وقت الصلاة" else "Prayer time"
                    else if (arabic) "الوقت" else "Time"
                )
            },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val value = "%02d:%02d".format(Locale.ROOT, state.hour, state.minute)
                    when (which) {
                        "opening" -> sessionOpening = value
                        "iqama" -> sessionIqama = value
                        else -> sessionTime = value
                    }
                    pickTimeFor = null
                }) { Text(if (arabic) "تم" else "OK") }
            },
            dismissButton = { TextButton(onClick = { pickTimeFor = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    if (showPhotoPicker) {
        AlertDialog(
            onDismissRequest = { showPhotoPicker = false },
            title = { Text(if (arabic) "اختيار صورة المنزل" else "Choose the house photo") },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(photoChoice.available.size) { index ->
                        val ref = photoChoice.available[index]
                        val isSelected = ref == selectedPhoto
                        Box(
                            modifier = Modifier
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .padding(4.dp)
                                .clickable {
                                    // remembered for this event (an explicit choice), the place photo itself is untouched
                                    onUpdateEvent(event.copy(invitationPhoto = ref, updatedAt = System.currentTimeMillis()))
                                    includePhoto = true
                                    showPhotoPicker = false
                                }
                        ) {
                            ImagePreview(
                                ref,
                                96,
                                if (arabic) "صورة المكان ${index + 1} من ${photoChoice.available.size}" else "Place photo ${index + 1} of ${photoChoice.available.size}"
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showPhotoPicker = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }

    if (confirmRegenerate) {
        AlertDialog(
            onDismissRequest = { confirmRegenerate = false },
            title = { Text(if (arabic) "استبدال النص المعدّل؟" else "Replace your edited text?") },
            text = { Text(if (arabic) "سيُستبدل النص الذي عدّلته يدويًا بنص القالب الحالي." else "Your hand-edited text will be replaced by the current template text.") },
            confirmButton = {
                Button(onClick = {
                    confirmRegenerate = false
                    val r = regenerate(event)
                    if (r != null) onUpdateEvent(r) else Toast.makeText(context, if (arabic) "القالب غير موجود" else "Template not found", Toast.LENGTH_SHORT).show()
                }) { Text(if (arabic) "استبدال" else "Replace") }
            },
            dismissButton = { OutlinedButton(onClick = { confirmRegenerate = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }
}

/** QR for a saved place (from the existing share options): preview + share image / text with image. */
@Composable
fun PlaceQrDialog(arabic: Boolean, link: String, shareTextValue: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val chooser = if (arabic) "مشاركة عبر" else "Share With"
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (arabic) "رمز QR للموقع" else "Place QR Code", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val ok = QrPreview(arabic, link, 220)
                if (ok) {
                    Text(normalizeMapUrl(link) ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { QrCodes.share(context, QrCodes.savePng(context, normalizeMapUrl(link)!!), shareTextValue, chooser) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (arabic) "مشاركة النص مع رمز QR" else "Share text with QR")
                    }
                    OutlinedButton(onClick = { QrCodes.share(context, QrCodes.savePng(context, normalizeMapUrl(link)!!), null, chooser) }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (arabic) "مشاركة رمز QR كصورة" else "Share QR image")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text(if (arabic) "إغلاق" else "Close") } }
    )
}

// ======================================================================= Templates

private val SAMPLE_VALUES_AR = mapOf(
    "title" to "عنوان المناسبة", "host" to "اسم المستضيف", "day" to "الثلاثاء", "date" to "20 أكتوبر 2026",
    "day_date" to "الثلاثاء 20 أكتوبر 2026", "time" to "6:30 م", "iqama_time" to "6:45 م",
    "opening_time" to "6:00 م", "place_name" to "اسم الموقع", "address" to "العنوان المختصر", "map_link" to "https://maps.app.goo.gl/…",
    "description" to "وصف مختصر", "notes" to "- بند أول\n- بند ثانٍ", "prayer" to "العشائين", "imam" to "عبارة الإمامة",
    "category" to "أماكن", "rating" to "4/5"
)
private val SAMPLE_VALUES_EN = mapOf(
    "title" to "Event title", "host" to "Host name", "day" to "Tuesday", "date" to "October 20, 2026",
    "day_date" to "Tuesday, October 20, 2026", "time" to "6:30 PM", "iqama_time" to "6:45 PM",
    "opening_time" to "6:00 PM", "place_name" to "Place name", "address" to "Short address", "map_link" to "https://maps.app.goo.gl/…",
    "description" to "Short description", "notes" to "- First item\n- Second item", "prayer" to "Maghrib & Isha", "imam" to "Imam line",
    "category" to "Places", "rating" to "4/5"
)

private fun sampleRender(body: String, type: String, english: Boolean): RenderResult =
    renderInvitation(body, if (english) SAMPLE_VALUES_EN else SAMPLE_VALUES_AR, variablesFor(type))

/** Template types offered in the editor: the event types and place sharing. */
private val TEMPLATE_TYPES = EventTypes.all + PLACE_TEMPLATE_TYPE

@Composable
fun TemplateManagerDialog(
    arabic: Boolean,
    /** all stored templates: the seeded defaults and the user's own */
    templates: List<InvitationTemplate>,
    onSaveTemplate: (InvitationTemplate) -> Unit,
    onDeleteTemplate: (InvitationTemplate) -> Unit,
    onClose: () -> Unit
) {
    val ordered = orderedTemplates(templates)
    val defaultTemplates = ordered.filter { isDefaultTemplate(it.id) }
    val customTemplates = ordered.filterNot { isDefaultTemplate(it.id) }
    var editing by remember { mutableStateOf<InvitationTemplate?>(null) }
    var preview by remember { mutableStateOf<Triple<String, String, String>?>(null) } // name, body, type
    var deleting by remember { mutableStateOf<InvitationTemplate?>(null) }
    val lang = if (arabic) "ar" else "en"

    fun newTemplate(type: String, name: String = "", body: String = "", language: String = lang): InvitationTemplate {
        val now = System.currentTimeMillis()
        return InvitationTemplate(newTemplateId(), name, type, language, body, createdAt = now, updatedAt = now)
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (arabic) "القوالب" else "Templates") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { editing = newTemplate(EventTypes.GENERAL) }, modifier = Modifier.weight(1f)) {
                            Text(if (arabic) "+ قالب مناسبة" else "+ Event template")
                        }
                        Button(onClick = { editing = newTemplate(PLACE_TEMPLATE_TYPE) }, modifier = Modifier.weight(1f)) {
                            Text(if (arabic) "+ قالب مكان" else "+ Place template")
                        }
                    }
                    Text(
                        if (arabic) "القوالب الافتراضية تُعدَّل مباشرة، والمناسبات الجديدة تستخدمها كما حفظتها. يمكنك أيضًا إنشاء قالب جديد أو نسخ قالب."
                        else "Default templates are edited directly, and new events use them as you saved them. You can also create a new template or copy one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(if (arabic) "القوالب الافتراضية" else "Default templates", fontWeight = FontWeight.Bold)
                }
                // the stored defaults: edited in place (no copy needed); kept, so they cannot be deleted
                items(defaultTemplates, key = { it.id }) { t ->
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(t.name.ifBlank { if (arabic) "بدون اسم" else "Untitled" }, fontWeight = FontWeight.SemiBold)
                            Text(eventTypeLabel(t.type, arabic) + " — " + (if (t.language == "en") "EN" else "عربي"), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { preview = Triple(t.name, t.body, t.type) }) { Text(if (arabic) "معاينة" else "Preview") }
                                TextButton(onClick = { editing = t }) { Text(if (arabic) "تعديل" else "Edit") }
                                TextButton(onClick = { editing = newTemplate(t.type, t.name + if (arabic) " (نسخة)" else " (copy)", t.body, t.language) }) {
                                    Text(if (arabic) "نسخ" else "Copy")
                                }
                            }
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(if (arabic) "قوالبي" else "My templates", fontWeight = FontWeight.Bold)
                    if (customTemplates.isEmpty()) {
                        Text(if (arabic) "لا توجد قوالب مخصصة بعد" else "No custom templates yet", style = MaterialTheme.typography.bodySmall)
                    }
                }
                items(customTemplates, key = { it.id }) { t ->
                    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(t.name.ifBlank { if (arabic) "بدون اسم" else "Untitled" }, fontWeight = FontWeight.SemiBold)
                            Text(eventTypeLabel(t.type, arabic) + " — " + (if (t.language == "en") "EN" else "عربي"), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { preview = Triple(t.name, t.body, t.type) }) { Text(if (arabic) "معاينة" else "Preview") }
                                TextButton(onClick = { editing = t }) { Text(if (arabic) "تعديل" else "Edit") }
                                TextButton(onClick = { editing = newTemplate(t.type, t.name + if (arabic) " (نسخة)" else " (copy)", t.body, t.language) }) {
                                    Text(if (arabic) "نسخ" else "Copy")
                                }
                                TextButton(onClick = { deleting = t }) { Text(if (arabic) "حذف" else "Delete") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onClose) { Text(if (arabic) "إغلاق" else "Close") } }
    )

    editing?.let { t ->
        TemplateEditorDialog(arabic, t, onCancel = { editing = null }, onSave = { onSaveTemplate(it); editing = null })
    }
    preview?.let { (name, body, type) ->
        val r = sampleRender(body, type, !arabic)
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(name) },
            text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { Text(r.text, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)) } },
            confirmButton = { TextButton(onClick = { preview = null }) { Text(if (arabic) "إغلاق" else "Close") } }
        )
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(if (arabic) "حذف القالب؟" else "Delete template?") },
            text = { Text(if (arabic) "المناسبات التي تستخدمه ستستخدم القالب الافتراضي لنوعها (مع تنبيه)، والنصوص المعدّلة يدويًا تبقى كما هي." else "Events that use it will use the default template of their type (with a notice); hand-edited texts stay as they are.") },
            confirmButton = { Button(onClick = { onDeleteTemplate(t); deleting = null }) { Text(if (arabic) "حذف" else "Delete") } },
            dismissButton = { OutlinedButton(onClick = { deleting = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }
}

/**
 * Editing a template never rewrites a hand-edited invitation; invitations generated from the template follow it.
 * Fields are inserted at the cursor from a menu of readable names; the "{name}" form is shown only as a hint.
 */
@Composable
private fun TemplateEditorDialog(arabic: Boolean, initial: InvitationTemplate, onCancel: () -> Unit, onSave: (InvitationTemplate) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var type by rememberSaveable { mutableStateOf(initial.type) }
    var language by rememberSaveable { mutableStateOf(initial.language) }
    var body by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial.body)) }
    var error by rememberSaveable { mutableStateOf("") }
    var showFields by remember { mutableStateOf(false) }
    // a default template keeps its type and language: events and place shares find it by them
    val fixedTypeAndLanguage = isDefaultTemplate(initial.id)
    // the type row starts scrolled to the template's own type, so the current choice is always visible
    val typeRowState = rememberLazyListState(initialFirstVisibleItemIndex = TEMPLATE_TYPES.indexOf(initial.type).coerceAtLeast(0))
    val known = variablesFor(type)
    val unknown = unknownTemplateVariables(body.text, known)
    val sample = sampleRender(body.text, type, language == "en")

    fun insertField(variable: String) {
        val token = "{$variable}"
        val start = minOf(body.selection.start, body.selection.end).coerceIn(0, body.text.length)
        val end = maxOf(body.selection.start, body.selection.end).coerceIn(0, body.text.length)
        val text = body.text.substring(0, start) + token + body.text.substring(end)
        body = TextFieldValue(text, TextRange(start + token.length))
    }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (type == PLACE_TEMPLATE_TYPE) if (arabic) "قالب مشاركة مكان" else "Place share template" else if (arabic) "قالب دعوة" else "Invitation template") },
        text = {
            LazyColumn {
                item {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (arabic) "اسم القالب" else "Template name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text(if (arabic) "نوع القالب" else "Template type", style = MaterialTheme.typography.bodySmall)
                    if (fixedTypeAndLanguage) {
                        Text(
                            eventTypeLabel(type, arabic) + " — " + (if (language == "en") "English" else "عربي") +
                                if (arabic) " (قالب افتراضي)" else " (default template)",
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        LazyRow(state = typeRowState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TEMPLATE_TYPES) { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(eventTypeLabel(t, arabic)) }) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ar" to "عربي", "en" to "English").forEach { (l, label) -> FilterChip(selected = language == l, onClick = { language = l }, label = { Text(label) }) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(if (arabic) "نص القالب" else "Template text") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        minLines = 8
                    )
                    Box {
                        OutlinedButton(onClick = { showFields = true }) { Text(if (arabic) "+ إدراج حقل" else "+ Insert field") }
                        DropdownMenu(expanded = showFields, onDismissRequest = { showFields = false }) {
                            known.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(variableLabel(v, arabic) + "   {" + v + "}") },
                                    onClick = { insertField(v); showFields = false }
                                )
                            }
                        }
                    }
                    Text(
                        if (arabic) "اكتب أي نص أو تسمية كما تريد (مثل «دخول وقت الصلاة»)، وأدرج الحقول من الزر. السطر الذي حقله فارغ لا يظهر في المشاركة."
                        else "Write any text or labels you like (e.g. \"Prayer time begins\") and insert fields with the button. A line whose field is empty is left out when sharing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (unknown.isNotEmpty()) {
                        Text(
                            (if (arabic) "حقول غير معروفة لهذا النوع لن تظهر: " else "Fields not known for this type will not appear: ") + unknown.joinToString(", ") { "{$it}" },
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(if (arabic) "معاينة بقيم تجريبية" else "Preview with sample values", fontWeight = FontWeight.SemiBold)
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
                        Text(
                            sample.text,
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content)
                        )
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    name.isBlank() -> error = if (arabic) "اكتب اسم القالب" else "Enter a template name"
                    body.text.isBlank() -> error = if (arabic) "اكتب نص القالب" else "Enter the template text"
                    else -> onSave(initial.copy(name = name.trim(), type = type, language = language, body = body.text, updatedAt = System.currentTimeMillis()))
                }
            }) { Text(if (arabic) "حفظ" else "Save") }
        },
        dismissButton = { OutlinedButton(onClick = onCancel) { Text(if (arabic) "إلغاء" else "Cancel") } }
    )
}

/** Accessibility helper for emoji-only labels in this feature. */
fun Modifier.describe(text: String): Modifier = this.semantics { contentDescription = text }
