package com.voipdfk.phone.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.IconCompat
import com.voipdfk.phone.R
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.sip.BlfState
import com.voipdfk.phone.ui.components.blfColor
import com.voipdfk.phone.ui.screens.dialable
import com.voipdfk.phone.ui.theme.Turquoise

/** Icône teintée pour l'écran de l'auto (l'hôte peut ajuster la couleur pour le contraste). */
fun carIcon(context: CarContext, res: Int, argb: Int = Turquoise.toArgb()): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(context, res)).setTint(CarColor.createCustom(argb, argb)).build()

/** Icône d'un contact à la couleur de son état BLF, comme dans l'app. */
fun contactIcon(context: CarContext, state: BlfState?): CarIcon =
    carIcon(context, R.drawable.ic_car_person, blfColor(state ?: BlfState.UNKNOWN).toArgb())

/**
 * Composer un numéro sur l'écran de l'auto avec le clavier de la voiture.
 * L'hôte Android Auto dessine le clavier et ne l'affiche qu'à l'arrêt (règle de l'auto, pas la nôtre).
 * Sous la barre : « Appeler <numéro> » puis les contacts de l'annuaire qui correspondent.
 */
class CarDialScreen(
    carContext: CarContext,
    private val contacts: List<Contact>,
    private val states: Map<String, BlfState>,
    private val onCall: (String) -> Unit,
) : Screen(carContext) {
    private var text = ""

    private fun call(number: String) {
        if (number.isEmpty()) return
        screenManager.pop()
        onCall(number)
    }

    override fun onGetTemplate(): Template {
        val number = dialable(text)
        val list = ItemList.Builder()
        // La touche Entrée n'existe pas sur toutes les autos (ni au DHU) : ligne à toucher.
        // Numéro de l'annuaire : son nom sous « Appeler 1012 ».
        val known = contacts.firstOrNull { it.entry.extension == number }
        if (number.isNotEmpty()) list.addItem(
            Row.Builder().setTitle("${carContext.getString(R.string.call)} $number")
                .apply { known?.let { addText(contactName(it)) } }
                .setImage(carIcon(carContext, R.drawable.ic_car_call)).setOnClickListener { call(number) }.build()
        )
        CarDialList.matches(contacts, text, MAX_SUGGESTIONS).filter { it.entry.extension != number }.forEach { c ->
            list.addItem(Row.Builder().setTitle(contactName(c)).addText(c.entry.extension)
                .setImage(contactIcon(carContext, states[c.entry.extension]))
                .setOnClickListener { call(c.entry.extension) }.build())
        }
        return SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(newText: String) {
                if (newText != text) { text = newText; invalidate() }
            }
            override fun onSearchSubmitted(newText: String) = call(dialable(newText))
        })
            .setInitialSearchText(text)
            .setSearchHint(carContext.getString(R.string.dial_hint))
            .setShowKeyboardByDefault(true)
            .setHeaderAction(Action.BACK)
            .setItemList(list.build())
            .build()
    }

    private fun contactName(c: Contact) = c.displayName.ifBlank { c.entry.callsign }.ifBlank { c.entry.extension }

    private companion object {
        // shortcut: 5 suggestions, sous la limite garantie de 6 lignes (API voiture 1) avec la ligne « Appeler ».
        const val MAX_SUGGESTIONS = 5
    }
}
