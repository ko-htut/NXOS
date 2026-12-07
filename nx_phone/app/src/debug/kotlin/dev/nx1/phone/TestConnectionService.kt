package dev.nx1.phone

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log

/**
 * Debug builds only: a call provider that makes fake incoming calls, so the in-call screen can be tested without a
 * network or a caller. Answer / hang up / reject work on the fake connection; nothing reaches the radio.
 *   adb shell am broadcast -n dev.nx1.phone/.TestCallReceiver -a dev.nx1.phone.TEST_REGISTER
 *   adb shell telecom set-phone-account-enabled dev.nx1.phone/dev.nx1.phone.TestConnectionService nxtest 0
 *   adb shell am broadcast -n dev.nx1.phone/.TestCallReceiver -a dev.nx1.phone.TEST_INCOMING
 */
class TestConnectionService : ConnectionService() {
    override fun onCreateIncomingConnection(account: PhoneAccountHandle?, request: ConnectionRequest?): Connection {
        val address = request?.extras?.getParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri::class.java)
            ?: Uri.fromParts("tel", "+959000000001", null)
        return TestConnection().apply {
            setAddress(address, TelecomManager.PRESENTATION_ALLOWED)
            connectionCapabilities = Connection.CAPABILITY_HOLD or Connection.CAPABILITY_SUPPORT_HOLD or Connection.CAPABILITY_MUTE
            setInitializing(); setRinging()
            current = this
            Log.i(TAG, "incoming fake call ringing")
        }
    }

    override fun onCreateIncomingConnectionFailed(account: PhoneAccountHandle?, request: ConnectionRequest?) {
        Log.w(TAG, "incoming connection failed")
    }

    class TestConnection : Connection() {
        override fun onAnswer() { setActive(); Log.i(TAG, "answered") }
        override fun onAnswer(videoState: Int) = onAnswer()
        override fun onReject() { end(DisconnectCause.REJECTED); Log.i(TAG, "rejected") }
        override fun onDisconnect() { end(DisconnectCause.LOCAL); Log.i(TAG, "hung up") }
        override fun onHold() { setOnHold(); Log.i(TAG, "held") }
        override fun onUnhold() { setActive(); Log.i(TAG, "unheld") }
        override fun onPlayDtmfTone(c: Char) { Log.i(TAG, "dtmf $c") }
        fun end(cause: Int) { setDisconnected(DisconnectCause(cause)); destroy(); current = null }
    }

    companion object {
        const val TAG = "NxPhoneTest"
        var current: TestConnection? = null
        fun handle(c: Context) = PhoneAccountHandle(ComponentName(c, TestConnectionService::class.java), "nxtest")
    }
}

class TestCallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val telecom = c.getSystemService(TelecomManager::class.java)
        val handle = TestConnectionService.handle(c)
        runCatching {
            when (intent.action) {
                "dev.nx1.phone.TEST_REGISTER" -> telecom.registerPhoneAccount(PhoneAccount.builder(handle, "NX test calls")
                    .setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER).addSupportedUriScheme(PhoneAccount.SCHEME_TEL).build())
                "dev.nx1.phone.TEST_INCOMING" -> telecom.addNewIncomingCall(handle, Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri.fromParts("tel", intent.getStringExtra("number") ?: "+959000000001", null))
                })
                "dev.nx1.phone.TEST_REMOTE_HANGUP" -> TestConnectionService.current?.end(DisconnectCause.REMOTE)
                "dev.nx1.phone.TEST_UNREGISTER" -> telecom.unregisterPhoneAccount(handle)
            }
            Log.i(TestConnectionService.TAG, "done ${intent.action}")
        }.onFailure { Log.w(TestConnectionService.TAG, "failed ${intent.action}", it) }
    }
}
