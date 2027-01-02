package io.github.akubaru.cuplik

import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceListTest {
    private val pkg = "io.github.akubaru.cuplik"
    private val cls = "io.github.akubaru.cuplik.CuplikAccessibilityService"
    private val own = "$pkg/$cls"
    private val other = "com.google.android.marvin.talkback/.TalkBackService"

    @Test
    fun `adding keeps other services`() {
        assertEquals("$other:$own", ServiceList.add(other, pkg, cls))
    }

    @Test
    fun `adding to an empty list`() {
        assertEquals(own, ServiceList.add(null, pkg, cls))
        assertEquals(own, ServiceList.add("", pkg, cls))
    }

    @Test
    fun `adding twice does not duplicate`() {
        assertEquals(own, ServiceList.add("$pkg/.CuplikAccessibilityService", pkg, cls))
    }

    @Test
    fun `removing takes out only our service, in either form`() {
        assertEquals(other, ServiceList.remove("$own:$other", pkg, cls))
        assertEquals(other, ServiceList.remove("$other:$pkg/.CuplikAccessibilityService", pkg, cls))
        assertEquals("", ServiceList.remove(own, pkg, cls))
    }

    @Test
    fun `test build name is not confused with the release build`() {
        val proto = "$pkg.proto/$cls"
        assertEquals(proto, ServiceList.remove("$proto:$own", pkg, cls))
    }
}
