package dev.nx1.quickstep

/** NX gestures page (NX Settings → Gestures). */
class NxGesturesActivity : NxPage() {
    override fun render() {
        header(getString(R.string.gestures_title), getString(R.string.gestures_subtitle))

        section(getString(R.string.gestures_screen))
        val screen = mutableListOf(
            toggle(getString(R.string.gesture_double_tap_sleep), getString(R.string.gesture_double_tap_sleep_d),
                NxGestures.enabled(this, NxGestures.DOUBLE_TAP_SLEEP)) { NxGestures.set(this, NxGestures.DOUBLE_TAP_SLEEP, it) },
        )
        if (NxGestures.liftToWakeSupported(this)) {
            screen += divider()
            screen += toggle(getString(R.string.gesture_lift_wake), getString(R.string.gesture_lift_wake_d),
                NxGestures.liftToWake(this)) { NxGestures.setLiftToWake(this, it) }
        }
        list.addView(card(*screen.toTypedArray()))

        section(getString(R.string.gestures_motion))
        val motion = mutableListOf(
            toggle(getString(R.string.gesture_flip), getString(R.string.gesture_flip_d),
                NxGestures.enabled(this, NxGestures.FLIP_SILENCE)) { NxGestures.set(this, NxGestures.FLIP_SILENCE, it) },
            divider(),
            toggle(getString(R.string.gesture_shake), getString(R.string.gesture_shake_d),
                NxGestures.enabled(this, NxGestures.SHAKE_TORCH)) { NxGestures.set(this, NxGestures.SHAKE_TORCH, it) },
        )
        if (NxGestures.cameraGestureSupported(this)) {
            motion += divider()
            motion += toggle(getString(R.string.gesture_camera), getString(R.string.gesture_camera_d),
                NxGestures.cameraGesture(this)) { NxGestures.setCameraGesture(this, it) }
        }
        list.addView(card(*motion.toTypedArray()))
        list.addView(note(getString(R.string.gestures_note)))
    }
}
