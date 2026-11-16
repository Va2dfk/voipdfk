package com.voipdfk.phone.blf

import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.sip.SipEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

object BlfLimits {
    const val MAX = 10
}

/** Ajout/retrait d'une extension dans la sélection BLF, en respectant le plafond. */
fun toggleBlf(current: List<String>, extension: String): List<String> = when {
    extension in current -> current - extension
    current.size >= BlfLimits.MAX -> current
    else -> current + extension
}

/** Différence entre les abonnements actifs et souhaités (jamais plus de MAX souhaités). */
fun blfDiff(active: Set<String>, desired: List<String>): Pair<Set<String>, Set<String>> {
    val want = desired.take(BlfLimits.MAX).toSet()
    return (want - active) to (active - want)
}

/**
 * Maintient exactement les abonnements SUBSCRIBE (dialog/presence) nécessaires :
 * abonne les nouveaux BLF, désabonne les retirés, ne réabonne rien tant que la liste
 * et l'enregistrement ne changent pas. Le rafraîchissement périodique (Expires) est
 * de la responsabilité du moteur SIP.
 */
class BlfSubscriptionManager(
    private val engine: SipEngine,
    private val selection: Flow<List<String>>,
    private val scope: CoroutineScope,
) {
    private val active = mutableSetOf<String>()

    fun start() {
        scope.launch {
            combine(selection, engine.registration) { list, reg -> list to (reg == RegistrationState.Registered) }
                .distinctUntilChanged()
                .collect { (list, registered) ->
                    if (!registered) {
                        // Le moteur abandonne ses abonnements au désenregistrement.
                        active.clear()
                        return@collect
                    }
                    val (add, remove) = blfDiff(active, list)
                    remove.forEach { engine.unsubscribeBlf(it); active -= it }
                    add.forEach { engine.subscribeBlf(it); active += it }
                    check(active.size <= BlfLimits.MAX)
                }
        }
    }
}
