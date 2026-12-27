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

/**
 * The dashboard as the Today view needs it: unfiltered, unsorted, and tolerant of entries a
 * newer instance writes.
 *
 * The other two readers of this endpoint keep one reminder per plant or one plant's reminders,
 * and both re-sort. This one must do neither, and that difference is what is pinned here.
 */
class NetworkCareOverviewClientTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client(connected: Boolean = true): NetworkCareOverviewClient {
        val http = OkHttpClient()
        val json = NetworkModule.provideJson()
        return NetworkCareOverviewClient(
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

    private suspend fun loaded(): List<DueCare> =
        (client().loadDueCare() as CareOverviewOutcome.Loaded).reminders

    @Test
    fun `reads the tenant's dashboard`() = runTest {
        answer("[]")

        loaded()

        assertEquals("/api/v1/t/demo/care-reminders/dashboard", server.takeRequest().path)
    }

    @Test
    fun `carries the plant and the reminder`() = runTest {
        answer(
            """[{"care_profile_key":"cp1","plant_key":"p1","plant_name":"Thirsty",
                 "species_name":"Monstera deliciosa","reminder_type":"watering",
                 "urgency":"overdue","due_date":"2026-08-11","task_key":null}]""",
        )

        assertEquals(
            DueCare(
                plantKey = "p1",
                plantName = "Thirsty",
                species = "Monstera deliciosa",
                action = CareAction(kind = "watering", urgency = "overdue", dueDate = "2026-08-11"),
            ),
            loaded().single(),
        )
    }

    /**
     * Several reminders of one plant all arrive, and in the order sent — here deliberately not
     * the order the plant list's "most pressing" rule would produce.
     */
    @Test
    fun `keeps every reminder in the instance's order`() = runTest {
        answer(
            """[{"plant_key":"p1","plant_name":"A","reminder_type":"humidity_check",
                 "urgency":"upcoming","due_date":"2026-09-01"},
                {"plant_key":"p2","plant_name":"B","reminder_type":"watering",
                 "urgency":"due_today","due_date":"2026-08-20"},
                {"plant_key":"p1","plant_name":"A","reminder_type":"watering",
                 "urgency":"overdue","due_date":"2026-08-11"}]""",
        )

        assertEquals(
            listOf("p1/humidity_check", "p2/watering", "p1/watering"),
            loaded().map { "${it.plantKey}/${it.action.kind}" },
        )
    }

    /** What a server one release ahead may send: nothing of it is a reason to drop the entry. */
    @Test
    fun `keeps a reminder kind and an urgency this build has never heard of`() = runTest {
        answer(
            """[{"plant_key":"p1","plant_name":"A","reminder_type":"leaf_polishing",
                 "urgency":"someday"}]""",
        )

        val reminder = loaded().single()

        assertEquals("leaf_polishing", reminder.action.kind)
        assertEquals("someday", reminder.action.urgency)
        assertNull(reminder.action.dueDate)
    }

    @Test
    fun `a missing or blank name and species are absent, not empty`() = runTest {
        answer(
            """[{"plant_key":"p1","plant_name":" ","species_name":null,
                 "reminder_type":"watering","urgency":"overdue"}]""",
        )

        val reminder = loaded().single()

        assertNull(reminder.plantName)
        assertNull(reminder.species)
    }

    /** One unreadable entry costs itself. */
    @Test
    fun `drops only the entry it cannot read`() = runTest {
        answer(
            """[{"plant_name":"no key","reminder_type":"watering","urgency":"overdue"},
                {"plant_key":"","plant_name":"blank key","reminder_type":"watering","urgency":"overdue"},
                "not an object",
                {"plant_key":"p2","plant_name":"B","reminder_type":"watering","urgency":"overdue"}]""",
        )

        assertEquals(listOf("p2"), loaded().map { it.plantKey })
    }

    @Test
    fun `an empty dashboard is loaded and empty, not a failure`() = runTest {
        answer("[]")

        assertEquals(CareOverviewOutcome.Loaded(emptyList()), client().loadDueCare())
    }

    @Test
    fun `a refused credential is told apart from an unreachable instance`() = runTest {
        answer("{}", status = 401)
        answer("{}", status = 403)
        answer("{}", status = 500)

        val client = client()

        assertEquals(CareOverviewOutcome.Unauthorized, client.loadDueCare())
        assertEquals(CareOverviewOutcome.Unauthorized, client.loadDueCare())
        assertTrue(client.loadDueCare() is CareOverviewOutcome.Unavailable)
    }

    /** Unlike the plant list, where this endpoint is enrichment, here its failure is the answer. */
    @Test
    fun `an answer that is not a list is a failure`() = runTest {
        answer("""{"detail":"nope"}""")

        assertTrue(client().loadDueCare() is CareOverviewOutcome.Unavailable)
    }

    @Test
    fun `a dropped connection is a failure`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertTrue(client().loadDueCare() is CareOverviewOutcome.Unavailable)
    }

    @Test
    fun `asks nothing while disconnected`() = runTest {
        assertTrue(client(connected = false).loadDueCare() is CareOverviewOutcome.Unavailable)
        assertEquals(0, server.requestCount)
    }
}
