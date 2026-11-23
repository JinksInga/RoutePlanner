package com.routeplanner.app.preferences

import android.content.Context
import androidx.core.content.edit

object RoutePreferences {

    private const val PREFS_NAME = "route_preferences"
    private const val KEY_ADDRESS_COUNTRY = "address_country"

    fun getAddressCountry(context: Context): String {
        return context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(KEY_ADDRESS_COUNTRY, "ES") ?: "ES"
    }

    fun setAddressCountry(context: Context, countryCode: String) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit { putString(KEY_ADDRESS_COUNTRY, countryCode) }
    }


}