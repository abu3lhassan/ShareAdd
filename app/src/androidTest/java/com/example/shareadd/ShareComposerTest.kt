package com.example.shareadd

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.example.shareadd.events.InvitationPreviewDialog
import com.example.shareadd.events.ShareEvent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class ShareComposerTest {
    @get:Rule val compose = createComposeRule()

    private fun place(images: List<String>) = Place(
        id = "fixture", placeName = "Share fixture", title = "Building 12",
        url = "https://example.invalid", description = "", privateNotes = "",
        categoryAr = "", categoryEn = "", images = images, rating = 0,
        favorite = false, pinned = false, createdAt = 1L, updatedAt = 1L
    )

    @Test
    fun placeUsesPhotoByDefaultAndOffersTextOnly() {
        val sent = mutableListOf<Pair<Boolean, String>>()
        compose.setContent {
            MaterialTheme {
                PlaceShareDialog(
                    place(listOf("fixture.png")), false, emptyList(), null, {},
                    onShareText = { text, _ -> sent.add(false to text) },
                    onCopyText = { _, _ -> },
                    onShareImages = { text, _ -> sent.add(true to text) },
                    onShowQr = {}, onManageTemplates = {}
                )
            }
        }
        compose.onNodeWithText("Include photos (1)").assertIsOn()
        compose.onNodeWithText("Manage templates").assertDoesNotExist()
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithText("Include photos (1)").performClick().assertIsOff()
        compose.onNodeWithText("Share").performClick()
        compose.runOnIdle { assertEquals(listOf(true, false), sent.map { it.first }) }
        compose.onNodeWithText("Edit text").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("Edited message")
        compose.onNodeWithText("Done editing").performClick()
        compose.onNodeWithText("Edited message").assertExists()
        compose.onNodeWithText("Share").performClick()
        compose.runOnIdle { assertEquals(false to "Edited message", sent.last()) }
    }

    @Test
    fun invitationOffersAvailablePhotoAndKeepsAdvancedOptionsCollapsed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photo = File.createTempFile("share-composer-", ".png", getShareAddImagesDir(context))
        try {
            compose.setContent {
                MaterialTheme {
                    InvitationPreviewDialog(
                        arabic = false,
                        event = ShareEvent(id = "event", title = "Share fixture", placeId = "fixture"),
                        places = listOf(place(listOf(photo.absolutePath))),
                        customTemplates = emptyList(),
                        onClose = {},
                        onUpdateEvent = {}
                    )
                }
            }
            compose.onNodeWithText("Include photo").assertIsOn()
            compose.onNodeWithText("Date and times for this share").assertDoesNotExist()
            compose.onNodeWithText("Include photo").performClick().assertIsOff()
            compose.onNodeWithText("Edit text").performClick()
            compose.onNodeWithText("Done editing").assertExists()
        } finally {
            photo.delete()
        }
    }
}
