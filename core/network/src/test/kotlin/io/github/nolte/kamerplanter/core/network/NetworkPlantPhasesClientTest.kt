package io.github.nolte.kamerplanter.core.network

import io.github.nolte.kamerplanter.core.connection.Connection
import io.github.nolte.kamerplanter.core.connection.Credential
import io.github.nolte.kamerplanter.core.connection.FakeConnectionStore
import io.github.nolte.kamerplanter.core.connection.InMemoryCredentialStore
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

/**
 * Which phases a plant is offered, and how a change is sent and refused.
 *
 * The two sources of phases and the refusals are what can go wrong quietly: falling back to
 * the old growth phases on a failed read offers a path the plant is not on, and a run-owned
 * plant reported as a plain failure leaves its owner without a way on.
 */
class NetworkPlantPhasesClientTest {

    private lateinit var server: MockWebServer
    private val responses = mutableMapOf<String, String>()
    private val statuses = mutableMapOf<String, Int>()
    private val requests = mutableListOf<RecordedRequest>()
    private var isAnswerLost = false

    private val plantPath = "/api/v1/t/demo/plant-instances/p1"
    private val speciesPath = "/api/v1/species/sp-1"
    private val sequencePath = "/api/v1/species/sp-1/phase-sequence"
    private val lifecyclePath = "/api/v1/species/sp-1/lifecycle"
    private val growthPhasesPath = "/api/v1/growth-phases"
    private val transitionPath = "/api/v1/plant-instances/p1/phases/transition"

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(requests) { requests += request }
                val path = request.path.orEmpty().substringBefore('?')
                if (isAnswerLost) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                // A 204 carries no body, and OkHttp refuses one that does.
                if (statuses[path] == 204) return MockResponse().setResponseCode(204)
                return MockResponse()
                    .setResponseCode(statuses[path] ?: 200)
                    .setHeader("Content-Type", "application/json")
                    .setBody(responses[path] ?: "{}")
            }
        }
        server.start()
        givenPlant(phaseKey = "e2")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun client(connection: Boolean = true): NetworkPlantPhasesClient {
        val http = OkHttpClient()
        val json = NetworkModule.provideJson()
        return NetworkPlantPhasesClient(
            apis = InstanceApiFactory(
                httpClient = http,
                json = json,
                tokenRefresh = TokenRefreshAuthenticator(
                    SessionRefresher(http, json, InMemoryCredentialStore(), FakeConnectionStore()),
                ),
            ),
            connections = if (connection) {
                FakeConnectionStore(
                    Connection.ApiKey(baseUrl = server.url("/").toString(), tenantSlug = "demo", keyHint = "…k_x"),
                )
            } else {
                FakeConnectionStore()
            },
            credentials = InMemoryCredentialStore(Credential.ApiKey("kp_sk_x")),
        )
    }

    private fun givenPlant(phaseKey: String?) {
        responses[plantPath] =
            """{"key":"p1","species_key":"sp-1","current_phase_key":${phaseKey?.let { "\"$it\"" } ?: "null"}}"""
    }

    private fun entry(key: String, order: Int, name: String, extra: String = "") =
        """{"key":"$key","sequence_order":$order,$extra
            "phase_definition":{"key":"d-$key","name":"$name","display_name":"$name!",
             "display_name_de":"$name?","typical_duration_days":14}}"""

    /** Out of order on purpose: the order is the instance's numbers, not the list's. */
    private fun givenSequence(withBolting: Boolean = true) {
        responses[sequencePath] = listOfNotNull(
            entry("e3", 3, "harvest"),
            entry("e1", 1, "seedling"),
            entry("e2", 2, "vegetative", extra = "\"override_duration_days\":30,"),
            entry("e9", 9, "bolting", extra = "\"is_off_path\":true,").takeIf { withBolting },
        ).joinToString(",", prefix = """{"key":"s1","name":"leafy","entries":[""", postfix = "]}")
    }

    private suspend fun targets() = (client().targets("p1") as SectionOutcome.Loaded).value

    private suspend fun change() = client().change("p1", "e3", "done growing", isCorrection = false)

    @Test
    fun `the sequence is offered in its order, without the phase the plant stands in`() = runTest {
        givenSequence()

        val targets = targets()

        assertEquals(listOf("seedling", "harvest"), targets.path.map { it.name })
        assertEquals(PhaseTarget("e3", "harvest", "harvest!", "harvest?", typicalDays = 14), targets.path.last())
        assertFalse(targets.isOffPath)
    }

    @Test
    fun `the species' own duration outranks the catalogue's`() = runTest {
        givenSequence()
        givenPlant(phaseKey = "e1")

        assertEquals(30, targets().path.first { it.name == "vegetative" }.typicalDays)
    }

    @Test
    fun `bolting is offered only out of a phase the species declares`() = runTest {
        givenSequence()

        responses[speciesPath] = """{"key":"sp-1","premature_bolting_from_phases":["vegetative"]}"""
        assertEquals("e9", targets().prematureBolting?.key)

        responses[speciesPath] = """{"key":"sp-1","premature_bolting_from_phases":["seedling"]}"""
        assertNull(targets().prematureBolting)

        // An instance from before the declaration existed.
        responses[speciesPath] = """{"key":"sp-1"}"""
        assertNull(targets().prematureBolting)
    }

    @Test
    fun `a failing species read costs the bolting offer and nothing else`() = runTest {
        givenSequence()
        statuses[speciesPath] = 500

        val targets = targets()

        assertNull(targets.prematureBolting)
        assertEquals(2, targets.path.size)
    }

    @Test
    fun `a plant that has bolted is off the path`() = runTest {
        givenSequence()
        givenPlant(phaseKey = "e9")

        assertTrue(targets().isOffPath)
    }

    @Test
    fun `a species without a sequence offers its growth phases`() = runTest {
        responses[sequencePath] = "null"
        responses[lifecyclePath] = """{"key":"lc-1"}"""
        responses[growthPhasesPath] = """
            [{"key":"g2","name":"flowering","display_name":"Flowering","sequence_order":2,"typical_duration_days":60},
             {"key":"g1","name":"vegetative","display_name":"Vegetative","sequence_order":1,"typical_duration_days":30}]
        """.trimIndent()
        givenPlant(phaseKey = "g1")

        assertEquals(listOf("g2"), targets().path.map { it.key })
        assertTrue(requests.any { it.path == "$growthPhasesPath?lifecycle_key=lc-1" })
    }

    @Test
    fun `a species with neither has nothing to offer, which is an answer`() = runTest {
        responses[sequencePath] = "null"
        statuses[lifecyclePath] = 404

        assertEquals(PhaseTargets(), targets())
    }

    @Test
    fun `a failed sequence read does not fall back to the growth phases`() = runTest {
        statuses[sequencePath] = 500

        assertTrue(client().targets("p1") is SectionOutcome.Unavailable)
        assertFalse(requests.any { it.path == lifecyclePath })
    }

    @Test
    fun `a change goes to the connected tenant with everything spelled out`() = runTest {
        assertEquals(PhaseChangeOutcome.Done, change())

        val request = requests.single()
        assertEquals("POST", request.method)
        assertEquals(transitionPath, request.path)
        assertEquals("demo", request.getHeader("X-Active-Tenant"))
        assertEquals(
            """{"target_phase_key":"e3","reason":"done growing","force":false}""",
            request.body.readUtf8(),
        )
    }

    @Test
    fun `only the date that changed is sent`() = runTest {
        val entry = "/api/v1/plant-instances/p1/phases/history/h1"

        client().updateDates("p1", "h1", startedAt = Instant.parse("2026-12-01T07:30:00Z"), endedAt = null)
        client().updateDates("p1", "h1", startedAt = null, endedAt = Instant.parse("2026-12-09T07:30:00Z"))

        assertEquals(listOf("PATCH $entry", "PATCH $entry"), requests.map { "${it.method} ${it.path}" })
        assertEquals(listOf("demo", "demo"), requests.map { it.getHeader("X-Active-Tenant") })
        assertEquals(
            listOf("""{"entered_at":"2026-12-01T07:30:00Z"}""", """{"exited_at":"2026-12-09T07:30:00Z"}"""),
            requests.map { it.body.readUtf8() },
        )
    }

    /** The one refusal of these routes that is not in the instance's own error shape. */
    @Test
    fun `dates in the wrong order come back in the instance's words`() = runTest {
        val entry = "/api/v1/plant-instances/p1/phases/history/h1"
        statuses[entry] = 422
        responses[entry] = """{"detail":"entered_at must be before exited_at"}"""

        assertEquals(
            PhaseChangeOutcome.Failed("entered_at must be before exited_at"),
            client().updateDates("p1", "h1", Instant.EPOCH, null),
        )
    }

    @Test
    fun `an entry is deleted in the connected tenant, and one already gone is a conflict`() = runTest {
        val entry = "/api/v1/plant-instances/p1/phases/history/h1"
        statuses[entry] = 204
        assertEquals(PhaseChangeOutcome.Done, client().deleteEntry("p1", "h1"))
        assertEquals("DELETE", requests.single().method)
        assertEquals("demo", requests.single().getHeader("X-Active-Tenant"))

        statuses[entry] = 404
        assertTrue(client().deleteEntry("p1", "h1") is PhaseChangeOutcome.Conflict)
    }

    @Test
    fun `a plant owned by a run leads to the run's page`() = runTest {
        statuses[transitionPath] = 409
        responses[transitionPath] = """
            {"error_code":"phase.run_owned","message":"Managed by its run.",
             "details":[{"field":"plant_key","reason":"x","run_key":"run 7","plant_key":"p1"}]}
        """.trimIndent()

        assertEquals(
            PhaseChangeOutcome.RunOwned(server.url("/").toString() + "durchlaeufe/planting-runs/run%207"),
            change(),
        )
    }

    @Test
    fun `any other conflict is its own answer`() = runTest {
        statuses[transitionPath] = 409
        responses[transitionPath] = """{"error_code":"WRITE_CONFLICT","message":"Changed meanwhile."}"""

        assertEquals(PhaseChangeOutcome.Conflict("Changed meanwhile."), change())
    }

    @Test
    fun `a refused order comes back in the instance's words`() = runTest {
        statuses[transitionPath] = 422
        responses[transitionPath] =
            """{"error_code":"PHASE_TRANSITION_INVALID","message":"Backward transition not allowed."}"""

        assertEquals(PhaseChangeOutcome.Failed("Backward transition not allowed."), change())
    }

    @Test
    fun `a missing role is told apart from a refused credential`() = runTest {
        statuses[transitionPath] = 403
        assertEquals(PhaseChangeOutcome.NotPermitted, change())

        statuses[transitionPath] = 401
        assertEquals(PhaseChangeOutcome.Unauthorized, change())
    }

    @Test
    fun `a damaged record is not somebody else's change`() = runTest {
        statuses[transitionPath] = 409
        responses[transitionPath] = """{"error_code":"STORED_DOCUMENT_INVALID","message":"Damaged."}"""

        assertEquals(PhaseChangeOutcome.Failed("Damaged."), change())
    }

    /**
     * Sent again after a lost answer, the change would be refused as already made. The read
     * before it matters: OkHttp resends by itself only on a connection already in use.
     */
    @Test
    fun `a change whose answer is lost is not sent twice`() = runTest {
        givenSequence()
        val client = client()
        client.targets("p1")
        isAnswerLost = true

        assertEquals(PhaseChangeOutcome.Unanswered, client.change("p1", "e3", "x", isCorrection = false))
        assertEquals(1, requests.count { it.path == transitionPath })
    }

    @Test
    fun `without a connection nothing is asked`() = runTest {
        assertTrue(client(connection = false).targets("p1") is SectionOutcome.Unavailable)
        assertTrue(
            client(connection = false).change("p1", "e3", "x", isCorrection = false) is PhaseChangeOutcome.Failed,
        )
        assertEquals(0, requests.size)
    }
}
