package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeConnectClientTest {

    private val device = "homeconnect.0.BOSCH-WAV28G43-68A40E96C704"
    private val ids = listOf(
        "$device.status.BSH_Common_Status_OperationState",
        "$device.general.type",
        "$device.programs.active.options.BSH_Common_Option_ProgramProgress",
        "$device.programs.active.options.BSH_Common_Option_RemainingProgramTime",
    )

    private fun bulk(operationState: String, type: String, progress: Int?, remaining: Int?) = """
        [
          {"id": "${ids[0]}", "val": "BSH.Common.EnumType.OperationState.$operationState"},
          {"id": "${ids[1]}", "val": "$type"},
          {"id": "${ids[2]}", "val": ${progress ?: "null"}},
          {"id": "${ids[3]}", "val": ${remaining ?: "null"}}
        ]
    """.trimIndent()

    @Test
    fun requests_all_states_and_maps_running_washer() = runTest {
        var requested: String? = null
        val client = HomeConnectClient("http://maxi:8087") { url -> requested = url; bulk("Run", "Washer", 93, 600) }
        val status = client.status(device)
        assertEquals("http://maxi:8087/getBulk/${ids.joinToString(",")}/", requested)
        assertEquals(
            DeviceStatus(running = true, progress = 93, remainingSeconds = 600, phaseIcon = AppliancePhase.Spin.icon),
            status,
        )
    }

    @Test
    fun ready_and_off_states_are_not_running() = runTest {
        val client = HomeConnectClient("http://maxi:8087") { bulk("Ready", "Dishwasher", 0, 9180) }
        assertEquals(false, client.status(device).running)
    }

    @Test
    fun garbage_values_degrade_to_zero_instead_of_throwing() = runTest {
        val client = HomeConnectClient("http://maxi:8087") {
            """[{"id": "${ids[2]}", "val": "NaN"}, {"id": "${ids[3]}", "val": "garbage"}]"""
        }
        val status = client.status(device)
        assertEquals(0, status.progress)
        assertEquals(0, status.remainingSeconds)
        assertEquals(false, status.running)
    }

    @Test
    fun pause_and_delayed_start_count_as_running() = runTest {
        val client = HomeConnectClient("http://maxi:8087") { bulk("Pause", "Washer", 20, 300) }
        assertEquals(true, client.status(device).running)
    }

    @Test
    fun missing_values_degrade_to_zero_progress() = runTest {
        val client = HomeConnectClient("http://maxi:8087") { bulk("Run", "Dishwasher", null, null) }
        val status = client.status(device)
        assertEquals(DeviceStatus(running = true, progress = 0, remainingSeconds = 0, phaseIcon = AppliancePhase.Rinse.icon), status)
    }
}

class HomeConnectMessagesTest {

    private val dishwasher = "homeconnect.0.014050538281000300"
    private val washer = "homeconnect.0.BOSCH-WAV28G43-68A40E96C704"

    private fun client(search: String, names: String, events: String) =
        HomeConnectClient("http://maxi:8087") { url ->
            when {
                url.contains("/search") -> search
                url.contains("general.name") -> names
                else -> events
            }
        }

    @Test fun present_events_become_warnings_with_device_name() = runTest {
        val event = "$dishwasher.events.Dishcare_Dishwasher_Event_MachineCareAndFilterCleaningReminder"
        val client = client(
            """["$event","$dishwasher.status.BSH_Common_Status_OperationState"]""",
            """[{"id":"$dishwasher.general.name","val":"Geschirrspüler SBH6TCX01E"}]""",
            """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Present"}]""",
        )
        assertEquals(
            listOf(Meldung("Geschirrspüler", "Maschinenpflege / Filter reinigen", Severity.Warning)),
            client.messages(),
        )
    }

    @Test fun off_events_and_garbage_are_ignored() = runTest {
        val event = "$dishwasher.events.Dishcare_Dishwasher_Event_SaltNearlyEmpty"
        val client = client(
            """["$event"]""",
            """[{"id":"$dishwasher.general.name","val":"Geschirrspüler SBH6TCX01E"}]""",
            """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Off"},{"id":"$event","val":null}]""",
        )
        assertEquals(emptyList<Meldung>(), client.messages())
    }

    @Test fun aborted_program_is_an_error_and_unknown_events_fall_back_to_the_suffix() = runTest {
        val client = client(
            """["$washer.events.BSH_Common_Event_ProgramAborted","$washer.events.BSH_Common_Event_NewThing"]""",
            """[{"id":"$washer.general.name","val":"Waschmaschine WAV28G43"}]""",
            """[
              {"id":"$washer.events.BSH_Common_Event_ProgramAborted","val":"BSH.Common.EnumType.EventPresentState.Present"},
              {"id":"$washer.events.BSH_Common_Event_NewThing","val":"BSH.Common.EnumType.EventPresentState.Present"}
            ]""",
        )
        assertEquals(
            listOf(
                Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
                Meldung("Waschmaschine", "New Thing", Severity.Warning),
            ),
            client.messages(),
        )
    }

    @Test fun device_without_name_falls_back_to_the_serial() = runTest {
        val event = "$dishwasher.events.Dishcare_Dishwasher_Event_RinseAidNearlyEmpty"
        val client = client(
            """["$event"]""",
            "[]",
            """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Present"}]""",
        )
        assertEquals(listOf(Meldung("014050538281000300", "Klarspüler fast leer", Severity.Warning)), client.messages())
    }

    @Test fun blank_device_name_falls_back_to_the_serial() = runTest {
        val event = "$dishwasher.events.Dishcare_Dishwasher_Event_RinseAidNearlyEmpty"
        val client = client(
            """["$event"]""",
            """[{"id":"$dishwasher.general.name","val":"   "}]""",
            """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Present"}]""",
        )
        assertEquals(listOf(Meldung("014050538281000300", "Klarspüler fast leer", Severity.Warning)), client.messages())
    }

    @Test fun appliance_name_strips_the_model_token() = runTest {
        assertEquals("Waschmaschine", applianceName("Waschmaschine WAV28G43"))
        assertEquals("Waschmaschine", applianceName("Waschmaschine"))
    }
}

class AppliancePhaseTest {

    @Test
    fun washer_phases_follow_progress() {
        assertEquals(AppliancePhase.Wash, phaseFor(ApplianceType.Washer, 30))
        assertEquals(AppliancePhase.Rinse, phaseFor(ApplianceType.Washer, 60))
        assertEquals(AppliancePhase.Spin, phaseFor(ApplianceType.Washer, 90))
    }

    @Test
    fun washer_dryer_adds_a_drying_phase() {
        assertEquals(AppliancePhase.Spin, phaseFor(ApplianceType.WasherDryer, 70))
        assertEquals(AppliancePhase.Dry, phaseFor(ApplianceType.WasherDryer, 90))
    }

    @Test
    fun dishwasher_rinses_then_dries() {
        assertEquals(AppliancePhase.Rinse, phaseFor(ApplianceType.Dishwasher, 40))
        assertEquals(AppliancePhase.Dry, phaseFor(ApplianceType.Dishwasher, 85))
    }

    @Test
    fun remaining_time_is_whole_minutes() {
        assertEquals("noch 1 min", remainingText(61))
        assertEquals("noch 25 min", remainingText(1500))
        assertEquals("noch 1:20 h", remainingText(4800))
    }

    @Test
    fun end_time_is_a_clock_time() {
        assertEquals("18:45", endTimeText(600, LocalDateTime.of(2026, 12, 25, 18, 35)))
    }

    @Test
    fun end_time_shows_day_offset_for_multi_day_runs() {
        assertEquals("17:01 (+2)", endTimeText(47 * 3600, LocalDateTime.of(2026, 12, 29, 18, 1)))
    }
}
