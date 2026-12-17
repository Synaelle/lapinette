// SPDX-License-Identifier: GPL-3.0-or-later

package com.synaelle.lapinette

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.synaelle.lapinette.lib.Clock
import com.synaelle.lapinette.lib.Look
import com.synaelle.lapinette.lib.Offline
import com.synaelle.lapinette.lib.Server
import com.synaelle.lapinette.lib.State
import com.synaelle.lapinette.lib.connect
import com.synaelle.lapinette.lib.disconnect
import com.synaelle.lapinette.lib.replaceToken
import com.synaelle.lapinette.lib.syncSummary
import java.net.URI
import java.net.URISyntaxException

/** Settings: the look, the clock and the server to sync with. */
class SettingsActivity : Activity() {
    private lateinit var ui: Ui
    private lateinit var page: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private var busy = false
    private var changingToken = false
    private var error: String? = null

    // what was typed stays through a check that fails
    private var address = ""
    private var token = ""
    private val render: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = applyLook(Lapinette.read(this).look)
        page = ui.column().apply { setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(24)) }
        val back = ui.iconButton(R.drawable.ic_arrow_left, "Back") { finish() }
        val heading = ui.text("Settings", 20, face = Type.bold).apply { heading() }
        val header = ui.row(back, heading).apply { setPadding(ui.dp(8), 0, ui.dp(16), 0) }
        back.layoutParams = LinearLayout.LayoutParams(ui.dp(CONTROL), ui.dp(CONTROL))
        heading.layoutParams = weighted().margins(ui, start = 4)
        val scroll = ScrollView(this).apply {
            addView(page)
            isVerticalScrollBarEnabled = false
        }
        val root = ui.column(header, scroll).apply {
            header.layoutParams = wide(ui.dp(60))
            scroll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            padForBars()
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Lapinette.listen(render)
        render()
    }

    override fun onPause() {
        super.onPause()
        Lapinette.unlisten(render)
    }

    private fun section(title: String) {
        page.addView(ui.text(title, 16, ui.palette.plain.muted).apply { heading() }, wide().margins(ui, top = 24, bottom = 8))
    }

    private fun paragraph(text: String, color: Int = ui.palette.plain.text): TextView =
        ui.text(text, 16, color).also { page.addView(it, wide().margins(ui, bottom = 8)) }

    private fun buttons(vararg buttons: Button) {
        val row = ui.row()
        for (button in buttons) row.addView(button, wrap().margins(ui, end = 8))
        page.addView(row, wide())
    }

    private fun change(change: (State) -> Unit) {
        Lapinette.change(this, syncAfter = false, change = change)
    }

    private fun render() {
        val state = Lapinette.read(this)
        page.removeAllViews()
        renderLooks()
        renderClock(state)
        renderServer(state)
        renderBattery()
    }

    private fun renderLooks() {
        val row = ui.row()
        for (look in Look.entries) {
            val chosen = look == ui.look
            val option = FrameLayout(this).apply {
                setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5))
                addView(LookPreview(ui, look))
                background = ui.box(ui.palette.card, if (chosen) ui.palette.accent else null, CARD_RADIUS, 2)
                contentDescription = look.name.lowercase().replaceFirstChar { it.uppercase() }
                isSelected = chosen
                setOnClickListener {
                    if (chosen) return@setOnClickListener
                    change { it.look = look }
                    recreate()
                }
                isFocusable = true
            }
            row.addView(option, weighted().margins(ui, start = if (look == Look.POCKET) 0 else 8))
        }
        page.addView(row, wide())
    }

    private fun renderClock(state: State) {
        section("Clock")
        val row = ui.row().apply { background = ui.box(ui.palette.entry) }
        for ((clock, label) in listOf(Clock.H24 to "24-hour", Clock.H12 to "12-hour")) {
            val chosen = clock == state.clock
            val option = ui.button(label) { change { it.clock = clock } }.apply {
                isSelected = chosen
                background = ui.pressable(if (chosen) ui.palette.plain.button else 0)
                setTextColor(if (chosen) ui.palette.plain.text else ui.palette.plain.muted)
            }
            row.addView(option, LinearLayout.LayoutParams(0, ui.dp(CONTROL), 1f))
        }
        page.addView(row, wide())
    }

    /** Some phones stop the alarms and the syncs of apps under battery optimization. */
    @SuppressLint("BatteryLife")
    private fun renderBattery() {
        if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) return
        section("Battery optimization")
        buttons(
            ui.button("Turn off") {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                )
            },
        )
    }

    /** The address as typed, or null when it is not an http(s) address. */
    private fun normalized(address: String): String? = try {
        val uri = URI(address.trim())
        if (uri.scheme != "https" && uri.scheme != "http" || uri.host == null) {
            null
        } else {
            val port = if (uri.port == -1) "" else ":${uri.port}"
            // the API's own /v1 is added when asking, so an address copied with it still works
            "${uri.scheme}://${uri.host}$port${uri.rawPath ?: ""}".trimEnd('/').removeSuffix("/v1")
        }
    } catch (_: URISyntaxException) {
        null
    }

    private fun fail(problem: String) {
        error = problem
        render()
    }

    /** Asks the server whose token this is, on a background thread. */
    private fun checkToken(server: Server, done: (Server) -> Unit) {
        busy = true
        error = null
        render()
        Lapinette.inBackground {
            var named: Server? = null
            val problem = try {
                val answer = HttpTransport().request(server, "GET", "/v1/token", null)
                val name = answer.data?.optString("name")?.takeIf { it.isNotEmpty() }
                when {
                    answer.status == 401 -> "The server refused this token. (SERVER-TOKEN)"
                    answer.status != 200 || name == null -> "This is not a Lapinette server. (SERVER-${answer.status})"
                    else -> {
                        named = server.copy(name = name)
                        null
                    }
                }
            } catch (_: Offline) {
                "The server could not be reached. Check the address. (SERVER-OFFLINE)"
            }
            main.post {
                busy = false
                error = problem
                named?.let {
                    address = ""
                    token = ""
                    changingToken = false
                    done(it)
                }
                render()
            }
        }
    }

    private fun renderServer(state: State) {
        section("Server")
        val server = state.server
        if (server != null) {
            paragraph(server.url).typeface = Type.bold
            val (tone, text) = syncSummary(state, System.currentTimeMillis())
            paragraph(text, if (tone.code != null) ui.palette.plain.error else ui.palette.plain.muted)
                .accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            val syncNow = ui.button(if (busy) "Syncing…" else "Sync now") { syncNow() }
            val newToken = ui.button("New token") {
                changingToken = !changingToken
                render()
            }
            val leave = ui.button("Disconnect") {
                change { disconnect(it) }
                SyncJob.schedule(this)
            }
            buttons(syncNow, newToken, leave)
            for (button in listOf(syncNow, newToken, leave)) {
                button.isEnabled = !busy
                button.setPadding(ui.dp(12), 0, ui.dp(12), 0)
            }
        }
        if (server == null || changingToken) renderConnect(server)
        error?.let { paragraph(it, ui.palette.plain.error).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE }
    }

    private fun renderConnect(server: Server?) {
        if (server == null) {
            labelled("Address", "https://example.com/lapinette", address, InputType.TYPE_TEXT_VARIATION_URI) { address = it }
        }
        val tokenField = labelled("Token", "", token, InputType.TYPE_TEXT_VARIATION_PASSWORD) { token = it }
        val connect = ui.button(if (busy) "Connecting…" else "Connect") { submit(server) }
        ui.emphasize(connect, ui.palette.plain, main = true)
        connect.isEnabled = !busy
        tokenField.onEnter { submit(server) }
        buttons(connect)
    }

    private fun submit(server: Server?) {
        // it would cover the answer
        page.hideKeyboard()
        val url = server?.url ?: normalized(address)
        when {
            url == null -> fail("Enter the server address, like https://example.com/lapinette")
            token.isBlank() -> fail("Paste the token made on the server")
            else -> checkToken(Server(url, token.trim(), "")) { named ->
                change { if (server == null) connect(it, named) else replaceToken(it, named) }
                SyncJob.schedule(this)
                Lapinette.sync(this)
            }
        }
    }

    private fun syncNow() {
        busy = true
        render()
        Lapinette.sync(this) {
            main.post {
                busy = false
                render()
            }
        }
    }

    private fun labelled(label: String, hint: String, value: String, variation: Int, write: (String) -> Unit): EditText {
        val field = ui.field(hint, entry = true).apply {
            contentDescription = label
            inputType = InputType.TYPE_CLASS_TEXT or variation
            typeface = Type.medium
            setText(value)
            onText(write)
        }
        val caption = ui.text(label, 14, ui.palette.plain.muted).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        page.addView(caption, wide().margins(ui, top = 8, bottom = 4))
        page.addView(field, wide().margins(ui, bottom = 8))
        return field
    }
}
