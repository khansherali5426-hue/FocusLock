package com.focuslock.app.service

import android.telecom.Call
import android.telecom.CallScreeningService
import com.focuslock.app.lockdown.Store
import com.focuslock.app.lockdown.normalizeNumber

/**
 * The emergency-call gate. The system binds this service for every incoming
 * and outgoing call while FocusLock holds the call-screening role
 * (ROLE_CALL_SCREENING, requested from the Permissions card).
 *
 * Rules while a session is running:
 *  - incoming calls: allowed only from the whitelist (plus short emergency
 *    codes such as 112/100, which always pass);
 *  - outgoing calls: allowed only from the whitelist when the
 *    "block outgoing" toggle is on. (The platform ignores the response for
 *    outgoing calls on stock Android — the README documents this; during a
 *    full lockdown the touch and key filter makes reaching the dialer
 *    impossible in the first place.)
 *  - outside a session every call passes untouched: FocusLock never filters
 *    your normal calls.
 *
 * Every call MUST get a respondToCall() within 5 seconds or the platform
 * stops ringing — this implementation only does in-memory lookups.
 *
 * Builder method note: Android 17 (API 37) renamed CallResponse.Builder's
 * blocking setters (setShouldDisallowCall → setDisallowCall). Both names are
 * tried reflectively so the same APK works on older runtimes too.
 */
class CallScreeningServiceImpl : CallScreeningService() {

    override fun onScreenCall(details: Call.Details) {
        val response = CallResponse.Builder()
        val session = Store.session.value

        if (session == null) {
            setBlocking(response, false)
            respondToCall(details, response.build())
            return
        }

        val number = normalizeNumber(details.handle?.schemeSpecificPart)
        val incoming = details.callDirection == Call.Details.DIRECTION_INCOMING

        val allowed = when {
            // Short codes (112, 100, 108 …) are emergency services: never block.
            number != null && number.length <= 5 -> true

            incoming -> number != null && number in whitelistNumbers()

            else -> !Store.blockOutgoing.value ||
                number == null ||
                number in whitelistNumbers()
        }

        setBlocking(response, !allowed)
        respondToCall(details, response.build())
    }

    /** setDisallowCall (API 37+) with fallback to setShouldDisallowCall. */
    private fun setBlocking(builder: CallResponse.Builder, block: Boolean) {
        for (name in arrayOf("setDisallowCall", "setShouldDisallowCall")) {
            try {
                val m = builder.javaClass.getMethod(name, Boolean::class.javaPrimitiveType)
                m.invoke(builder, block)
                return
            } catch (_: NoSuchMethodException) {
                // try the next name
            } catch (_: Exception) {
                return
            }
        }
    }

    private fun whitelistNumbers(): Set<String> =
        Store.whitelist.value.mapNotNull { normalizeNumber(it.number) }.toSet()
}
