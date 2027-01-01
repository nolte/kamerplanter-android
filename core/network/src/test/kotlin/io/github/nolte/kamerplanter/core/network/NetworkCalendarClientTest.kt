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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

/** The route as a running instance answers it, and what an unreadable answer costs. */
class NetworkCalendarClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client(connected: Boolean = true): NetworkCalendarClient {
        val http = OkHttpClient()
        val json = NetworkModule.provideJson()
        return NetworkCalendarClient(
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

    private suspend fun loaded(vararg entries: String): List<CalendarEntry> {
        answer("""{"events":[${entries.joinToString()}],"total":${entries.size}}""")
        return (client().loadMonth(FEBRUARY) as CalendarOutcome.Loaded).entries
    }

    /** One day more on each side: the instance cuts in UTC, the phone in its own zone. */
    @Test
    fun `asks for the month and a day around it, and only reads`() = runTest {
        loaded()

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/v1/t/demo/calendar/events?start=2027-01-31&end=2027-03-01", request.path)
    }

    @Test
    fun `reads a phase, a forecast, a watering and a task`() = runTest {
        val entries = loaded(
            """{"id":"phase:1","title":"Basil: vegetative","category":"phase_transition","source":"phase_transition",
                "start":"2027-02-02T08:24:28.473923Z","end":"2027-03-02T08:24:28Z","all_day":true,"plant_key":"p1",
                "metadata":{"plant_name":"Basil","status":"projected"}}""",
            """{"id":"wf:1","title":"Basil: Watering","category":"watering_forecast","start":"2027-02-03T09:00:00Z",
                "end":null,"all_day":true,"plant_key":"p1","metadata":{"plant_name":"Basil"}}""",
            """{"id":"water:1","title":"Basil, Mint: Watering","description":"Drained.","category":"feeding",
                "start":"2027-02-04T21:32:02+01:00","end":null,"all_day":false,"plant_key":"p1",
                "metadata":{"volume_liters":1,"plant_names":["Basil","Mint"]}}""",
            """{"id":"task:1","title":"Basil — watering","category":"custom","start":"2027-02-05T00:00:00",
                "all_day":true,"plant_key":null,"metadata":{}}""",
        )

        assertEquals(
            listOf(listOf("Basil"), listOf("Basil"), listOf("Basil", "Mint"), emptyList()),
            entries.map { it.plantNames },
        )
        assertEquals(listOf(true, true, false, true), entries.map { it.isAllDay })
        assertEquals(Instant.parse("2027-03-02T08:24:28Z"), entries[0].end)
        assertEquals(
            CalendarEntry(
                id = "water:1",
                title = "Basil, Mint: Watering",
                description = "Drained.",
                category = "feeding",
                start = Instant.parse("2027-02-04T20:32:02Z"),
                end = null,
                isAllDay = false,
                plantKey = "p1",
                plantNames = listOf("Basil", "Mint"),
            ),
            entries[2],
        )
        assertEquals(Instant.parse("2027-02-05T00:00:00Z"), entries[3].start)
        assertNull(entries[3].plantKey)
    }

    @Test
    fun `an entry without a category is filed under the one for everything else`() = runTest {
        val entries = loaded(
            """{"id":"a","start":"2027-02-05T00:00:00Z"}""",
            """{"id":"b","start":"2027-02-05T00:00:00Z","category":" "}""",
            """{"id":"c","start":"2027-02-05T00:00:00Z","category":"moon_phase"}""",
        )
        assertEquals(listOf(CATEGORY_CUSTOM, CATEGORY_CUSTOM, "moon_phase"), entries.map { it.category })
    }

    @Test
    fun `an entry without a readable start costs only itself`() = runTest {
        val entries = loaded(
            """{"id":"none","start":null}""",
            """{"id":"odd","start":"soon"}""",
            """"nonsense"""",
            """{"id":"bare","start":"2027-02-05T00:00:00Z","metadata":null}""",
        )

        assertEquals(listOf("bare"), entries.map { it.id })
    }

    @Test
    fun `a refused credential is told apart from a failure`() = runTest {
        listOf(401, 403).forEach {
            answer("{}", status = it)
            assertEquals(CalendarOutcome.Unauthorized, client().loadMonth(FEBRUARY))
        }
        // A router in a foreign Wi-Fi, holding the instance's address.
        server.enqueue(MockResponse().setResponseCode(403).setHeader("Content-Type", "text/html").setBody("no"))
        assertTrue(client().loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
        answer("{}", status = 500)
        assertTrue(client().loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
    }

    @Test
    fun `an answer that is no calendar is a failure, not an empty month`() = runTest {
        answer("{}")
        assertTrue(client().loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
        answer("<html></html>")
        assertTrue(client().loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
    }

    @Test
    fun `no connection and a lost one are failures`() = runTest {
        assertTrue(client(connected = false).loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertTrue(client().loadMonth(FEBRUARY) is CalendarOutcome.Unavailable)
    }

    private companion object {
        val FEBRUARY: YearMonth = YearMonth.of(2027, 2)
    }
}
