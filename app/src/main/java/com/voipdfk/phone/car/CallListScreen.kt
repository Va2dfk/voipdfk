package com.voipdfk.phone.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Template
import androidx.car.app.versioning.CarAppApiLevels
import androidx.lifecycle.lifecycleScope
import com.voipdfk.phone.R
import com.voipdfk.phone.VoipDfkApp
import com.voipdfk.phone.data.Contact
import com.voipdfk.phone.data.DirectoryEntry
import com.voipdfk.phone.data.QuickDialGroup
import com.voipdfk.phone.data.QuickDials
import com.voipdfk.phone.sip.BlfState
import com.voipdfk.phone.sip.RegistrationState
import com.voipdfk.phone.ui.components.registrationLabelRes
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Liste d'appels sur l'écran de l'auto : contacts BLF puis numéros rapides, par section. */
class CallListScreen(carContext: CarContext) : Screen(carContext) {
    private val c = (carContext.applicationContext as VoipDfkApp).container
    private var items: List<CarDialItem>? = null // null = chargement
    private var states: Map<String, BlfState> = emptyMap()
    private var directory: List<Contact> = emptyList()

    init {
        lifecycleScope.launch {
            combine(c.contacts, c.prefs.blfExtensions, c.prefs.quickDials) { contacts, blf, quick ->
                directory = contacts
                val byExt = contacts.associateBy { it.entry.extension }
                // Extension BLF absente de l'annuaire : affichée avec son numéro seul (comme l'onglet BLF).
                CarDialList.items(quick, blf.map { byExt[it] ?: Contact(DirectoryEntry(it, "", ""), null, false, true) })
            }.collect { items = it; invalidate() }
        }
        lifecycleScope.launch { c.engine.blfStates.collect { states = it; invalidate() } }
    }

    @Suppress("DEPRECATION") // setHeader exige l'API voiture 7 ; setTitle marche partout (minCarApiLevel 1).
    override fun onGetTemplate(): Template {
        val title = carContext.getString(if (c.engine.isSimulated) R.string.simulation_banner else R.string.app_name)
        val all = items ?: return ListTemplate.Builder().setTitle(title).setLoading(true).build()
        val shown = all.take(listLimit())
        // « Clavier » : composer un numéro hors liste (clavier de l'auto, à l'arrêt seulement).
        val keypad = Action.Builder().setTitle(carContext.getString(R.string.keypad))
            .setIcon(carIcon(carContext, R.drawable.ic_car_dialpad))
            .setOnClickListener { screenManager.push(CarDialScreen(carContext, directory, states, ::call)) }.build()
        val builder = ListTemplate.Builder().setTitle(title).setActionStrip(ActionStrip.Builder().addAction(keypad).build())
        if (shown.isEmpty()) {
            return builder.setSingleList(ItemList.Builder().setNoItemsMessage(carContext.getString(R.string.car_empty)).build()).build()
        }
        // Une section par groupe, dans l'ordre fourni par CarDialList (BLF d'abord).
        shown.groupBy { it.section }.forEach { (section, rows) ->
            val header = section?.let { carContext.getString(it.title) }
                ?: carContext.getString(R.string.blf_title, all.count { it.section == null })
            val list = ItemList.Builder()
            rows.forEach { list.addItem(row(it)) }
            builder.addSectionedList(SectionedItemList.create(list.build(), header))
        }
        return builder.build()
    }

    private fun row(item: CarDialItem): Row {
        val name = item.title ?: QuickDials.defaultLabels[item.number]?.let { carContext.getString(it) }
        // Contact : icône à la couleur de son état BLF (comme l'app) ; numéros rapides : icône de leur groupe, turquoise.
        val image = when (item.section) {
            null -> contactIcon(carContext, states[item.number])
            QuickDialGroup.CONFERENCE -> carIcon(carContext, R.drawable.ic_car_groups)
            QuickDialGroup.ALLSTAR -> carIcon(carContext, R.drawable.ic_car_antenna)
            QuickDialGroup.RADIO -> carIcon(carContext, R.drawable.ic_car_radio)
        }
        return Row.Builder().setTitle(name ?: item.number).setImage(image).apply { if (name != null) addText(item.number) }
            .setOnClickListener { call(item.number) }.build()
    }

    private fun call(number: String) {
        val state = c.engine.registration.value
        if (CarDialList.canCall(state, c.engine.isAvailable)) return c.engine.makeCall(number)
        // Jamais de faux appel : on affiche l'état réel, comme l'app.
        val msg = when {
            !c.engine.isAvailable -> carContext.getString(R.string.state_engine_unavailable)
            state is RegistrationState.Error -> carContext.getString(R.string.state_error, state.reason)
            else -> carContext.getString(registrationLabelRes(state))
        }
        CarToast.makeText(carContext, msg, CarToast.LENGTH_LONG).show()
    }

    /** Limite de lignes imposée par l'hôte (API voiture 2+) ; 6 = minimum garanti en API 1. */
    private fun listLimit() =
        if (carContext.carAppApiLevel >= CarAppApiLevels.LEVEL_2)
            carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        else 6
}
