package com.example.shareadd

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.shareadd.events.InvitationTemplate
import com.example.shareadd.events.TemplateChoice
import com.example.shareadd.events.placeShareValues
import com.example.shareadd.events.placeTemplateChoices
import com.example.shareadd.events.resolvePlaceTemplate
import com.example.shareadd.events.renderPlaceShare

/*
 * Sharing one saved place (no event needed): the text comes only from a place-sharing template, so nothing is added
 * before or after it. Notices written in the share dialog are for that share only and never stored in the place;
 * the place's private notes are never part of a share.
 */

/** The stored template to use: [templateId] if it is still available, else the stored detailed default. */
fun placeShareTemplate(templates: List<InvitationTemplate>, arabic: Boolean, templateId: String?): TemplateChoice =
    resolvePlaceTemplate(templates, templateId, if (arabic) "ar" else "en").template

/** Share text of [place] with [templateBody]; [notes] = notices for this share only. */
fun placeShareText(place: Place, arabic: Boolean, templateBody: String, notes: String = ""): String =
    renderPlaceShare(
        templateBody,
        placeShareValues(
            placeName = place.placeName,
            shortAddress = place.title,
            description = place.description,
            url = place.url,
            category = if (arabic) place.categoryAr else place.categoryEn,
            rating = place.rating,
            notes = notes
        )
    ).text

/** The place template last used for sharing (a setting on this device; the built-in detailed one when unset). */
fun loadPlaceTemplateId(context: Context): String? =
    context.getSharedPreferences("shareadd_settings", Context.MODE_PRIVATE).getString("placeTemplateId", null)

fun savePlaceTemplateId(context: Context, id: String) {
    context.getSharedPreferences("shareadd_settings", Context.MODE_PRIVATE).edit().putString("placeTemplateId", id).apply()
}

@Composable
internal fun ShareMessagePreview(
    arabic: Boolean,
    text: String,
    editing: Boolean,
    onToggleEditing: () -> Unit,
    onTextChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = onToggleEditing) {
            Text(if (editing) {
                if (arabic) "تم التعديل" else "Done editing"
            } else {
                if (arabic) "تعديل النص" else "Edit text"
            })
        }
        if (editing) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                label = { Text(if (arabic) "نص المشاركة" else "Share message") },
                modifier = Modifier.fillMaxWidth(),
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                minLines = 3,
                maxLines = 6
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            ) {
                Text(
                    text = text,
                    modifier = Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                )
            }
        }
    }
}

@Composable
internal fun SharePhotoToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Share dialog of a place: choose the template, add notices for this share, edit the final text; the text shown is
 * exactly the text shared or copied. Closing it changes nothing (not the place, not the template).
 */
@Composable
fun PlaceShareDialog(
    place: Place,
    arabic: Boolean,
    customTemplates: List<InvitationTemplate>,
    initialTemplateId: String?,
    onDismiss: () -> Unit,
    onShareText: (text: String, templateId: String) -> Unit,
    onCopyText: (text: String, templateId: String) -> Unit,
    onShareImages: (text: String, templateId: String) -> Unit,
    onShowQr: () -> Unit,
    onManageTemplates: () -> Unit
) {
    val choices = placeTemplateChoices(customTemplates, if (arabic) "ar" else "en")
    var templateId by rememberSaveable(place.id) { mutableStateOf(placeShareTemplate(customTemplates, arabic, initialTemplateId).id) }
    var notes by rememberSaveable(place.id) { mutableStateOf("") }
    var editedText by rememberSaveable(place.id) { mutableStateOf<String?>(null) }
    var editedBase by rememberSaveable(place.id) { mutableStateOf("") }
    var pendingTemplateId by rememberSaveable(place.id) { mutableStateOf<String?>(null) }
    var confirmRebuild by rememberSaveable(place.id) { mutableStateOf(false) }
    var editing by rememberSaveable(place.id) { mutableStateOf(false) }
    var showOptions by rememberSaveable(place.id) { mutableStateOf(false) }
    var includePhotos by rememberSaveable(place.id) { mutableStateOf(true) }


    val template = choices.firstOrNull { it.id == templateId } ?: placeShareTemplate(customTemplates, arabic, null)
    val generated = placeShareText(place, arabic, template.body, notes)
    val text = editedText ?: generated
    val editStale = editedText != null && editedBase != generated

    fun chooseTemplate(id: String) {
        if (id == templateId) return
        if (editedText != null) pendingTemplateId = id else templateId = id
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (arabic) "مشاركة المكان" else "Share Place",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(place.placeName, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                ShareMessagePreview(arabic, text, editing, { editing = !editing }) {
                    if (editedText == null) editedBase = generated
                    editedText = it
                }
                if (place.images.isNotEmpty()) {
                    val label = if (arabic) "إرفاق الصور (" + place.images.size + ")" else "Include photos (" + place.images.size + ")"
                    SharePhotoToggle(label, includePhotos) { includePhotos = it }
                }
                if (editStale) {
                    Text(
                        if (arabic) "تغيّر التنويه بعد تعديل النص. يمكنك تعديل النص مجددًا أو استعادة نص القالب."
                        else "The notice changed after you edited the message. Edit the message again or restore the template text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                TextButton(onClick = { showOptions = !showOptions }) {
                    Text(if (showOptions) {
                        if (arabic) "إخفاء خيارات المشاركة" else "Hide share options"
                    } else {
                        if (arabic) "خيارات المشاركة" else "Share options"
                    })
                }
                if (showOptions) {
                    Text(if (arabic) "القالب" else "Template", style = MaterialTheme.typography.bodySmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(choices, key = { it.id }) { c ->
                            FilterChip(selected = template.id == c.id, onClick = { chooseTemplate(c.id) }, label = { Text(c.name) })
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(if (arabic) "تنويه لهذه المشاركة" else "Notice for this share") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                        minLines = 2
                    )
                    if (editedText != null) {
                        TextButton(onClick = { confirmRebuild = true }) {
                            Text(if (arabic) "استعادة نص القالب" else "Restore template text")
                        }
                    }
                    TextButton(onClick = { onCopyText(text, template.id) }) { Text(if (arabic) "نسخ النص" else "Copy text") }
                    TextButton(onClick = onShowQr) { Text(if (arabic) "رمز QR للرابط" else "QR code for the link") }
                    TextButton(onClick = onManageTemplates) { Text(if (arabic) "إدارة القوالب" else "Manage templates") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (includePhotos && place.images.isNotEmpty()) onShareImages(text, template.id)
                else onShareText(text, template.id)
            }) { Text(if (arabic) "مشاركة" else "Share") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (arabic) "إغلاق" else "Close") } }
    )

    pendingTemplateId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingTemplateId = null },
            title = { Text(if (arabic) "استبدال النص؟" else "Replace the text?") },
            text = { Text(if (arabic) "عدّلت نص المشاركة يدويًا. تطبيق قالب آخر يستبدل تعديلاتك." else "You edited the share text. Using another template replaces your edits.") },
            confirmButton = { Button(onClick = { templateId = id; editedText = null; pendingTemplateId = null }) { Text(if (arabic) "استبدال" else "Replace") } },
            dismissButton = { OutlinedButton(onClick = { pendingTemplateId = null }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }
    if (confirmRebuild) {
        AlertDialog(
            onDismissRequest = { confirmRebuild = false },
            title = { Text(if (arabic) "إعادة توليد النص؟" else "Rebuild the text?") },
            text = { Text(if (arabic) "سيُستبدل نصك بنص القالب." else "Your text is replaced by the template text.") },
            confirmButton = { Button(onClick = { editedText = null; confirmRebuild = false }) { Text(if (arabic) "استبدال" else "Replace") } },
            dismissButton = { OutlinedButton(onClick = { confirmRebuild = false }) { Text(if (arabic) "إلغاء" else "Cancel") } }
        )
    }
}
