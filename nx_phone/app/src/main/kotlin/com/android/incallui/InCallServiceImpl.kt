package com.android.incallui

import dev.nx1.phone.CallService

/**
 * NX Phone under the class name Telecom gives the "system dialer" (config_defaultDialer's package +
 * com.android.incallui.InCallServiceImpl). When that package is NX Phone and NX Phone is also the default phone app,
 * Telecom binds only this name, so without it an incoming call had no screen at all (NXIdentity 1.6). With the stock
 * Dialer as the system dialer (NXIdentity 1.7) Telecom ignores it: it has no UI metadata and no
 * CONTROL_INCALL_EXPERIENCE, and binds [CallService] as the default phone app's in-call service instead.
 */
class InCallServiceImpl : CallService()
