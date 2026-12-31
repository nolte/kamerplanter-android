package io.github.nolte.kamerplanter.core.network

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.Credential
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.connection.InMemoryCredentialStore
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The inbox as the backend writes it, read back in this app's terms (R-11). */
class NetworkInboxClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client(connected: Boolean = true): NetworkInboxClient {
        val http = OkHttpClient()
        val json = NetworkModule.provideJson()
        return NetworkInboxClient(
            apis = InstanceApiFactory(
                httpClient = http,
                json = json,
                tokenRefresh = TokenRefreshAuthenticator(
                    SessionRefresher(http, json, InMemoryCredentialStore(), FakeConnectionStore()),
                ),
            ),
            connections = FakeConnectionStore(
                Connection.ApiKey(
                    baseUrl = server.url("/").toString(),
                    tenantSlug = "demo",
                    keyHint = "…k_x",
                ).takeIf { connected },
            ),
            credentials = InMemoryCredentialStore(Credential.ApiKey("kp_sk_x")),
            changes = PlantDataChanges(),
        )
    }

    private fun answer(body: String, status: Int = 200) {
        server.enqueue(
            MockResponse()
                .setResponseCode(status)
                .setHeader("Content-Type", "application/json")
                .setBody(body),
        )
    }

    private fun page(vararg items: String) =
        answer("""{"items":[${items.joinToString()}],"total":${items.size},"unread_count":0}""")

    private suspend fun loaded(): List<InboxEntry> = (client().loadInbox() as InboxOutcome.Loaded).entries

    @Test
    fun `asks for read entries too`() = runTest {
        page()

        loaded()

        assertEquals("/api/v1/t/demo/notifications?offset=0&limit=200", server.takeRequest().path)
    }

    @Test
    fun `reads a care entry`() = runTest {
        page(
            """{"key":"n1","notification_type":"care.watering","title":"Monstera","body":"watering due",
                "data":{"plant_key":"p1","reminder_type":"watering","task_key":"t1",
                        "due_date":"2026-12-31T00:00:00+00:00","action_url":"/pflege"},
                "escalation_level":0,"parent_notification_key":null,"read_at":null,"acted_at":null}""",
        )

        assertEquals(
            InboxEntry(
                key = "n1",
                type = "care.watering",
                title = "Monstera",
                body = "watering due",
                plantKey = "p1",
                careKind = "watering",
                taskKey = "t1",
                dueDate = LocalDate.of(2026, 12, 31),
            ),
            loaded().single(),
        )
    }

    @Test
    fun `reads a raised level, a task on a plant and a frost warning`() = runTest {
        page(
            """{"key":"n1","notification_type":"care.watering.escalation","title":"M","body":"b",
                "data":{"plant_key":"p1","reminder_type":"watering"},
                "escalation_level":2,"parent_notification_key":"n0"}""",
            """{"key":"n2","notification_type":"task.due","title":"Repot","body":"b",
                "data":{"task_key":"t2","entity_key":"p2","entity_type":"plant_instance"}}""",
            """{"key":"n3","notification_type":"task.due","title":"Clean","body":"b",
                "data":{"task_key":"t3","entity_key":"tank1","entity_type":"tank"}}""",
            """{"key":"n4","notification_type":"frost_forecast_warning","title":"Frost warning","body":"b",
                "data":{"site_key":"s1","expected_date":"2027-01-02","min_temp":-2.5}}""",
        )

        val entries = loaded().associateBy { it.key }
        val raised = entries.getValue("n1")
        val frost = entries.getValue("n4")

        assertTrue(raised.isEscalation)
        assertEquals(2, raised.escalationLevel)
        assertEquals("p2", entries.getValue("n2").plantKey)
        assertNull(entries.getValue("n3").plantKey)
        assertEquals("s1", frost.siteKey)
        assertEquals(LocalDate.of(2027, 1, 2), frost.frostDate)
        assertEquals(-2.5, frost.minTemperature!!, 0.0)
    }

    /** The instance decides by the UTC day, whatever offset the value carries. */
    @Test
    fun `reads days in UTC and with or without an offset`() = runTest {
        fun due(date: String) =
            """{"key":"$date","notification_type":"task.due","data":{"due_date":"$date"}}"""
        page(
            due("2026-12-31T00:30:00+02:00"),
            due("2026-12-31T23:30:00"),
            due("2026-12-31"),
            due("soon"),
        )

        assertEquals(
            listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 31), null),
            loaded().map { it.dueDate },
        )
    }

    @Test
    fun `tells read from acted on`() = runTest {
        page(
            """{"key":"n1","notification_type":"task.due","read_at":"2026-12-30T10:00:00Z","acted_at":null}""",
            """{"key":"n2","notification_type":"task.due","read_at":null,"acted_at":"2026-12-30T10:00:00Z"}""",
        )

        val (read, acted) = loaded()

        assertEquals(LocalDate.of(2026, 12, 30), read.readOn)
        assertFalse(read.isActedOn)
        assertNull(acted.readOn)
        assertTrue(acted.isActedOn)
    }

    @Test
    fun `reads on until a page is not full, and lists a repeated entry once`() = runTest {
        fun entry(key: Int) = """{"key":"n$key","notification_type":"task.due"}"""
        page(*Array(200) { entry(it) })
        page(entry(199), entry(200))

        assertEquals(201, loaded().size)
        server.takeRequest()
        assertEquals("/api/v1/t/demo/notifications?offset=200&limit=200", server.takeRequest().path)
    }

    @Test
    fun `drops only the entry it cannot read`() = runTest {
        page(
            """{"notification_type":"task.due"}""",
            """"not an object"""",
            """{"key":"n2","notification_type":"something.new","data":null}""",
        )

        assertEquals(listOf("something.new"), loaded().map { it.type })
    }

    @Test
    fun `a page that fails fails the whole read`() = runTest {
        page(*Array(200) { """{"key":"n$it","notification_type":"task.due"}""" })
        answer("{}", status = 500)

        assertTrue(client().loadInbox() is InboxOutcome.Unavailable)
    }

    @Test
    fun `a refusal, an error and an unreachable instance are told apart`() = runTest {
        answer("{}", status = 401)
        answer("{}", status = 403)
        answer("{}", status = 502)
        val client = client()

        assertEquals(InboxOutcome.Unauthorized, client.loadInbox())
        assertEquals(InboxOutcome.Unauthorized, client.loadInbox())
        assertFalse((client.loadInbox() as InboxOutcome.Unavailable).isUnreachable)
        server.shutdown()
        assertTrue((client.loadInbox() as InboxOutcome.Unavailable).isUnreachable)
    }

    @Test
    fun `tells the plant's own care entry from the one of the morning`() = runTest {
        fun entry(key: String, group: String, type: String = "care.watering") =
            """{"key":"$key","notification_type":"$type","group_key":"$group",
                "data":{"plant_key":"p1","reminder_type":"watering"}}"""
        page(entry("n1", "care.watering:p1"), entry("n2", "care:u1:watering"), entry("n3", "task.due:t1", "task.due"))

        assertEquals(listOf(true, false, false), loaded().map { it.followsCare })
    }

    @Test
    fun `reads open care tasks of both statuses, with the kind in a field or in the name`() = runTest {
        answer(
            """[{"key":"t1","name":"Monstera — watering","reminder_type":"watering","entity_key":"p1",
                 "due_date":"2026-12-31T00:00:00Z"},
                {"key":"t2","name":"A — B — pest_check","entity_key":"p2","due_date":"2027-01-02T00:00:00Z"},
                {"key":"t3","name":"no kind","entity_key":"p3","due_date":"2027-01-02T00:00:00Z"},
                {"key":"t4","name":"no day — watering","entity_key":"p4","due_date":null}]""",
        )
        answer("[]")

        assertEquals(
            listOf(
                OpenCare("t1", "p1", "watering", LocalDate.of(2026, 12, 31)),
                OpenCare("t2", "p2", "pest_check", LocalDate.of(2027, 1, 2)),
            ),
            client().loadOpenCare(),
        )
        assertEquals(
            listOf("pending", "in_progress").map {
                "/api/v1/t/demo/tasks?category=care_reminder&status=$it&offset=0&limit=200"
            },
            List(2) { server.takeRequest().path },
        )
    }

    @Test
    fun `open care that cannot be read in full is absent, not empty`() = runTest {
        answer("[]")
        answer("""{"detail":"down"}""", status = 500)

        assertNull(client().loadOpenCare())
    }

    /** At the instance's address in another Wi-Fi. */
    @Test
    fun `a stranger's refusal is not the instance's`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setHeader("Content-Type", "text/html").setBody("<html>"))

        assertFalse((client().loadInbox() as InboxOutcome.Unavailable).isUnreachable)
    }

    @Test
    fun `reads the quiet hours`() = runTest {
        answer(
            """{"user_key":"u1","quiet_hours":
                {"enabled":true,"start":"22:00","end":"07:00","timezone":"Europe/Berlin"}}""",
        )

        assertEquals(
            QuietHours(true, LocalTime.of(22, 0), LocalTime.of(7, 0), ZoneId.of("Europe/Berlin")),
            client().loadQuietHours(),
        )
        assertEquals("/api/v1/t/demo/notifications/preferences", server.takeRequest().path)
    }

    /** The instance stores what it is given and reads it leniently, so "off" must not be lost here. */
    @Test
    fun `reads quiet hours as leniently as the instance does`() = runTest {
        answer("""{"quiet_hours":{"enabled":false,"start":"22:00","end":"7:00","timezone":"Nowhere"}}""")

        assertEquals(
            QuietHours(false, LocalTime.of(22, 0), LocalTime.of(7, 0), ZoneId.of("Europe/Berlin")),
            client().loadQuietHours(),
        )
    }

    @Test
    fun `quiet hours it cannot read are absent, not off`() = runTest {
        answer("{}", status = 500)
        answer("""{"quiet_hours":{"enabled":true,"start":"late","end":"07:00","timezone":"Europe/Berlin"}}""")
        val client = client()

        assertNull(client.loadQuietHours())
        assertNull(client.loadQuietHours())
    }

    @Test
    fun `confirming names the action and the task`() = runTest {
        answer("{}")

        assertEquals(ActionOutcome.Done, client().confirmCare("n1", "t1"))

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/t/demo/notifications/n1/act?action_id=confirm&task_key=t1", request.path)
    }

    @Test
    fun `snoozing sends the kind and the days`() = runTest {
        answer("{}", status = 201)

        assertEquals(ActionOutcome.Done, client().snoozeCare("p1", "watering", 1))

        val request = server.takeRequest()
        assertEquals("/api/v1/care-reminders/plants/p1/snooze", request.path)
        assertEquals("demo", request.getHeader("X-Active-Tenant"))
        assertEquals("""{"reminder_type":"watering","snooze_days":1}""", request.body.readUtf8())
    }

    /** One request each: an older instance would record a repeated confirmation twice. */
    @Test
    fun `a refused answer is named and not repeated`() = runTest {
        answer("{}", status = 401)
        answer("{}", status = 403)
        answer("{}", status = 422)
        val client = client()

        assertEquals(ActionOutcome.Unauthorized, client.confirmCare("n1", null))
        assertEquals(ActionOutcome.NotPermitted, client.confirmCare("n1", null))
        assertTrue(client.confirmCare("n1", null) is ActionOutcome.Failed)
        assertEquals(3, server.requestCount)
    }

    /** On a connection already in use, OkHttp would by itself send the request a second time. */
    @Test
    fun `an answer lost on the way back is not sent again`() = runTest {
        page()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        answer("{}")
        val client = client()
        client.loadInbox()

        assertTrue(client.confirmCare("n1", "t1") is ActionOutcome.Failed)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `asks nothing while disconnected`() = runTest {
        val client = client(connected = false)

        assertTrue(client.loadInbox() is InboxOutcome.Unavailable)
        assertNull(client.loadQuietHours())
        assertTrue(client.confirmCare("n1", null) is ActionOutcome.Failed)
        assertEquals(0, server.requestCount)
    }
}
