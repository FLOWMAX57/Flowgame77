package com.flowmax.flowdive

import com.flowmax.flowdive.domain.Action
import com.flowmax.flowdive.domain.ActionFactory
import com.flowmax.flowdive.domain.ActionPolicy
import com.flowmax.flowdive.domain.ActionPolicy.Verdict
import com.flowmax.flowdive.domain.AppMatcher
import com.flowmax.flowdive.domain.InstalledApp
import com.flowmax.flowdive.domain.LocalCommandParser
import com.flowmax.flowdive.gemini.LiveEvent
import com.flowmax.flowdive.gemini.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DomainTest {
    @Test fun parsesArabicCommands() {
        assertEquals(Action.OpenApp("واتساب"), LocalCommandParser.parse("افتح واتساب."))
        assertEquals(Action.Back, LocalCommandParser.parse("ارجع للصفحة السابقة."))
        assertEquals(Action.Scroll(Action.Direction.DOWN), LocalCommandParser.parse("انزل تحت في الصفحة."))
        assertEquals(Action.OpenSettings(), LocalCommandParser.parse("افتح الإعدادات."))
        assertNull(LocalCommandParser.parse("احكي لي قصة"))
    }

    @Test fun matchesArabicAppNames() {
        val apps = listOf(InstalledApp("WhatsApp", "com.whatsapp"), InstalledApp("YouTube", "com.google.android.youtube"))
        assertEquals("com.whatsapp", AppMatcher.find("واتساب", apps)?.packageName)
        assertNull(AppMatcher.find("تطبيق غير موجود", apps))
    }

    @Test fun rejectsInvalidActions() {
        assertNull(ActionFactory.create("format_phone", emptyMap()))
        assertNull(ActionFactory.create("open_url", mapOf("url" to "file:///sdcard")))
        assertNull(ActionFactory.create("scroll", mapOf("direction" to "sideways")))
    }

    @Test fun enforcesSafetyPolicy() {
        assertEquals(Verdict.CONFIRM, ActionPolicy.evaluate(Action.Click("إرسال"), "com.whatsapp", "إرسال"))
        assertEquals(Verdict.CONFIRM, ActionPolicy.evaluate(Action.Click("ok"), "com.shop", "Pay now"))
        assertEquals(Verdict.ALLOW, ActionPolicy.evaluate(Action.TypeText("hi"), "com.whatsapp"))
        assertEquals(Verdict.CONFIRM, ActionPolicy.evaluate(Action.PressEnter, "com.whatsapp"))
        assertEquals(Verdict.ALLOW, ActionPolicy.evaluate(Action.PressEnter, "com.android.chrome"))
        assertEquals(Verdict.BLOCK, ActionPolicy.evaluate(Action.Click("Allow"), "com.android.permissioncontroller", "Allow"))
        assertEquals(Verdict.ALLOW, ActionPolicy.evaluate(Action.Click("Search"), "com.google.android.youtube", "Search"))
    }

    @Test fun parsesServerMessages() {
        val call = """{"toolCall":{"functionCalls":[{"id":"1","name":"open_app","args":{"name":"maps"}}]}}"""
        assertEquals(listOf(LiveEvent.ToolCall("1", "open_app", mapOf("name" to "maps"))), Protocol.parse(call))
        val interrupted = """{"serverContent":{"interrupted":true}}"""
        assertEquals(listOf(LiveEvent.Interrupted), Protocol.parse(interrupted))
    }
}
