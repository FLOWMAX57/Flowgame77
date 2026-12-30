package com.flowmax.flowdive

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.flowmax.flowdive.ui.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class NavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** The orb animates forever, so time is advanced by hand. */
    private fun settle() = compose.mainClock.advanceTimeBy(800)

    private fun tab(name: String, title: String) {
        compose.onNodeWithTag("tab-$name").performClick()
        settle()
        compose.onNodeWithTag("title").assertTextEquals(title)
    }

    @Test fun everyTabAndSettingsPageOpens() {
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNodeWithTag("title").assertTextEquals("FLOWDIVE AI")
        tab("VOICE", "المحادثة")
        tab("SCREEN", "الشاشة")
        tab("AUTOMATION", "الإجراءات")
        tab("SETTINGS", "الإعدادات")
        listOf("إعدادات المفتاح", "إعدادات الذكاء", "المحادثات والذاكرة", "الأذونات", "الخصوصية", "حول FLOWDIVE")
            .forEach { page ->
                compose.onNodeWithText(page).performClick()
                settle()
                compose.onNodeWithTag("title").assertTextEquals(page)
                tab("SETTINGS", "الإعدادات")
            }
        tab("HOME", "FLOWDIVE AI")
    }
}
