package dev.nx1.phone

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.nx1.common.NxColors
import dev.nx1.common.NxKit

/**
 * The call screen (also over the lock screen): who, the state or the time, and Answer / Decline for a ringing call,
 * or Mute, Keypad, Speaker, Hold and Hang up for a call in progress. Closes when the last call ends.
 */
class InCallActivity : Activity() {
    private lateinit var c: NxColors
    private val handler = Handler(Looper.getMainLooper())
    private var keypadOpen = false
    private lateinit var stateText: TextView
    private val tick = object : Runnable {
        override fun run() { updateState(); handler.postDelayed(this, 1000) }
    }
    private fun dp(v: Number) = NxKit.dp(this, v.toFloat())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
    }

    override fun onResume() {
        super.onResume()
        CallService.listener = { runOnUiThread { render() } }
        render()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun render() {
        val call = CallService.current() ?: run { finish(); return }
        c = NxColors(this)
        NxKit.edgeToEdge(this, c)
        val number = CallService.number(call)
        val name = Calls.name(this, number)
        val ringing = call.details.state == Call.STATE_RINGING
        val audio = CallService.audio
        val muted = audio?.isMuted == true
        val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
        val held = call.details.state == Call.STATE_HOLDING

        stateText = NxKit.text(this, "", 16f, c.muted).apply { gravity = Gravity.CENTER }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            addView(TextView(this@InCallActivity).apply {
                text = (name ?: "#").trim().firstOrNull()?.uppercase() ?: "#"; gravity = Gravity.CENTER
                textSize = 40f; setTextColor(c.onPrimaryContainer); typeface = NxKit.headline(this@InCallActivity)
                background = NxKit.rounded(c.primaryContainer, dp(52).toFloat())
            }, LinearLayout.LayoutParams(dp(104), dp(104)))
            addView(NxKit.text(this@InCallActivity, name ?: number.ifEmpty { getString(R.string.unknown) }, 28f, c.ink, NxKit.headline(this@InCallActivity)).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), dp(16), dp(16), dp(4)); maxLines = 2
            })
            if (name != null) addView(NxKit.text(this@InCallActivity, number, 15f, c.muted).apply { gravity = Gravity.CENTER })
            addView(stateText)
        }

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        if (ringing) {
            bottom.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER
                addView(round(R.drawable.ic_call_end, R.string.decline, c.error, c.onPrimary, 72) { CallService.decline() })
                addView(View(this@InCallActivity), LinearLayout.LayoutParams(dp(64), 1))
                addView(round(R.drawable.ic_call, R.string.answer, c.primary, c.onPrimary, 72) { CallService.answer() })
            })
        } else {
            if (keypadOpen) bottom.addView(dtmfPad(call))
            else bottom.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER
                listOf(Triple(R.drawable.ic_mic_off, R.string.mute, muted) to { CallService.mute(!muted) },
                    Triple(R.drawable.ic_dialpad, R.string.keypad, false) to { keypadOpen = true; render() },
                    Triple(R.drawable.ic_speaker, R.string.speaker, speaker) to { CallService.speaker(!speaker) },
                    Triple(R.drawable.ic_pause, R.string.hold, held) to { if (held) call.unhold() else call.hold() }).forEach { (t, act) ->
                    val (icon, label, on) = t
                    addView(LinearLayout(this@InCallActivity).apply {
                        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                        addView(round(icon, label, if (on) c.primary else c.cardHigh, if (on) c.onPrimary else c.ink, 56) { act() })
                        addView(NxKit.text(this@InCallActivity, getString(label), 12f, c.ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }
            })
            bottom.addView(round(R.drawable.ic_call_end, R.string.hang_up, c.error, c.onPrimary, 72) { CallService.hangUp() },
                LinearLayout.LayoutParams(dp(72), dp(72)).apply { topMargin = dp(28) })
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.page)
            addView(View(this@InCallActivity), LinearLayout.LayoutParams(0, 0, .5f))
            addView(head)
            addView(View(this@InCallActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(24) })
        }
        NxKit.padForBars(root, dp(16))
        setContentView(root)
        updateState()
    }

    private fun updateState() {
        val call = CallService.current() ?: return
        if (!::stateText.isInitialized) return
        stateText.text = when (call.details.state) {
            Call.STATE_RINGING -> getString(R.string.incoming_call)
            Call.STATE_DIALING, Call.STATE_CONNECTING -> getString(R.string.calling)
            Call.STATE_HOLDING -> getString(R.string.on_hold)
            Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> getString(R.string.call_ended)
            Call.STATE_ACTIVE -> call.details.connectTimeMillis.takeIf { it > 0 }
                ?.let { Keys.duration((System.currentTimeMillis() - it) / 1000) } ?: ""
            else -> ""
        }
    }

    private fun round(icon: Int, desc: Int, fill: Int, ink: Int, sizeDp: Int, click: () -> Unit) = ImageView(this).apply {
        setImageDrawable(getDrawable(icon)?.mutate()?.apply { setTint(ink) })
        scaleType = ImageView.ScaleType.CENTER; contentDescription = getString(desc)
        background = NxKit.pressable(fill, dp(sizeDp / 2).toFloat(), ink)
        setOnClickListener { click() }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** Tones during a call (menus: "press 1 for…"). */
    private fun dtmfPad(call: Call) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(36), 0, dp(36), 0)
        listOf("123", "456", "789", "*0#").forEach { row ->
            addView(LinearLayout(this@InCallActivity).apply {
                row.forEachIndexed { k, ch ->
                    addView(NxKit.text(this@InCallActivity, ch.toString(), 24f, c.ink, NxKit.headline(this@InCallActivity)).apply {
                        gravity = Gravity.CENTER
                        background = NxKit.pressable(c.cardHigh, dp(24).toFloat(), c.ink)
                        setOnClickListener { call.playDtmfTone(ch); handler.postDelayed({ call.stopDtmfTone() }, 150) }
                    }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (k > 0) marginStart = dp(12) })
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply { topMargin = dp(8) })
        }
        addView(NxKit.text(this@InCallActivity, getString(R.string.hide_keypad), 14f, c.primary, NxKit.headline(this@InCallActivity)).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
            setOnClickListener { keypadOpen = false; render() }
        })
    }
}
