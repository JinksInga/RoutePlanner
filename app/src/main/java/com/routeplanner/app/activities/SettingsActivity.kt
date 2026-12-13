package com.routeplanner.app.activities

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.routeplanner.app.BuildConfig
import com.routeplanner.app.R
import com.routeplanner.app.databinding.ActivitySettingsBinding
import com.routeplanner.app.preferences.RoutePreferences

class SettingsActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "route_preferences"
        private const val KEY_NAVIGATION_APP = "navigation_app"
        private const val KEY_OPTIMIZATION_TYPE = "optimization_type"
        private const val KEY_RETURN_TO_ORIGIN = "return_to_origin_default"
    }

    private lateinit var binding: ActivitySettingsBinding

    private val preferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    private val addressCountryCodes = listOf(
        "ES", "PE", "GB", "US"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(insets.left, 0, insets.right, insets.bottom)
            windowInsets
        }

        configureToolbar()
        configureAppVersion()
        loadNavigationPreference()
        configureNavigationSelection()
        loadOptimizationPreference()
        configureOptimizationSelection()
        loadReturnToOriginPreference()
        configureReturnToOriginSelection()
        configureAddressCountryDropdown()
    }

    private fun configureToolbar() {
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }
    }

    private fun configureAppVersion() {
        val versionName = BuildConfig.VERSION_NAME

        binding.tvAppVersion.text = getString(
            R.string.text_app_version_format,
            versionName
        )
    }

    private fun loadNavigationPreference() {
        val navigationApp = preferences.getString(
            KEY_NAVIGATION_APP,
            "GOOGLE_MAPS"
        )

        when (navigationApp) {
            "WAZE" -> binding.rbWaze.isChecked = true
            else -> binding.rbGoogleMaps.isChecked = true
        }
    }

    private fun configureNavigationSelection() {
        binding.rgNavigationApp.setOnCheckedChangeListener { _, checkedId ->

            val selectedApp = when (checkedId) {
                binding.rbWaze.id -> "WAZE"
                binding.rbGoogleMaps.id -> "GOOGLE_MAPS"
                else -> return@setOnCheckedChangeListener
            }

            preferences.edit {
                putString(KEY_NAVIGATION_APP, selectedApp)
            }
        }
    }

    private fun loadOptimizationPreference() {
        val optimizationType = preferences.getString(
            KEY_OPTIMIZATION_TYPE,
            "NEAREST"
        )

        when (optimizationType) {
            "GLOBAL" -> binding.rbGlobal.isChecked = true
            else -> binding.rbNearest.isChecked = true
        }
    }

    private fun configureOptimizationSelection() {
        binding.rgOptimization.setOnCheckedChangeListener { _, checkedId ->

            val selectedOptimization = when (checkedId) {
                binding.rbNearest.id -> "NEAREST"
                binding.rbGlobal.id -> "GLOBAL"
                else -> return@setOnCheckedChangeListener
            }

            preferences.edit {
                putString(KEY_OPTIMIZATION_TYPE, selectedOptimization)
            }
        }
    }

    private fun loadReturnToOriginPreference() {
        binding.switchReturnToOriginDefault.isChecked =
            preferences.getBoolean(KEY_RETURN_TO_ORIGIN, false)
    }

    private fun configureReturnToOriginSelection() {
        binding.switchReturnToOriginDefault.setOnCheckedChangeListener { _, isChecked ->
            preferences.edit {
                putBoolean(KEY_RETURN_TO_ORIGIN, isChecked)
            }
        }
    }

    private fun configureAddressCountryDropdown() {
        val countryNames = resources.getStringArray(R.array.address_countries)
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            countryNames
        )

        binding.actvAddressCountry.setAdapter(adapter)

        val savedCountryCode = RoutePreferences.getAddressCountry(this)
        val selectedIndex = addressCountryCodes.indexOf(savedCountryCode)
        val validIndex = if (selectedIndex in countryNames.indices) selectedIndex else 0

        // El segundo parámetro en 'false' evita filtrar la lista o disparar comportamientos inesperados al cargar.
        binding.actvAddressCountry.setText(countryNames[validIndex], false)

        binding.actvAddressCountry.setOnItemClickListener { _, _, position, _ ->
            if (position in addressCountryCodes.indices) {
                val countryCode = addressCountryCodes[position]
                RoutePreferences.setAddressCountry(this, countryCode)
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.error_address_country_not_found),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

}